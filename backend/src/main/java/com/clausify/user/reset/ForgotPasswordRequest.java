package com.clausify.user.reset;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/auth/forgot-password}. The cap matches the email column and bounds rate-limit keys. */
public record ForgotPasswordRequest(
        @NotBlank(message = "Email is required")
        @Size(max = 255, message = "Email must be 255 characters or fewer")
        String email) {

    @Override
    public String toString() {
        return "ForgotPasswordRequest[email=****]";
    }
}
