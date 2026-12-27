package com.example.jpa.auth.jwt;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtTokenVerifierTest {

    private final SecretKey key = Keys.hmacShaKeyFor("test-only-key-not-a-secret-32byt".getBytes(StandardCharsets.UTF_8));
    private final SecretKey otherKey = Keys.hmacShaKeyFor("another-key-also-32-bytes-long!!".getBytes(StandardCharsets.UTF_8));
    private final JwtProperties props = new JwtProperties("unused-here", "Bearer", 15, 7);

    private final TokenVersionService tokenVersionService = mock(TokenVersionService.class);   // returns 0 unless stubbed
    private JwtTokenVerifier verifier;
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    @BeforeEach
    void setUp() {
        verifier = new JwtTokenVerifier(props, key, tokenVersionService);
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private String token(SecretKey signingKey, Instant expiresAt) {
        return Jwts.builder()
                .subject("riya@example.com")
                .claim("authorities", List.of("ROLE_STUDENT", "student:read"))
                .claim("ver", 0)
                .issuedAt(Date.from(Instant.now().minus(1, ChronoUnit.HOURS)))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
    }

    private MockHttpServletRequest requestWith(String authorizationHeader) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/students");
        if (authorizationHeader != null) {
            request.addHeader("Authorization", authorizationHeader);
        }
        return request;
    }

    @Test
    void validToken_logsUserIn_withAuthoritiesFromToken() throws Exception {
        String jwt = token(key, Instant.now().plus(10, ChronoUnit.MINUTES));
        // capture the context while the chain runs (the filter chain is where the controller would be)
        final Authentication[] seen = new Authentication[1];
        MockFilterChain capturing = new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                seen[0] = SecurityContextHolder.getContext().getAuthentication();
            }
        };

        verifier.doFilter(requestWith("Bearer " + jwt), response, capturing);

        assertThat(seen[0]).isNotNull();
        assertThat(seen[0].getName()).isEqualTo("riya@example.com");
        assertThat(seen[0].getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_STUDENT", "student:read");
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void expiredToken_is401_andRequestStops() throws Exception {
        String jwt = token(key, Instant.now().minus(1, ChronoUnit.MINUTES));

        verifier.doFilter(requestWith("Bearer " + jwt), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("expired");
        assertThat(chain.getRequest()).isNull();   // the chain was never called
    }

    @Test
    void tokenSignedWithAnotherKey_is401() throws Exception {
        String forged = token(otherKey, Instant.now().plus(10, ChronoUnit.MINUTES));

        verifier.doFilter(requestWith("Bearer " + forged), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void tamperedToken_is401() throws Exception {
        // Attacker edits the payload (riya -> admin, + more authorities) but can't re-sign it without the key
        String jwt = token(key, Instant.now().plus(10, ChronoUnit.MINUTES));
        String[] parts = jwt.split("\\.");   // header.payload.signature
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("riya@example.com", "admin")
                .replace("student:read", "user:manage");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String tampered = parts[0] + "." + forgedPayload + "." + parts[2];

        verifier.doFilter(requestWith("Bearer " + tampered), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void garbageToken_is401() throws Exception {
        verifier.doFilter(requestWith("Bearer not-a-jwt"), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void revokedToken_olderVersion_is401_immediately() throws Exception {
        String jwt = token(key, Instant.now().plus(10, ChronoUnit.MINUTES));      // carries ver = 0
        when(tokenVersionService.currentVersion("riya@example.com")).thenReturn(1);   // password changed since

        verifier.doFilter(requestWith("Bearer " + jwt), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("revoked");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void disabledUser_is401_immediately() throws Exception {
        String jwt = token(key, Instant.now().plus(10, ChronoUnit.MINUTES));
        when(tokenVersionService.currentVersion("riya@example.com")).thenReturn(TokenVersionService.NO_ACTIVE_USER);

        verifier.doFilter(requestWith("Bearer " + jwt), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void tokenWithoutVersionClaim_is401() throws Exception {
        String noVersion = Jwts.builder().subject("riya@example.com")
                .claim("authorities", List.of("student:read"))
                .expiration(Date.from(Instant.now().plus(10, ChronoUnit.MINUTES)))
                .signWith(key).compact();

        verifier.doFilter(requestWith("Bearer " + noVersion), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void noBearerHeader_passesThrough_withoutLoggingAnyoneIn() throws Exception {
        verifier.doFilter(requestWith("Basic YWRtaW46YWRtaW4xMjM="), response, chain);

        assertThat(chain.getRequest()).isNotNull();   // continued to the next filter
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }
}
