package com.clausify.user.reset;

import com.clausify.user.BcryptPasswordLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/auth/reset-password}. The new password follows the same rules as sign-up. */
public record ResetPasswordRequest(
        @NotBlank(message = "Reset token is required")
        @Size(max = 100, message = "Reset token is invalid")
        String token,

        @NotBlank(message = "Password is required")
        @BcryptPasswordLength
        @Size(min = 8, message = "Password must be at least 8 characters and include a letter and a number")
        @Pattern(regexp = "^(?=.*\\p{L})(?=.*\\d).+$",
                message = "Password must be at least 8 characters and include a letter and a number")
        String password) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[token=****, password=****]";
    }
}
