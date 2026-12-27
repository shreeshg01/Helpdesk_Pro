package com.helpdeskpro.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request/response bodies for /api/auth. */
public final class AuthDtos {
    private AuthDtos() { }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String password) { }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) { }

    public record AuthResponse(String token, long expiresInSeconds, UserDto user) { }
}
