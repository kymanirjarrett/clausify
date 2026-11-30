package com.clausify.config;

import com.clausify.user.JwtService;
import com.clausify.user.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;

/** Key, encoder, and decoder for the API's own JWTs (HS256, symmetric: the same key signs and verifies). */
@Configuration
public class JwtConfig {

    @Bean
    SecretKey jwtSigningKey(JwtProperties properties) {
        return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return NimbusJwtEncoder.withSecretKey(jwtSigningKey).algorithm(MacAlgorithm.HS256).build();
    }

    /**
     * Used by Spring Security's resource server on every request: verifies the HS256 signature
     * (only HS256 is accepted, so a token cannot switch algorithms), the expiry, that we issued it, and that it
     * is newer than the user's last password change.
     */
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSigningKey, UserRepository users) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(JwtService.ISSUER), new PasswordChangeValidator(users)));
        return decoder;
    }

    /** Injected wherever the current time matters, so tests can fix it. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
