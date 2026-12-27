package com.example.jpa.auth.token;

import com.example.jpa.auth.jwt.JwtService;
import com.example.jpa.auth.user.DatabaseUserDetailsService;
import com.example.jpa.common.exception.UnauthorizedException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Token endpoints. (Login itself is POST /login, handled by JwtUsernameAndPasswordAuthenticationFilter.)
 * Both endpoints are public in SecurityConfig: the refresh token in the body is the credential.
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final DatabaseUserDetailsService userDetailsService;

    public AuthController(RefreshTokenService refreshTokenService,
                          JwtService jwtService,
                          DatabaseUserDetailsService userDetailsService) {
        this.refreshTokenService = refreshTokenService;
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    /**
     * New access token + new refresh token (the old refresh token can't be used again).
     * Authorities are re-read from the database here, so permission changes apply at the next refresh.
     */
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(request.refreshToken());

        UserDetails user;
        try {
            user = userDetailsService.loadUserByUsername(rotation.username());
        } catch (UsernameNotFoundException e) {
            throw new UnauthorizedException("User no longer exists");
        }
        List<String> authorities = user.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();

        return new TokenResponse(
                jwtService.createAccessToken(user.getUsername(), authorities),
                rotation.refreshToken(),
                jwtService.tokenType(),
                jwtService.accessTokenTtlSeconds());
    }

    /**
     * Logout from THIS device: the refresh token stops working; this device's access token runs out
     * within 15 minutes. (Logout everywhere, with instant access-token revocation, happens on password
     * change / reset / disable - see RefreshTokenService.revokeAllForUser.)
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshTokenRequest request) {
        refreshTokenService.revoke(request.refreshToken());
    }
}
