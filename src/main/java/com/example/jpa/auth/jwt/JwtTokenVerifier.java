package com.example.jpa.auth.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Runs on every request after login. If the request carries "Authorization: Bearer <token>":
 *   - valid token   -> the user (subject) and authorities (claim "authorities") become the logged-in user,
 *                      so @PreAuthorize("hasAuthority('student:read')") and the own-profile checks work
 *   - invalid/expired/tampered token -> 401 with a JSON error, the request goes no further
 *   - revoked token (its "ver" is older than the user's token_version, or the user is disabled) -> 401
 * No Bearer header -> does nothing, so Basic Auth (and the public URLs) still work.
 *
 * Not a @Component on purpose: it is created in SecurityConfig and added to the security chain there,
 * otherwise Spring Boot would also register it as a normal servlet filter (it would run twice).
 */
public class JwtTokenVerifier extends OncePerRequestFilter {

    private final JwtProperties jwtProperties;
    private final SecretKey secretKey;
    private final TokenVersionService tokenVersionService;

    public JwtTokenVerifier(JwtProperties jwtProperties, SecretKey secretKey, TokenVersionService tokenVersionService) {
        this.jwtProperties = jwtProperties;
        this.secretKey = secretKey;
        this.tokenVersionService = tokenVersionService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String authorizationHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        String prefix = jwtProperties.authorizationHeaderPrefix();   // "Bearer "

        // 1. No token: not our job - let the other filters (Basic Auth, login, public URLs) decide
        if (authorizationHeader == null || !authorizationHeader.startsWith(prefix)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorizationHeader.substring(prefix.length()).trim();

        try {
            // 2. Check signature + expiry with the same key that signed it; throws if anything is wrong
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String username = claims.getSubject();

            // 2b. Still valid for this user? (password changed / disabled / stolen token -> version was bumped)
            Number tokenVersion = claims.get(JwtService.VERSION_CLAIM, Number.class);
            if (tokenVersion == null || tokenVersion.intValue() != tokenVersionService.currentVersion(username)) {
                reject(request, response, "Token has been revoked, log in again");
                return;
            }

            Set<SimpleGrantedAuthority> authorities = readAuthorities(claims);

            // 3. Log the user in for this request only (STATELESS: nothing is stored in a session)
            Authentication authentication =
                    UsernamePasswordAuthenticationToken.authenticated(username, null, authorities);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);

        } catch (ExpiredJwtException e) {
            reject(request, response, "Token has expired, log in again");
            return;
        } catch (JwtException | IllegalArgumentException e) {
            // bad signature, tampered, malformed, wrong algorithm, empty token ...
            reject(request, response, "Token is not valid");
            return;
        }

        filterChain.doFilter(request, response);
    }

    /** The "authorities" claim is a list of strings, e.g. ["ROLE_ADMIN", "student:read"]. */
    private Set<SimpleGrantedAuthority> readAuthorities(Claims claims) {
        List<?> raw = claims.get("authorities", List.class);
        if (raw == null) {
            return Set.of();
        }
        return raw.stream()
                .map(String::valueOf)
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toSet());
    }

    /** 401 in the same JSON shape as the rest of the API (see GlobalExceptionHandler / ErrorResponse). */
    private void reject(HttpServletRequest request, HttpServletResponse response, String message) throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("""
                {"timestamp":"%s","status":401,"error":"Unauthorized","message":"%s","path":"%s"}"""
                .formatted(Instant.now(), message, request.getRequestURI()));
    }
}
