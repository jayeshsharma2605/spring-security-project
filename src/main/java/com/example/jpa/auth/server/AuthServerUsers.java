package com.example.jpa.auth.server;

import com.example.jpa.common.exception.ConflictException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Logins live at auth-server. When this API creates a login (a staff user, a student), resets a
 * password or disables someone, it does it THERE, through auth-server's admin API.
 *
 * It calls as itself: client "student-api" gets a service token (client_credentials, scope auth-server)
 * and auth-server only lets it manage users whose roles are all student-api roles.
 * The token is cached until shortly before it expires.
 */
@Component
public class AuthServerUsers {

    /** The application name of this API at auth-server: its roles are granted there. */
    public static final String APPLICATION = "student-api";

    private final RestClient restClient;
    private final String issuer;
    private final String clientId;
    private final String clientSecret;

    private String token;
    private Instant tokenExpiresAt = Instant.EPOCH;

    public AuthServerUsers(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
                           @Value("${app.auth-server.introspection.client-id:student-api}") String clientId,
                           @Value("${app.auth-server.introspection.client-secret:}") String clientSecret) {
        this.restClient = RestClient.builder().baseUrl(issuer).build();
        this.issuer = issuer;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    /** Creates the login at auth-server, with one student-api role. 409 there = ConflictException here. */
    public void createUser(String username, String password, String email, String role) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        if (email != null) {
            body.put("email", email);
        }
        call(() -> restClient.post().uri("/api/admin/users")
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve().toBodilessEntity(), "create user " + username);
        addRole(username, role);
    }

    public void addRole(String username, String role) {
        call(() -> restClient.post().uri("/api/admin/users/{u}/roles", username)
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("application", APPLICATION, "role", role))
                .retrieve().toBodilessEntity(), "add role " + role + " to " + username);
    }

    /** New password; auth-server also ends every session and token of the user. */
    public void setPassword(String username, String password) {
        call(() -> restClient.put().uri("/api/admin/users/{u}/password", username)
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("password", password))
                .retrieve().toBodilessEntity(), "set password of " + username);
    }

    /** Disable (auth-server also revokes everything) or enable the login. */
    public void setEnabled(String username, boolean enabled) {
        call(() -> restClient.post().uri("/api/admin/users/{u}/" + (enabled ? "enable" : "disable"), username)
                .header("Authorization", bearer())
                .retrieve().toBodilessEntity(), (enabled ? "enable " : "disable ") + username);
    }

    /** Where users change their own password (only auth-server can check the current one). */
    public String accountPasswordUrl() {
        return issuer + "/account/password";
    }

    private void call(Runnable request, String what) {
        try {
            request.run();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.CONFLICT) {
                throw new ConflictException("auth-server: " + what + ": " + e.getResponseBodyAsString());
            }
            if (e.getStatusCode() == HttpStatus.UNAUTHORIZED) {
                token = null;                                   // stale token: next call fetches a new one
            }
            throw new IllegalStateException("auth-server refused to " + what + " (" + e.getStatusCode() + "): "
                    + e.getResponseBodyAsString(), e);
        } catch (RestClientException e) {
            throw new IllegalStateException("auth-server could not be reached to " + what, e);
        }
    }

    private synchronized String bearer() {
        if (token == null || Instant.now().isAfter(tokenExpiresAt.minusSeconds(30))) {
            if (clientSecret.isBlank()) {
                throw new IllegalStateException("app.auth-server.introspection.client-secret is not set");
            }
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials");
            form.add("scope", "auth-server");
            Map<?, ?> answer = restClient.post().uri("/oauth2/token")
                    .headers(headers -> headers.setBasicAuth(clientId, clientSecret))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve().body(Map.class);
            if (answer == null || !(answer.get("access_token") instanceof String accessToken)) {
                throw new IllegalStateException("auth-server returned no service token");
            }
            token = accessToken;
            Object expiresIn = answer.get("expires_in");
            tokenExpiresAt = Instant.now().plusSeconds(expiresIn instanceof Number n ? n.longValue() : 60);
        }
        return "Bearer " + token;
    }
}
