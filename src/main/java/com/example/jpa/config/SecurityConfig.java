package com.example.jpa.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/*
 * This API is now a RESOURCE SERVER: it no longer logs anyone in and no longer issues tokens.
 * Users log in at auth-server (single sign-on), which issues the access tokens; this API only checks them.
 *
 * Every request must carry "Authorization: Bearer <access token from auth-server>". The token is checked
 * by the JwtDecoder in AuthServerTokenConfig:
 *   - signature  with auth-server's public key (JWKS, found through the issuer's discovery document)
 *   - exp, iss   not expired, issued by OUR auth-server
 *   - aud        meant for THIS application ("student-api"), not for another app
 * Then the "authorities" claim becomes the user's authorities, so every @Can… annotation
 * (@PreAuthorize("hasAuthority('student:read')")) and ProfileSecurity work exactly as before.
 *
 * Plus: is the token still ACTIVE at auth-server (not revoked)? See auth/server/AuthServerTokenConfig.
 *
 * The old login of this API (POST /login, /auth/refresh, /auth/logout, its own JWTs and refresh tokens)
 * has been removed: logging in, sessions and token refresh all happen at auth-server.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // turns on @PreAuthorize / @PostAuthorize
public class SecurityConfig {

    /** Claim in auth-server's access tokens that holds the user's roles and permissions for this API. */
    public static final String AUTHORITIES_CLAIM = "authorities";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Tokens travel in the Authorization header, never in cookies: CSRF does not apply
                .csrf(csrf -> csrf.disable())
                // No server session: every request carries its own token
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/index", "/css/**", "/js/**", "/error").permitAll()
                        .anyRequest().authenticated())        // WHICH permission: @Can… on the controllers
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    /**
     * Token -> logged-in user:
     *   name        = "sub" (auth-server's username), used by ProfileSecurity for ownership
     *   authorities = the "authorities" claim exactly as auth-server wrote it ("ROLE_STUDENT", "student:read", ...)
     */
    public static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter());
        return converter;
    }

    /** Public so the security tests use the very same mapping. */
    public static JwtGrantedAuthoritiesConverter authoritiesConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(AUTHORITIES_CLAIM);   // not the default "scope"/"scp" claim
        authorities.setAuthorityPrefix("");                       // keep "student:read", not "SCOPE_student:read"
        return authorities;
    }
}
