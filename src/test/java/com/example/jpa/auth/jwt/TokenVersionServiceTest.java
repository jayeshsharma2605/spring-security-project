package com.example.jpa.auth.jwt;

import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenVersionServiceTest {

    @Mock AppUserRepository appUserRepository;

    TokenVersionService service;

    @BeforeEach
    void setUp() {
        service = new TokenVersionService(appUserRepository, 60);
    }

    @Test
    void version_isCached_soNotEveryRequestHitsTheDatabase() {
        when(appUserRepository.findActiveTokenVersion("riya")).thenReturn(Optional.of(3));

        assertThat(service.currentVersion("riya")).isEqualTo(3);
        assertThat(service.currentVersion("riya")).isEqualTo(3);
        assertThat(service.currentVersion("riya")).isEqualTo(3);

        verify(appUserRepository, times(1)).findActiveTokenVersion("riya");
    }

    @Test
    void disabledOrUnknownUser_isNoActiveUser() {
        when(appUserRepository.findActiveTokenVersion("ghost")).thenReturn(Optional.empty());

        assertThat(service.currentVersion("ghost")).isEqualTo(TokenVersionService.NO_ACTIVE_USER);
    }

    @Test
    void invalidate_bumpsVersion_andClearsCache_soNextCheckSeesNewVersion() {
        AppUser riya = new AppUser("riya", "hash");
        when(appUserRepository.findActiveTokenVersion("riya")).thenReturn(Optional.of(0), Optional.of(1));
        assertThat(service.currentVersion("riya")).isEqualTo(0);   // cached

        service.invalidateAccessTokens(riya);   // no transaction here -> cache cleared immediately

        assertThat(riya.getTokenVersion()).isEqualTo(1);
        assertThat(service.currentVersion("riya")).isEqualTo(1);   // re-read, not the stale cached 0
        verify(appUserRepository, times(2)).findActiveTokenVersion("riya");
    }
}
