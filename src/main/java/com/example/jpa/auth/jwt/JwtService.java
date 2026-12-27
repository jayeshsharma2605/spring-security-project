package com.example.jpa.auth.jwt;

import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Date;
import java.util.List;

/** Creates short-lived ACCESS tokens (JWT). Used at login and at every refresh. */
@Service
public class JwtService {

    /** Claim holding the user's token_version (see TokenVersionService). */
    public static final String VERSION_CLAIM = "ver";

    private final JwtProperties jwtProperties;
    private final SecretKey secretKey;
    private final TokenVersionService tokenVersionService;

    public JwtService(JwtProperties jwtProperties, SecretKey secretKey, TokenVersionService tokenVersionService) {
        this.jwtProperties = jwtProperties;
        this.secretKey = secretKey;
        this.tokenVersionService = tokenVersionService;
    }

    /**
     * @param username    becomes the "sub" claim
     * @param authorities plain strings, e.g. ["ROLE_ADMIN", "student:read"] (claim "authorities")
     */
    public String createAccessToken(String username, Collection<String> authorities) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(username)
                .claim("authorities", List.copyOf(authorities))
                .claim(VERSION_CLAIM, tokenVersionService.currentVersion(username))   // instant revocation
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(jwtProperties.expirationMinutes(), ChronoUnit.MINUTES)))
                .signWith(secretKey)   // jjwt picks HS256/384/512 from the key length
                .compact();
    }

    public long accessTokenTtlSeconds() {
        return jwtProperties.expirationMinutes() * 60;
    }

    public String tokenType() {
        return jwtProperties.tokenPrefix();
    }

    public String authorizationHeaderPrefix() {
        return jwtProperties.authorizationHeaderPrefix();
    }
}
