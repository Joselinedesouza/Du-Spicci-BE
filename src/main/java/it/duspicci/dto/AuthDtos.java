package it.duspicci.dto;

import it.duspicci.entity.AppUser;

import jakarta.validation.constraints.*;

import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 72) String password,
            @NotBlank @Size(max = 80) String displayName,
            @Pattern(regexp = "[a-zA-Z][a-zA-Z0-9_]{2,39}") String nickname) {}

    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password) {}

    public record NicknameRequest(
            @NotBlank @Pattern(regexp = "[a-zA-Z][a-zA-Z0-9_]{2,39}") String nickname) {}

    public record UserResponse(
            UUID id, String email, String displayName, String role, String nickname) {
        public static UserResponse from(AppUser user) {
            return new UserResponse(
                    user.getId(),
                    user.getEmail(),
                    user.getDisplayName(),
                    user.getRole().name(),
                    user.getNickname());
        }
    }

    public record CsrfResponse(String headerName, String token) {}
}
