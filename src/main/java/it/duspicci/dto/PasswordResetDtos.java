package it.duspicci.dto;

import jakarta.validation.constraints.*;

public final class PasswordResetDtos {
    private PasswordResetDtos() {}

    public record ForgotPasswordRequest(@NotBlank @Email @Size(max = 254) String email) {}

    public record ResetPasswordRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
            @NotBlank @Size(min = 12, max = 72) String password) {}

    public record MessageResponse(String message) {}
}
