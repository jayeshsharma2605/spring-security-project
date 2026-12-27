package com.example.jpa.auth.jwt;

import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Instant revocation of ACCESS tokens.
 * Every access token carries the user's token_version (claim "ver"); JwtTokenVerifier compares it with
 * currentVersion(...) on each request. Bumping the version (logout everywhere) makes all older tokens fail.
 *
 * Cost: one small query per user per cache period, not per request.
 * Staleness: on THIS instance the cache is cleared right after the change is committed, so revocation is
 * instant. With several app instances, another instance may trust its cache for up to cacheTtl - for
 * strict multi-instance setups, use a shared cache (e.g. Redis) or set the TTL to 0.
 */
@Service
public class TokenVersionService {

    /** Returned for unknown, disabled or locked users: never matches a token's version. */
    public static final int NO_ACTIVE_USER = -1;

    private final AppUserRepository appUserRepository;
    private final Duration cacheTtl;
    private final Map<String, CachedVersion> cache = new ConcurrentHashMap<>();

    private record CachedVersion(int version, Instant loadedAt) {
    }

    public TokenVersionService(AppUserRepository appUserRepository,
                               @Value("${app.jwt.token-version-cache-seconds:10}") long cacheSeconds) {
        this.appUserRepository = appUserRepository;
        this.cacheTtl = Duration.ofSeconds(cacheSeconds);
    }

    /** Current version of an active user, or NO_ACTIVE_USER. Cached for cacheTtl. */
    public int currentVersion(String username) {
        Instant now = Instant.now();
        CachedVersion cached = cache.get(username);
        if (cached != null && cached.loadedAt().plus(cacheTtl).isAfter(now)) {
            return cached.version();
        }
        int version = appUserRepository.findActiveTokenVersion(username).orElse(NO_ACTIVE_USER);
        cache.put(username, new CachedVersion(version, now));
        return version;
    }

    /**
     * Invalidate every access token of this user (call inside the transaction that changes the user).
     * The entity is managed, so the new version is saved on commit; the cache is cleared AFTER the commit,
     * otherwise a request arriving in between could re-cache the old version.
     */
    public void invalidateAccessTokens(AppUser user) {
        user.incrementTokenVersion();
        evictAfterCommit(user.getUsername());
    }

    /** Forget the cached version (e.g. the user was disabled or enabled). */
    public void evictAfterCommit(String username) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cache.remove(username);
                }
            });
        } else {
            cache.remove(username);
        }
    }
}
