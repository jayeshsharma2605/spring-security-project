package com.example.jpa.auth.jwt;

import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.crypto.SecretKey;

/**
 * Builds the JWT signing key ONCE at startup, shared by the login filter (signs tokens)
 * and the token verifier (checks them).
 * Fails at startup - not on the first login - if the key is missing or too short.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtKeyConfig {

    @Bean
    public SecretKey jwtSigningKey(JwtProperties jwtProperties) {
        String base64Key = jwtProperties.secretKey();
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalStateException(
                    "app.jwt.secret-key is not set. Set the JWT_SECRET_KEY environment variable "
                    + "(or app.jwt.secret-key in local.properties) to a Base64 key of at least 32 bytes, "
                    + "e.g. the output of: openssl rand -base64 32");
        }
        // Keys.hmacShaKeyFor throws WeakKeyException if the key is shorter than 256 bits
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Key));
    }
}
