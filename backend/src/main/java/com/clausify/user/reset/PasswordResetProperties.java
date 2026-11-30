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

    /**
     * A missing APP_URL or MAIL_FROM would email broken links or fail every send, so the API refuses to start without
     * them. Unset placeholders arrive as literal "${...}" text. Links must use https, except on localhost.
     */
    public PasswordResetProperties {
        boolean local = appUrl != null && appUrl.matches("http://(localhost|127\\.0\\.0\\.1)(:\\d+)?");
        if (appUrl == null || !(local || appUrl.matches("https://[^\\s$/]+(:\\d+)?"))) {
            throw new IllegalArgumentException(
                    "clausify.password-reset.app-url must be the web app's https origin, like https://example.com (no trailing slash).");
        }
        if (mailFrom == null || mailFrom.isBlank() || mailFrom.contains("${")) {
            throw new IllegalArgumentException("clausify.password-reset.mail-from must be set (MAIL_FROM).");
        }
        if (tokenTtl == null || tokenTtl.isNegative() || tokenTtl.isZero()) {
            throw new IllegalArgumentException("clausify.password-reset.token-ttl must be positive.");
        }
    }
}
