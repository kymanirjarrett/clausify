package com.clausify.user;

import com.clausify.config.JwtProperties;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/** Issues signed access tokens. Validation is done by Spring Security's resource server with the same key. */
@Service
public class JwtService {

    public static final String ISSUER = "clausify";
    static final String EMAIL_CLAIM = "email";
    /** Password version: when the password last changed, in epoch milliseconds (0 if never). See PasswordChangeValidator. */
    public static final String PASSWORD_VERSION_CLAIM = "pwv";

    private final JwtEncoder encoder;
    private final JwtProperties properties;
    private final Clock clock;

    public JwtService(JwtEncoder encoder, JwtProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    /** Token whose subject is the user id; valid for {@code clausify.jwt.expiry} (24 hours by default). */
    public String issueToken(User user) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(user.getId()))
                .claim(EMAIL_CLAIM, user.getEmail())
                .claim(PASSWORD_VERSION_CLAIM, passwordVersion(user.getPasswordChangedAt()))
                .issuedAt(now)
                .expiresAt(now.plus(properties.expiry()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public static long passwordVersion(Instant passwordChangedAt) {
        return passwordChangedAt == null ? 0 : passwordChangedAt.toEpochMilli();
    }
}
