package com.clausify.config;

import com.clausify.user.JwtService;
import com.clausify.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The password-version check (#147): a token is valid only for the password it was issued under. */
class PasswordChangeValidatorTest {

    private static final Instant CHANGED = Instant.parse("2026-11-01T10:00:00.123456Z");

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordChangeValidator validator = new PasswordChangeValidator(users);

    @Test
    void aTokenWithoutPwvWorksWhileThePasswordHasNeverChanged() {
        when(users.findPasswordChangedAtById(7L)).thenReturn(Optional.empty());
        assertThat(validator.validate(jwt("7", null)).hasErrors()).isFalse();
    }

    @Test
    void aTokenWithoutPwvIsRejectedOnceThePasswordChanges() {
        when(users.findPasswordChangedAtById(7L)).thenReturn(Optional.of(CHANGED));
        assertThat(validator.validate(jwt("7", null)).hasErrors()).isTrue();
    }

    @Test
    void aMatchingVersionIsAccepted() {
        when(users.findPasswordChangedAtById(7L)).thenReturn(Optional.of(CHANGED));
        assertThat(validator.validate(jwt("7", JwtService.passwordVersion(CHANGED))).hasErrors()).isFalse();
    }

    @Test
    void aStaleVersionIsRejected() {
        when(users.findPasswordChangedAtById(7L)).thenReturn(Optional.of(CHANGED.plusSeconds(60)));
        assertThat(validator.validate(jwt("7", JwtService.passwordVersion(CHANGED))).hasErrors()).isTrue();
    }

    @Test
    void aNonNumericVersionCountsAsZero() {
        when(users.findPasswordChangedAtById(7L)).thenReturn(Optional.empty());
        assertThat(validator.validate(jwt("7", "not-a-number")).hasErrors()).isFalse();
        when(users.findPasswordChangedAtById(7L)).thenReturn(Optional.of(CHANGED));
        assertThat(validator.validate(jwt("7", "not-a-number")).hasErrors()).isTrue();
    }

    @Test
    void aNonNumericSubjectIsRejected() {
        var result = validator.validate(jwt("not-an-id", 0L));
        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).extracting(e -> e.getErrorCode()).containsOnly("invalid_token");
    }

    @Test
    void aMissingSubjectIsRejected() {
        assertThat(validator.validate(jwt(null, 0L)).hasErrors()).isTrue();
    }

    private static Jwt jwt(String subject, Object pwv) {
        Jwt.Builder builder = Jwt.withTokenValue("t").header("alg", "HS256").claim("iss", JwtService.ISSUER)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
        if (subject != null) builder.subject(subject);
        if (pwv != null) builder.claim(JwtService.PASSWORD_VERSION_CLAIM, pwv);
        return builder.build();
    }
}
