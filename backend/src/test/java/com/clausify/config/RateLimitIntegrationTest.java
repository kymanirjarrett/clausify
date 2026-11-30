package com.clausify.config;

import com.clausify.TestcontainersConfiguration;
import com.clausify.user.JwtService;
import com.clausify.user.User;
import com.clausify.user.UserRepository;
import com.clausify.user.reset.EmailSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** #80: the configured limits are enforced on the real endpoints, per IP, per user, and per email. */
@SpringBootTest(properties = {
        "clausify.rate-limit.enabled=true",
        "clausify.rate-limit.login.capacity=3",
        "clausify.rate-limit.login.period=1h",
        "clausify.rate-limit.register.capacity=2",
        "clausify.rate-limit.register.period=1h",
        "clausify.rate-limit.login-failures-per-email.capacity=2",
        "clausify.rate-limit.login-failures-per-email.period=1h",
        "clausify.rate-limit.analysis.capacity=2",
        "clausify.rate-limit.analysis.period=1h",
        "clausify.rate-limit.forgot-password.capacity=2",
        "clausify.rate-limit.forgot-password.period=1h",
        "clausify.rate-limit.reset-password.capacity=1",
        "clausify.rate-limit.reset-password.period=1h",
        "clausify.rate-limit.reset-emails-per-address.capacity=2",
        "clausify.rate-limit.reset-emails-per-address.period=1h"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RateLimitIntegrationTest {

    private static final String PASSWORD = "correct-horse-9";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @MockitoSpyBean
    private EmailSender emailSender;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Test
    void loginIsLimitedPerIpWith429ProblemDetailAndRetryAfter() throws Exception {
        String ip = uniqueIp();
        for (int i = 0; i < 3; i++) {
            login(ip, "nobody-" + i + "@example.com", "wrong").andExpect(status().isUnauthorized());
        }

        login(ip, "nobody-4@example.com", "wrong")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.detail").isNotEmpty());

        login(uniqueIp(), "nobody-5@example.com", "wrong").andExpect(status().isUnauthorized());
    }

    /** Rotating IPs doesn't help guess one account's password. */
    @Test
    void failedLoginsAreLimitedPerEmailFromAnyIp() throws Exception {
        String email = newUser().getEmail();
        login(uniqueIp(), email, "wrong-1").andExpect(status().isUnauthorized());
        login(uniqueIp(), email, "wrong-2").andExpect(status().isUnauthorized());

        login(uniqueIp(), email, PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void failedLoginLimitIgnoresEmailCaseAndWhitespace() throws Exception {
        String email = newUser().getEmail();
        login(uniqueIp(), email.toUpperCase(), "wrong-1").andExpect(status().isUnauthorized());
        login(uniqueIp(), " " + email + " ", "wrong-2").andExpect(status().isUnauthorized());

        login(uniqueIp(), email, PASSWORD).andExpect(status().isTooManyRequests());
    }

    /** Login has no password length rule, so even an over-long wrong password is a counted 401, never a 400. */
    @Test
    void longWrongPasswordsAre401AndCountTowardTheEmailLimit() throws Exception {
        String email = newUser().getEmail();
        login(uniqueIp(), email, "a".repeat(73)).andExpect(status().isUnauthorized());
        login(uniqueIp(), email, "b".repeat(100)).andExpect(status().isUnauthorized());

        login(uniqueIp(), email, PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void successfulLoginsDoNotUseTheFailureBudget() throws Exception {
        String email = newUser().getEmail();
        for (int i = 0; i < 3; i++) {
            login(uniqueIp(), email, PASSWORD).andExpect(status().isOk());
        }
    }

    @Test
    void registerIsLimitedPerIp() throws Exception {
        String ip = uniqueIp();
        register(ip).andExpect(status().isCreated());
        register(ip).andExpect(status().isCreated());

        register(ip).andExpect(status().isTooManyRequests());
    }

    @Test
    void uploadsAreLimitedPerUserNotShared() throws Exception {
        User maria = newUser();
        User bob = newUser();
        upload(maria).andExpect(status().is(not(429)));
        upload(maria).andExpect(status().is(not(429)));

        upload(maria).andExpect(status().isTooManyRequests());
        upload(bob).andExpect(status().is(not(429)));
    }

    /** Each endpoint has its own per-IP budget: asking for links never uses up the attempts to set a password. */
    @Test
    void forgotAndResetAreLimitedPerIpSeparately() throws Exception {
        String ip = uniqueIp();
        forgot(ip, "nobody-a@example.com").andExpect(status().isAccepted());
        forgot(ip, "nobody-b@example.com").andExpect(status().isAccepted());
        forgot(ip, "nobody-c@example.com").andExpect(status().isTooManyRequests());

        reset(ip).andExpect(status().isBadRequest());
        reset(ip).andExpect(status().isTooManyRequests());
    }

    private ResultActions reset(String ip) throws Exception {
        return mockMvc.perform(post("/api/auth/reset-password")
                .with(request -> { request.setRemoteAddr(ip); return request; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"guess\",\"password\":\"N3w-password\"}"));
    }

    /** Past the per-address cap the answer is still 202, so the limit never reveals whether an account exists. */
    @Test
    void resetEmailsPerAddressAreCappedSilently() throws Exception {
        String email = newUser().getEmail();
        for (int i = 0; i < 4; i++) {
            forgot(uniqueIp(), email).andExpect(status().isAccepted());
        }
        // Capacity 2: the inbox gets two emails, however many requests arrive.
        verify(emailSender, after(1000).times(2)).send(eq(email), anyString(), anyString());
    }

    private ResultActions forgot(String ip, String email) throws Exception {
        return mockMvc.perform(post("/api/auth/forgot-password")
                .with(request -> { request.setRemoteAddr(ip); return request; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}"));
    }

    private ResultActions login(String ip, String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .with(request -> { request.setRemoteAddr(ip); return request; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private ResultActions register(String ip) throws Exception {
        String email = "rate-" + UUID.randomUUID() + "@example.com";
        return mockMvc.perform(post("/api/auth/register")
                .with(request -> { request.setRemoteAddr(ip); return request; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Rate Test\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"));
    }

    /** A non-PDF still counts: the limit is checked before the upload is processed. */
    private ResultActions upload(User user) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "not a pdf".getBytes());
        return mockMvc.perform(multipart("/api/contracts").file(file)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.issueToken(user)));
    }

    private User newUser() {
        String email = "rate-" + UUID.randomUUID() + "@example.com";
        return users.save(User.builder().name("Rate Test").email(email).password(passwordEncoder.encode(PASSWORD)).build());
    }

    private static String uniqueIp() {
        UUID id = UUID.randomUUID();
        return "10." + (id.hashCode() & 0xff) + "." + ((id.hashCode() >> 8) & 0xff) + "." + ((id.hashCode() >> 16) & 0xff);
    }
}
