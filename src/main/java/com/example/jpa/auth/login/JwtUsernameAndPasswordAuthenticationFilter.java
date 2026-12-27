package com.example.jpa.auth.login;

import com.example.jpa.auth.jwt.JwtService;
import com.example.jpa.auth.token.RefreshTokenService;
import com.example.jpa.auth.token.TokenResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;

/**
 * Login filter: handles POST /login with a JSON body { "username": "...", "password": "..." }.
 * Checks the credentials with the AuthenticationManager (database + BCrypt) and, if they are right,
 * returns { accessToken, refreshToken, tokenType, expiresIn } (and the access token in the Authorization header).
 * Not a @Component on purpose: it is created in SecurityConfig and added to the security chain there,
 * otherwise Spring Boot would also register it as a normal servlet filter (it would run twice).
 */
public class JwtUsernameAndPasswordAuthenticationFilter extends UsernamePasswordAuthenticationFilter {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public JwtUsernameAndPasswordAuthenticationFilter(AuthenticationManager authenticationManager,
                                                      JwtService jwtService,
                                                      RefreshTokenService refreshTokenService) {
        super(authenticationManager);
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request,
                                                HttpServletResponse response) throws AuthenticationException {
        UsernameAndPasswordAuthenticationRequest authenticationRequest;
        try {
            // 1. Read the JSON body into our request record
            authenticationRequest = OBJECT_MAPPER.readValue(
                    request.getInputStream(), UsernameAndPasswordAuthenticationRequest.class);
        } catch (IOException | JacksonException e) {
            // Not a RuntimeException: an AuthenticationException makes Spring answer 401, not 500
            throw new AuthenticationServiceException("Login body must be JSON: { \"username\": \"...\", \"password\": \"...\" }", e);
        }

        // 2. Wrap the credentials in a not-yet-authenticated token
        Authentication authentication = UsernamePasswordAuthenticationToken.unauthenticated(
                authenticationRequest.username(),
                authenticationRequest.password());

        // 3. Let Spring check them: DatabaseUserDetailsService loads the user, BCrypt compares the password.
        //    Wrong username/password -> throws BadCredentialsException -> 401.
        return authenticationManager.authenticate(authentication);
    }

    /**
     * Called only when attemptAuthentication succeeded: create both tokens and send them back.
     * The login request ends here (no chain.doFilter): there is no controller behind /login.
     */
    @Override
    protected void successfulAuthentication(HttpServletRequest request,
                                            HttpServletResponse response,
                                            FilterChain chain,
                                            Authentication authResult) throws IOException, ServletException {
        // Plain strings ("ROLE_ADMIN", "student:read", ...) - easy to read back in the token verifier
        List<String> authorities = authResult.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        String accessToken = jwtService.createAccessToken(authResult.getName(), authorities);
        String refreshToken = refreshTokenService.issueForUsername(authResult.getName());

        TokenResponse body = new TokenResponse(
                accessToken, refreshToken, jwtService.tokenType(), jwtService.accessTokenTtlSeconds());

        response.addHeader(HttpHeaders.AUTHORIZATION, jwtService.authorizationHeaderPrefix() + accessToken);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");   // tokens must never be cached
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        OBJECT_MAPPER.writeValue(response.getWriter(), body);
    }
}
