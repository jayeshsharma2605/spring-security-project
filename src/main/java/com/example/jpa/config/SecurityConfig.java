package com.example.jpa.config;

import com.example.jpa.auth.jwt.JwtProperties;
import com.example.jpa.auth.jwt.JwtService;
import com.example.jpa.auth.jwt.JwtTokenVerifier;
import com.example.jpa.auth.jwt.TokenVersionService;
import com.example.jpa.auth.login.JwtUsernameAndPasswordAuthenticationFilter;
import com.example.jpa.auth.token.RefreshTokenService;
import com.example.jpa.auth.user.DatabaseUserDetailsService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import javax.crypto.SecretKey;

/*
 * Spring Security 6+ (Spring Boot 3/4): WebSecurityConfigurerAdapter no longer exists.
 * We declare beans instead:
 *   - SecurityFilterChain        -> which URLs are public / need login
 *   - @EnableMethodSecurity      -> role checks are done with @PreAuthorize on controller methods
 *   - DaoAuthenticationProvider  -> checks logins against users loaded from the database
 *                                   (DatabaseUserDetailsService -> SecurityUserDao -> app_user table)
 *   - PasswordEncoder            -> defined in PasswordConfig (BCrypt), injected here
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // turns on @PreAuthorize / @PostAuthorize
public class SecurityConfig {

    private final PasswordEncoder passwordEncoder;
    private final DatabaseUserDetailsService userDetailsService;
    private final JwtProperties jwtProperties;
    private final SecretKey jwtSigningKey;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final TokenVersionService tokenVersionService;

    public SecurityConfig(PasswordEncoder passwordEncoder,
                          DatabaseUserDetailsService userDetailsService,
                          JwtProperties jwtProperties,
                          SecretKey jwtSigningKey,
                          JwtService jwtService,
                          RefreshTokenService refreshTokenService,
                          TokenVersionService tokenVersionService) {
        this.passwordEncoder = passwordEncoder;
        this.userDetailsService = userDetailsService;
        this.jwtProperties = jwtProperties;
        this.jwtSigningKey = jwtSigningKey;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.tokenVersionService = tokenVersionService;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // REST API tested from Postman: no browser forms, so CSRF protection is turned off.
                .csrf(csrf -> csrf.disable())
                // REST API: no server session/cookie - every request must carry its own credentials
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/index", "/css/**", "/js/**", "/error").permitAll()                        // public (/error: show real error messages)
                        // The refresh token in the body is the credential (no access token needed - it may have expired)
                        .requestMatchers(HttpMethod.POST, "/auth/refresh", "/auth/logout").permitAll()
                        .anyRequest().authenticated()                                                                     // everything else: must be logged in; WHICH role is checked by @PreAuthorize in the controllers
                )
                .authenticationProvider(daoAuthenticationProvider())
                // POST /login with JSON username/password -> checked by the AuthenticationManager, returns access + refresh token
                .addFilter(new JwtUsernameAndPasswordAuthenticationFilter(authenticationManager(), jwtService, refreshTokenService))
                // Every other request: "Authorization: Bearer <token>" -> checked here, right after the login filter
                .addFilterAfter(new JwtTokenVerifier(jwtProperties, jwtSigningKey, tokenVersionService), UsernamePasswordAuthenticationFilter.class)
                .httpBasic(Customizer.withDefaults());   // username + password in each request (Basic Auth)

        return http.build();
    }

    // DAO authentication: load the user from the database, then compare the BCrypt password hash.
    @Bean
    public DaoAuthenticationProvider daoAuthenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    // Used by the JWT login filter to check username + password (same database + BCrypt check as Basic Auth)
    @Bean
    public AuthenticationManager authenticationManager() {
        return new ProviderManager(daoAuthenticationProvider());   // database + BCrypt, as today
    }
}
