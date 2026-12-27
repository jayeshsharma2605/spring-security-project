package com.example.jpa.user.account;

import com.example.jpa.auth.token.RefreshTokenService;
import com.example.jpa.common.exception.BadRequestException;
import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock AppUserRepository appUserRepository;
    @Mock RefreshTokenService refreshTokenService;

    PasswordEncoder encoder = new BCryptPasswordEncoder(4);   // low cost: fast tests
    AccountService accountService;
    AppUser user;

    @BeforeEach
    void setUp() {
        accountService = new AccountService(appUserRepository, encoder, refreshTokenService);
        user = new AppUser("riya@example.com", encoder.encode("OldPass123"));
        when(appUserRepository.findByUsername("riya@example.com")).thenReturn(Optional.of(user));
    }

    @Test
    void changePassword_storesNewBcryptHash() {
        accountService.changePassword("riya@example.com", new ChangePasswordRequest("OldPass123", "NewPass456"));

        assertThat(encoder.matches("NewPass456", user.getPassword())).isTrue();
        assertThat(user.getPassword()).doesNotContain("NewPass456");
        verify(refreshTokenService).revokeAllForUser(user);   // logged out on every other device
    }

    @Test
    void wrongCurrentPassword_isRejected() {
        assertThatThrownBy(() -> accountService.changePassword("riya@example.com",
                new ChangePasswordRequest("wrong", "NewPass456")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Current password");
        verify(refreshTokenService, never()).revokeAllForUser(user);
    }

    @Test
    void sameAsCurrentPassword_isRejected() {
        assertThatThrownBy(() -> accountService.changePassword("riya@example.com",
                new ChangePasswordRequest("OldPass123", "OldPass123")))
                .isInstanceOf(BadRequestException.class);
    }
}
