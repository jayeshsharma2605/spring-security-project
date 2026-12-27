package com.example.jpa.auth.token;

import com.example.jpa.auth.jwt.JwtProperties;
import com.example.jpa.auth.jwt.TokenVersionService;
import com.example.jpa.common.exception.UnauthorizedException;
import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock AppUserRepository appUserRepository;
    @Mock TokenVersionService tokenVersionService;

    RefreshTokenService service;
    AppUser riya;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(refreshTokenRepository, appUserRepository,
                new JwtProperties("unused", "Bearer", 15, 7), tokenVersionService);
        riya = new AppUser("riya@example.com", "hash");
    }

    private RefreshToken stored(String raw, UUID family, Instant expiresAt) {
        return new RefreshToken(riya, RefreshTokenService.hash(raw), family, Instant.now().minus(1, ChronoUnit.HOURS), expiresAt);
    }

    @Test
    void issue_storesOnlyTheHash_andReturnsTheRawToken() {
        when(appUserRepository.findByUsername("riya@example.com")).thenReturn(Optional.of(riya));
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);

        String raw = service.issueForUsername("riya@example.com");

        verify(refreshTokenRepository).save(saved.capture());
        assertThat(raw).hasSizeGreaterThanOrEqualTo(43);                        // 256 bits, Base64url
        assertThat(saved.getValue().getTokenHash()).isEqualTo(RefreshTokenService.hash(raw)).isNotEqualTo(raw);
        assertThat(saved.getValue().getExpiresAt()).isAfter(Instant.now().plus(6, ChronoUnit.DAYS));
    }

    @Test
    void rotate_revokesOldToken_andIssuesNewOneInSameFamily() {
        UUID family = UUID.randomUUID();
        RefreshToken current = stored("old-token", family, Instant.now().plus(5, ChronoUnit.DAYS));
        when(refreshTokenRepository.findByTokenHash(RefreshTokenService.hash("old-token"))).thenReturn(Optional.of(current));
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);

        RefreshTokenService.Rotation rotation = service.rotate("old-token");

        assertThat(rotation.username()).isEqualTo("riya@example.com");
        assertThat(rotation.refreshToken()).isNotEqualTo("old-token");
        assertThat(current.isRevoked()).isTrue();                              // old one can't be used again
        verify(refreshTokenRepository).save(saved.capture());
        assertThat(saved.getValue().getFamilyId()).isEqualTo(family);
    }

    @Test
    void rotate_reusedToken_revokesWholeFamily_andRejects() {
        UUID family = UUID.randomUUID();
        RefreshToken alreadyUsed = stored("used-token", family, Instant.now().plus(5, ChronoUnit.DAYS));
        alreadyUsed.revoke(Instant.now().minus(1, ChronoUnit.MINUTES));
        when(refreshTokenRepository.findByTokenHash(RefreshTokenService.hash("used-token"))).thenReturn(Optional.of(alreadyUsed));

        assertThatThrownBy(() -> service.rotate("used-token"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("already used");
        verify(refreshTokenRepository).revokeFamily(eq(family), any(Instant.class));
        verify(tokenVersionService).invalidateAccessTokens(riya);   // the thief's access token dies too
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rotate_expiredToken_isRejected() {
        RefreshToken expired = stored("expired", UUID.randomUUID(), Instant.now().minus(1, ChronoUnit.MINUTES));
        when(refreshTokenRepository.findByTokenHash(RefreshTokenService.hash("expired"))).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.rotate("expired"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void rotate_unknownToken_isRejected() {
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("made-up")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rotate_disabledUser_isRejected_andAllTheirTokensRevoked() {
        riya.setEnabled(false);
        RefreshToken token = stored("token", UUID.randomUUID(), Instant.now().plus(5, ChronoUnit.DAYS));
        when(refreshTokenRepository.findByTokenHash(RefreshTokenService.hash("token"))).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.rotate("token"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("disabled");
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void logout_revokesTheToken() {
        RefreshToken token = stored("token", UUID.randomUUID(), Instant.now().plus(5, ChronoUnit.DAYS));
        when(refreshTokenRepository.findByTokenHash(RefreshTokenService.hash("token"))).thenReturn(Optional.of(token));

        service.revoke("token");

        assertThat(token.isRevoked()).isTrue();
    }
}
