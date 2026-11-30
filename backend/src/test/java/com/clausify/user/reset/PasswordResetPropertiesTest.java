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
    @ValueSource(strings = {"", "${APP_URL}", "clausifysolutions.vercel.app", "https://example.com/"})
    void rejectsAnythingButAnOrigin(String appUrl) {
        assertThatThrownBy(() -> new PasswordResetProperties(appUrl, TTL, "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsANonPositiveLifetime() {
        assertThatThrownBy(() -> new PasswordResetProperties("https://example.com", Duration.ZERO, "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
