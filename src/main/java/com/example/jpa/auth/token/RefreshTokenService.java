package com.example.jpa.auth.token;

import com.example.jpa.auth.jwt.JwtProperties;
import com.example.jpa.auth.jwt.TokenVersionService;
import com.example.jpa.common.exception.UnauthorizedException;
import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Refresh tokens, following current best practice (OAuth 2.0 Security BCP):
 *  - opaque random value (not a JWT), 256 bits, stored only as a SHA-256 hash
 *  - ROTATION: every use returns a new token and revokes the old one
 *  - REUSE DETECTION: presenting an already-used token revokes the whole family (likely theft)
 *  - revoked for the whole user on logout-everywhere events (password change, disable, ...)
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final String INVALID = "Refresh token is not valid, log in again";

    private final RefreshTokenRepository refreshTokenRepository;
    private final AppUserRepository appUserRepository;
    private final JwtProperties jwtProperties;
    private final TokenVersionService tokenVersionService;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository,
                               AppUserRepository appUserRepository,
                               JwtProperties jwtProperties,
                               TokenVersionService tokenVersionService) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.appUserRepository = appUserRepository;
        this.jwtProperties = jwtProperties;
        this.tokenVersionService = tokenVersionService;
    }

    /** Result of a successful refresh: who it is, and their NEW refresh token. */
    public record Rotation(String username, String refreshToken) {
    }

    /** New login: start a new token family. */
    @Transactional
    public String issueForUsername(String username) {
        AppUser user = appUserRepository.findByUsername(username)
                .orElseThrow(() -> new UnauthorizedException("Unknown user"));
        return createAndStore(user, UUID.randomUUID(), Instant.now());
    }

    /**
     * Exchange a refresh token for a new one.
     * noRollbackFor: when reuse is detected we revoke the family AND reject - the revocation must be saved.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Rotation rotate(String rawToken) {
        RefreshToken current = find(rawToken);
        Instant now = Instant.now();

        if (current.isRevoked()) {
            int revoked = refreshTokenRepository.revokeFamily(current.getFamilyId(), now);
            // The thief may also hold a valid access token: kill those too
            tokenVersionService.invalidateAccessTokens(current.getUser());
            log.warn("Refresh token reuse detected for user {} - revoked {} token(s) of family {}",
                    current.getUser().getUsername(), revoked, current.getFamilyId());
            throw new UnauthorizedException("Refresh token was already used, log in again");
        }
        if (current.isExpired(now)) {
            throw new UnauthorizedException("Refresh token has expired, log in again");
        }
        AppUser user = current.getUser();
        if (!user.isEnabled() || !user.isAccountNonLocked() || !user.isAccountNonExpired()) {
            refreshTokenRepository.revokeAllForUser(user.getId(), now);
            throw new UnauthorizedException("Account is disabled");
        }

        current.revoke(now);
        String next = createAndStore(user, current.getFamilyId(), now);
        return new Rotation(user.getUsername(), next);
    }

    /** Logout: revoke this one token (unknown or already revoked tokens are simply ignored). */
    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(hash(rawToken))
                .ifPresent(token -> token.revoke(Instant.now()));
    }

    /**
     * Log the user out on every device, immediately:
     * refresh tokens are revoked AND their access tokens stop working (token_version is increased).
     */
    @Transactional
    public void revokeAllForUser(AppUser user) {
        if (user == null) {
            return;
        }
        if (user.getId() != null) {
            refreshTokenRepository.revokeAllForUser(user.getId(), Instant.now());
        }
        tokenVersionService.invalidateAccessTokens(user);
    }

    /** Every night at 03:30: delete tokens that expired more than a day ago. */
    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void deleteExpiredTokens() {
        int deleted = refreshTokenRepository.deleteExpiredBefore(Instant.now().minus(1, ChronoUnit.DAYS));
        if (deleted > 0) {
            log.info("Deleted {} expired refresh token(s)", deleted);
        }
    }

    public long refreshTokenTtlSeconds() {
        return jwtProperties.refreshTokenDays() * 24 * 60 * 60;
    }

    private RefreshToken find(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new UnauthorizedException(INVALID);
        }
        return refreshTokenRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new UnauthorizedException(INVALID));
    }

    private String createAndStore(AppUser user, UUID familyId, Instant now) {
        byte[] bytes = new byte[32];   // 256 bits of randomness
        random.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokenRepository.save(new RefreshToken(
                user, hash(rawToken), familyId, now, now.plus(jwtProperties.refreshTokenDays(), ChronoUnit.DAYS)));
        return rawToken;
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
