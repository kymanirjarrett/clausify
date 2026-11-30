package com.clausify.user.reset;

import com.clausify.common.RateLimiter;
import com.clausify.common.TooManyRequestsException;
import com.clausify.config.RateLimitProperties;
import com.clausify.user.User;
import com.clausify.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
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
 *   <li>Asking for a link looks the same to the caller whether or not the email has an account: the request thread
 *       only checks the per-address limit and hands off. Looking up the account, storing the token, and sending the
 *       email all happen on the mail thread, so neither the response nor its timing reveals who is registered.</li>
 *   <li>Links are 32 random bytes; only their SHA-256 hash is stored. They expire, work once (claimed with a single
 *       conditional delete, so two requests with the same link cannot both succeed), and a successful reset revokes
 *       every other link. Requesting a new link leaves earlier unexpired ones valid, so someone else requesting
 *       links for your address cannot invalidate the one you are about to use.</li>
 *   <li>A reset records {@code passwordChangedAt}; access tokens issued before it are rejected (JwtConfig).</li>
 * </ul>
 */
@Service
public class PasswordResetService {

    static final String INVALID_LINK = "This reset link is invalid or has expired. Request a new one.";
    public static final String MAIL_EXECUTOR = "mailExecutor";

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String GLOBAL_EMAIL_KEY = "reset-email-global";

    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final EmailSender emailSender;
    private final Executor mailExecutor;
    private final TransactionTemplate transaction;
    private final RateLimiter rateLimiter;
    private final RateLimitProperties limits;
    private final PasswordResetProperties properties;
    private final Clock clock;

    public PasswordResetService(UserRepository users, PasswordResetTokenRepository tokens,
                                PasswordEncoder passwordEncoder, EmailSender emailSender,
                                @Qualifier(MAIL_EXECUTOR) Executor mailExecutor, TransactionTemplate transaction,
                                RateLimiter rateLimiter, RateLimitProperties limits,
                                PasswordResetProperties properties, Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.emailSender = emailSender;
        this.mailExecutor = mailExecutor;
        this.transaction = transaction;
        this.rateLimiter = rateLimiter;
        this.limits = limits;
        this.properties = properties;
        this.clock = clock;
    }

    /** Emails a reset link if the address has an account. Returns at once and never reveals which it was. */
    public void requestReset(String rawEmail) {
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (!take("reset-email:" + email, limits.resetEmailsPerAddress())) {
            // Caps emails per address, so the form cannot flood someone's inbox. Dropped silently: a 429 here would
            // reveal that the account exists.
            return;
        }
        try {
            mailExecutor.execute(() -> issueAndSend(email));
        } catch (TaskRejectedException ex) {
            log.warn("Password reset request dropped: the mail queue is full");
        }
    }

    /** Sets a new password from a valid link, then revokes every link and every existing session. */
    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        Instant now = clock.instant();
        String hash = hash(rawToken);
        Long userId = tokens.findByTokenHash(hash)
                .filter(t -> t.isUsable(now))
                .map(t -> t.getUser().getId())
                .orElseThrow(PasswordResetService::invalidLink);
        // The claim is the single-use guarantee: a concurrent request with the same link waits on this row, then
        // deletes nothing and gets the same 400.
        if (tokens.claim(hash, now) != 1) {
            throw invalidLink();
        }
        User user = users.findById(userId).orElseThrow(PasswordResetService::invalidLink);
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(now);
        tokens.deleteAllByUserId(userId);
    }

    /** Runs on the mail thread: stores the token (committed before sending), then sends the email. */
    private void issueAndSend(String email) {
        Email message;
        try {
            message = transaction.execute(status -> users.findByEmail(email).map(this::issueLink).orElse(null));
        } catch (RuntimeException ex) {
            log.warn("Password reset link could not be stored: {}", describe(ex));
            return;
        }
        if (message == null) {
            return;
        }
        try {
            emailSender.send(message.to(), "Reset your Clausify password", message.body());
        } catch (RuntimeException ex) {
            // Logged without the address or link: both are personal or secret.
            log.warn("Password reset email failed: {}", describe(ex));
        }
    }

    private Email issueLink(User user) {
        // A daily cap on all reset emails protects the provider quota and sender reputation from a spray of
        // requests across many addresses (per-IP limits can be dodged by forging X-Forwarded-For on Render).
        if (!take(GLOBAL_EMAIL_KEY, limits.resetEmailsGlobal())) {
            log.warn("Password reset email skipped: the daily reset email cap is reached");
            return null;
        }
        Instant now = clock.instant();
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.deleteExpiredByUserId(user.getId(), now);
        tokens.save(PasswordResetToken.builder()
                .user(user)
                .tokenHash(hash(rawToken))
                .expiresAt(now.plus(properties.tokenTtl()))
                .build());

        // The token rides in the fragment, which browsers never send to a server, so it stays out of request logs.
        String link = properties.appUrl() + "/reset-password#token=" + rawToken;
        String body = """
                Someone asked to reset the password for your Clausify account.

                Set a new password: %s

                The link works once and expires in %d minutes. If you didn't ask for this, ignore this email; \
                your password stays the same.
                """.formatted(link, properties.tokenTtl().toMinutes());
        return new Email(user.getEmail(), body);
    }

    private boolean take(String key, RateLimitProperties.Limit limit) {
        try {
            rateLimiter.acquire(key, limit);
            return true;
        } catch (TooManyRequestsException ex) {
            return false;
        }
    }

    /** The exception and its root cause by class only, so auth, TLS, and relay failures can be told apart in logs. */
    private static String describe(RuntimeException ex) {
        Throwable root = NestedExceptionUtils.getMostSpecificCause(ex);
        return root == ex ? ex.getClass().getSimpleName()
                : ex.getClass().getSimpleName() + " caused by " + root.getClass().getSimpleName();
    }

    private static ResponseStatusException invalidLink() {
        return new ResponseStatusException(BAD_REQUEST, INVALID_LINK);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is always available", ex);
        }
    }

    private record Email(String to, String body) {
    }
}
