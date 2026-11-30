package com.clausify.user.reset;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * {@code clausify.password-reset}: where reset links point ({@code appUrl}, the web app's origin), how long they
 * last, and the sender address. The link is built from configuration, never from the request's Host header,
 * so a forged header cannot send users to someone else's site.
 */
@ConfigurationProperties("clausify.password-reset")
public record PasswordResetProperties(String appUrl, Duration tokenTtl, String mailFrom) {

    /** A missing APP_URL would email broken links, so the API refuses to start without a real origin. */
    public PasswordResetProperties {
        if (appUrl == null || !appUrl.matches("https?://[^\\s$]+") || appUrl.endsWith("/")) {
            throw new IllegalArgumentException(
                    "clausify.password-reset.app-url must be the web app origin, like https://example.com (no trailing slash).");
        }
        if (tokenTtl == null || tokenTtl.isNegative() || tokenTtl.isZero()) {
            throw new IllegalArgumentException("clausify.password-reset.token-ttl must be positive.");
        }
    }
}
