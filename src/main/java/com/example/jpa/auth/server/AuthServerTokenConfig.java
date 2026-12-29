package com.example.jpa.auth.server;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * How this API checks auth-server's access tokens (the JwtDecoder used by SecurityConfig):
 *
 *   signature  auth-server's public keys (JWKS, found through the issuer's discovery document, on first use)
 *   exp, iss   not expired, issued by OUR auth-server
 *   aud        meant for THIS application (student-api)
 *   active     still active at auth-server (ActiveTokenValidator; off with
 *              app.auth-server.introspection.enabled=false)
 */
@Configuration
public class AuthServerTokenConfig {

    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
            @Value("${spring.security.oauth2.resourceserver.jwt.audiences}") String audience,
            @Value("${app.auth-server.introspection.enabled:true}") boolean introspectionEnabled,
            @Value("${app.auth-server.introspection.client-id:student-api}") String clientId,
            @Value("${app.auth-server.introspection.client-secret:}") String clientSecret,
            @Value("${app.auth-server.introspection.cache:30s}") Duration cache) {

        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(JwtValidators.createDefaultWithIssuer(issuer));
        validators.add(new JwtClaimValidator<Collection<String>>("aud", aud -> aud != null && aud.contains(audience)));

        if (introspectionEnabled) {
            if (clientSecret.isBlank()) {
                throw new IllegalStateException("app.auth-server.introspection.client-secret is not set "
                        + "(local.properties or AUTH_SERVER_INTROSPECTION_SECRET), or set "
                        + "app.auth-server.introspection.enabled=false");
            }
            RestClient restClient = RestClient.builder()
                    .defaultHeaders(headers -> headers.setBasicAuth(clientId, clientSecret))
                    .defaultHeader(HttpHeaders.ACCEPT, "application/json")
                    .build();
            validators.add(new ActiveTokenValidator(restClient, issuer + "/oauth2/introspect", cache,
                    Clock.systemUTC()));
        }

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withIssuerLocation(issuer).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validators));
        return decoder;
    }
}
