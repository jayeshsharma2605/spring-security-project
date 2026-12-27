package com.example.jpa.auth.token;

/**
 * Returned by POST /login and POST /auth/refresh (OAuth-style field meaning).
 *
 * @param accessToken  short-lived JWT: send as "Authorization: Bearer <accessToken>"
 * @param refreshToken long-lived, single-use: send to POST /auth/refresh to get a new pair
 * @param tokenType    "Bearer"
 * @param expiresIn    seconds until accessToken expires
 */
public record TokenResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn
) {
}
