package com.clausify.user.reset;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordResetPropertiesTest {

    private static final Duration TTL = Duration.ofMinutes(30);

    @Test
    void acceptsAnOrigin() {
        assertThatCode(() -> new PasswordResetProperties("https://clausifysolutions.vercel.app", TTL, "x"))
                .doesNotThrowAnyException();
    }

    /** An unset APP_URL arrives as "${APP_URL}" or null; either would email broken links. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "${APP_URL}", "clausifysolutions.vercel.app", "https://example.com/",
            "http://clausifysolutions.vercel.app"})
    void rejectsAnythingButAnOrigin(String appUrl) {
        assertThatThrownBy(() -> new PasswordResetProperties(appUrl, TTL, "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void allowsPlainHttpOnlyForLocalhost() {
        assertThatCode(() -> new PasswordResetProperties("http://localhost:4200", TTL, "x")).doesNotThrowAnyException();
    }

    /** An unset MAIL_FROM would fail every send in the background, so startup fails instead. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "${MAIL_FROM}"})
    void requiresASender(String mailFrom) {
        assertThatThrownBy(() -> new PasswordResetProperties("https://example.com", TTL, mailFrom))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullSource
    @org.junit.jupiter.params.provider.MethodSource("nonPositiveLifetimes")
    void rejectsANonPositiveLifetime(Duration ttl) {
        assertThatThrownBy(() -> new PasswordResetProperties("https://example.com", ttl, "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    static java.util.stream.Stream<Duration> nonPositiveLifetimes() {
        return java.util.stream.Stream.of(Duration.ZERO, Duration.ofMinutes(-1));
    }
}
