package com.example.jpa.auth.token;

import jakarta.validation.constraints.NotBlank;

/** Body of POST /auth/refresh and POST /auth/logout: { "refreshToken": "..." } */
public record RefreshTokenRequest(
        @NotBlank(message = "refreshToken is required")
        String refreshToken
) {
}
