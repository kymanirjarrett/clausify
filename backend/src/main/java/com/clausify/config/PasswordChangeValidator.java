package com.clausify.config;

import com.clausify.user.JwtService;
import com.clausify.user.UserRepository;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Rejects access tokens issued before the user's last password change (#147), so a reset signs out every
 * existing session. Each token carries the password version it was issued under ({@code pwv}, the change time in
 * epoch milliseconds); it must equal the user's current one. An exact match avoids the one-second blind spot of
 * comparing against the token's {@code iat}, which JWTs store in whole seconds. Tokens issued before this check
 * existed have no {@code pwv} and count as version 0, so they keep working until the user's first change.
 * <p>
 * This costs one single-column lookup per authenticated request. A missing user is left to the endpoint (404).
 */
public class PasswordChangeValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error REVOKED =
            new OAuth2Error("invalid_token", "This session ended because the password was changed.", null);

    private final UserRepository users;

    public PasswordChangeValidator(UserRepository users) {
        this.users = users;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        Long userId = parseId(jwt.getSubject());
        if (userId == null) {
            return OAuth2TokenValidatorResult.failure(REVOKED);
        }
        Object claim = jwt.getClaims().get(JwtService.PASSWORD_VERSION_CLAIM);
        long tokenVersion = claim instanceof Number number ? number.longValue() : 0;
        long currentVersion = JwtService.passwordVersion(users.findPasswordChangedAtById(userId).orElse(null));
        return tokenVersion == currentVersion
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(REVOKED);
    }

    private static Long parseId(String subject) {
        try {
            return subject == null ? null : Long.valueOf(subject);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
