package com.clausify.user.reset;

import com.clausify.common.RateLimiter;
import com.clausify.common.TooManyRequestsException;
import com.clausify.config.RateLimitProperties;
import com.clausify.user.User;
import com.clausify.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.Executor;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/**
 * Forgot-password and reset (#147).
 * <ul>
 *   <li>Asking for a link always looks the same to the caller, whether or not the email has an account, so the
 *       endpoint cannot be used to find out who is registered. The email is sent on a background thread, so the
 *       response time does not reveal it either.</li>
 *   <li>Links are 32 random bytes; only their SHA-256 hash is stored. They expire, work once, and a newer link
 *       replaces older ones.</li>
 *   <li>A reset records {@code passwordChangedAt}; access tokens issued before it are rejected (JwtConfig).</li>
 * </ul>
 */
@Service
public class PasswordResetService {

    static final String INVALID_LINK = "This reset link is invalid or has expired. Request a new one.";
    public static final String MAIL_EXECUTOR = "mailExecutor";

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final EmailSender emailSender;
    private final Executor mailExecutor;
    private final RateLimiter rateLimiter;
    private final RateLimitProperties limits;
    private final PasswordResetProperties properties;
    private final Clock clock;

    public PasswordResetService(UserRepository users, PasswordResetTokenRepository tokens,
                                PasswordEncoder passwordEncoder, EmailSender emailSender,
                                @Qualifier(MAIL_EXECUTOR) Executor mailExecutor, RateLimiter rateLimiter,
                                RateLimitProperties limits, PasswordResetProperties properties, Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.emailSender = emailSender;
        this.mailExecutor = mailExecutor;
        this.rateLimiter = rateLimiter;
        this.limits = limits;
        this.properties = properties;
        this.clock = clock;
    }

    /** Emails a reset link if the address has an account; does nothing visible otherwise. */
    @Transactional
    public void requestReset(String rawEmail) {
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        try {
            // Caps emails per address, so the form cannot be used to flood someone's inbox. Over the limit,
            // the request is dropped silently: a 429 here would reveal that the account exists.
            rateLimiter.acquire("reset-email:" + email, limits.passwordReset());
        } catch (TooManyRequestsException ex) {
            return;
        }
        users.findByEmail(email).ifPresent(this::issueLink);
    }

    /** Sets a new password from a valid link, then invalidates every link and every existing session. */
    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        Instant now = clock.instant();
        PasswordResetToken token = tokens.findByTokenHash(hash(rawToken))
                .filter(t -> t.isUsable(now))
                .orElseThrow(() -> new ResponseStatusException(BAD_REQUEST, INVALID_LINK));
        User user = token.getUser();
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(now);
        tokens.deleteAllByUserId(user.getId());
    }

    private void issueLink(User user) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.deleteAllByUserId(user.getId());
        tokens.save(PasswordResetToken.builder()
                .user(user)
                .tokenHash(hash(rawToken))
                .expiresAt(clock.instant().plus(properties.tokenTtl()))
                .build());

        String link = properties.appUrl() + "/reset-password?token=" + rawToken;
        String to = user.getEmail();
        String body = """
                Someone asked to reset the password for your Clausify account.

                Set a new password: %s

                The link works once and expires in %d minutes. If you didn't ask for this, ignore this email; \
                your password stays the same.
                """.formatted(link, properties.tokenTtl().toMinutes());
        mailExecutor.execute(() -> {
            try {
                emailSender.send(to, "Reset your Clausify password", body);
            } catch (RuntimeException ex) {
                // Logged without the address or link: both are personal or secret.
                log.warn("Password reset email failed: {}", ex.getClass().getSimpleName());
            }
        });
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is always available", ex);
        }
    }
}
