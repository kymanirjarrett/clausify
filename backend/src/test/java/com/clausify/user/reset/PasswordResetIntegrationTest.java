package com.clausify.user.reset;

import com.clausify.TestcontainersConfiguration;
import com.clausify.user.User;
import com.clausify.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** #147 end to end: request a link, reset with it, and check that old passwords, links, and sessions stop working. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PasswordResetIntegrationTest {

    private static final String OLD_PASSWORD = "Old-passw0rd";
    private static final String NEW_PASSWORD = "N3w-passw0rd";
    private static final Pattern LINK = Pattern.compile("http://localhost:4200/reset-password#token=([A-Za-z0-9_-]+)");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordResetTokenRepository tokens;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoSpyBean
    private EmailSender emailSender;

    private String email;

    @BeforeEach
    void createUser() {
        email = "reset-" + UUID.randomUUID() + "@example.com";
        users.save(User.builder().name("Reset User").email(email).password(passwordEncoder.encode(OLD_PASSWORD)).build());
    }

    @Test
    void resetSetsTheNewPasswordAndEndsOldSessions() throws Exception {
        String oldSession = loginToken(OLD_PASSWORD);
        String token = requestLink();

        reset(token, NEW_PASSWORD).andExpect(status().isNoContent());

        login(OLD_PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD).andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldSession))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + loginToken(NEW_PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void aLinkWorksOnce() throws Exception {
        String token = requestLink();
        reset(token, NEW_PASSWORD).andExpect(status().isNoContent());

        reset(token, "An0ther-password")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(PasswordResetService.INVALID_LINK));
    }

    /** Someone requesting links for your address cannot invalidate yours; using any one revokes the rest. */
    @Test
    void earlierLinksStayValidUntilOneIsUsed() throws Exception {
        String first = requestLink();
        String second = requestLink();

        reset(first, NEW_PASSWORD).andExpect(status().isNoContent());
        reset(second, "An0ther-password").andExpect(status().isBadRequest());
    }

    /** Two requests racing with one link: exactly one succeeds. */
    @Test
    void aLinkCannotBeUsedTwiceConcurrently() throws Exception {
        String token = requestLink();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Integer> attempt = () -> reset(token, NEW_PASSWORD).andReturn().getResponse().getStatus();
            var results = pool.invokeAll(java.util.List.of(attempt, attempt));
            java.util.List<Integer> statuses = new java.util.ArrayList<>();
            for (var result : results) {
                statuses.add(result.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(204, 400);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void anExpiredLinkIsRejected() throws Exception {
        String token = requestLink();
        PasswordResetToken stored = tokens.findByTokenHash(PasswordResetService.hash(token)).orElseThrow();
        stored.setExpiresAt(Instant.now().minusSeconds(1));
        tokens.save(stored);

        reset(token, NEW_PASSWORD).andExpect(status().isBadRequest());
        login(OLD_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void onlyTheHashIsStored() throws Exception {
        String token = requestLink();
        assertThat(tokens.findAll()).extracting(PasswordResetToken::getTokenHash)
                .doesNotContain(token)
                .contains(PasswordResetService.hash(token));
    }

    /** Same 202 for an unknown address, and nothing is sent. */
    @Test
    void unknownEmailLooksTheSameAndSendsNothing() throws Exception {
        forgot("nobody-" + UUID.randomUUID() + "@example.com").andExpect(status().isAccepted());
        verify(emailSender, after(300).never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void theNewPasswordFollowsTheSignUpRules() throws Exception {
        String token = requestLink();
        reset(token, "short").andExpect(status().isBadRequest());
        reset(token, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    /** A reset revokes only that user's links and sessions. */
    @Test
    void aResetLeavesOtherUsersLinksAndSessionsWorking() throws Exception {
        String other = "reset-other-" + UUID.randomUUID() + "@example.com";
        users.save(User.builder().name("Other").email(other).password(passwordEncoder.encode(OLD_PASSWORD)).build());
        String otherSession = loginTokenFor(other, OLD_PASSWORD);
        String otherLink = requestLinkFor(other);

        reset(requestLink(), NEW_PASSWORD).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + otherSession))
                .andExpect(status().isOk());
        reset(otherLink, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    /** Known and unknown addresses get byte-for-byte the same response. */
    @Test
    void knownAndUnknownEmailsGetIdenticalResponses() throws Exception {
        var known = forgot(email).andReturn().getResponse();
        var unknown = forgot("nobody-" + UUID.randomUUID() + "@example.com").andReturn().getResponse();

        assertThat(unknown.getStatus()).isEqualTo(known.getStatus()).isEqualTo(202);
        assertThat(unknown.getContentAsString()).isEqualTo(known.getContentAsString()).isEmpty();
        assertThat(unknown.getHeaderNames()).containsExactlyInAnyOrderElementsOf(known.getHeaderNames());
    }

    @Test
    void aMadeUpTokenIsRejected() throws Exception {
        reset("not-a-real-token", NEW_PASSWORD).andExpect(status().isBadRequest());
    }

    /** Asks for a link and returns the token from the email the (spied) sender received. */
    private String requestLink() throws Exception {
        return requestLinkFor(email);
    }

    private String requestLinkFor(String address) throws Exception {
        org.mockito.Mockito.clearInvocations(emailSender);
        forgot(address.toUpperCase()).andExpect(status().isAccepted());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailSender, timeout(5000)).send(eq(address), anyString(), body.capture());
        Matcher matcher = LINK.matcher(body.getValue());
        assertThat(matcher.find()).as("the email contains a reset link").isTrue();
        return matcher.group(1);
    }

    private ResultActions forgot(String address) throws Exception {
        return mockMvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + address + "\"}"));
    }

    private ResultActions reset(String token, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}"));
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private String loginTokenFor(String address, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + address + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");
    }

    private String loginToken(String password) throws Exception {
        String body = login(password).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");
    }
}
