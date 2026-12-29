package com.example.jpa.auth.server;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Revocation check for auth-server's access tokens: "is this token STILL active?"
 *
 * A JWT is valid on its own until it expires. When an admin disables a user, changes their password or
 * revokes their sessions, auth-server deletes the user's authorizations, but the JWT itself cannot change.
 * So this API asks auth-server (RFC 7662 token introspection, POST /oauth2/introspect, authenticated as
 * client "student-api"). A revoked token answers {"active": false} and is rejected here.
 *
 * Cost: one call per token per cache period (default 30 s), not one per request. A revoked token therefore
 * stops working within cache-seconds, instead of only when it expires.
 * If auth-server cannot be reached, the token is REJECTED (fail closed): better a 401 than a revoked token.
 */
public class ActiveTokenValidator implements OAuth2TokenValidator<Jwt> {

    private static final Logger log = LoggerFactory.getLogger(ActiveTokenValidator.class);
    private static final OAuth2Error NOT_ACTIVE = new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN,
            "The token is no longer active (revoked at auth-server)", null);
    private static final OAuth2Error CANNOT_CHECK = new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN,
            "The token could not be checked with auth-server", null);
    private static final int MAX_CACHE_ENTRIES = 10_000;

    private record Answer(boolean active, Instant until) {
    }

    private final RestClient restClient;
    private final String introspectionUri;
    private final Duration cacheFor;
    private final Clock clock;
    private final Map<String, Answer> cache = new ConcurrentHashMap<>();

    public ActiveTokenValidator(RestClient restClient, String introspectionUri, Duration cacheFor, Clock clock) {
        this.restClient = restClient;
        this.introspectionUri = introspectionUri;
        this.cacheFor = cacheFor;
        this.clock = clock;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        Instant now = clock.instant();
        String key = jwt.getId() != null ? jwt.getId() : jwt.getTokenValue();

        Answer cached = cache.get(key);
        if (cached != null && cached.until().isAfter(now)) {
            return result(cached.active());
        }
        try {
            boolean active = introspect(jwt.getTokenValue());
            remember(key, active, jwt, now);
            return result(active);
        } catch (RuntimeException e) {
            log.warn("Token introspection at {} failed: {}", introspectionUri, e.getMessage());
            return OAuth2TokenValidatorResult.failure(CANNOT_CHECK);
        }
    }

    private boolean introspect(String token) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("token", token);
        form.add("token_type_hint", "access_token");
        Map<?, ?> response = restClient.post()
                .uri(introspectionUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);
        return response != null && Boolean.TRUE.equals(response.get("active"));
    }

    private void remember(String key, boolean active, Jwt jwt, Instant now) {
        if (cache.size() > MAX_CACHE_ENTRIES) {
            cache.values().removeIf(answer -> !answer.until().isAfter(now));
        }
        Instant until = now.plus(cacheFor);
        if (jwt.getExpiresAt() != null && jwt.getExpiresAt().isBefore(until)) {
            until = jwt.getExpiresAt();                  // never cache longer than the token lives
        }
        cache.put(key, new Answer(active, until));
    }

    private static OAuth2TokenValidatorResult result(boolean active) {
        return active ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(NOT_ACTIVE);
    }
}
