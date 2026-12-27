package com.example.jpa.auth.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT settings from application.properties (prefix "app.jwt").
 * The secret itself never lives in code or in application.properties:
 * it comes from the JWT_SECRET_KEY environment variable, or from local.properties on your computer.
 *
 * @param secretKey         Base64-encoded random key, at least 32 bytes (256 bits) for HS256
 * @param tokenPrefix       sent before the token in the Authorization header, e.g. "Bearer"
 * @param expirationMinutes how long an ACCESS token is valid (keep it short: 5-15 minutes)
 * @param refreshTokenDays  how long a REFRESH token is valid (each refresh rotates it)
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        String secretKey,
        String tokenPrefix,
        long expirationMinutes,
        long refreshTokenDays
) {

    /** "Bearer " - prefix plus the space before the token. */
    public String authorizationHeaderPrefix() {
        return tokenPrefix + " ";
    }
}
