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
}
