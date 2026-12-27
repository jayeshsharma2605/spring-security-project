package com.example.jpa.user.account;

import com.example.jpa.auth.token.RefreshTokenService;
import com.example.jpa.common.exception.BadRequestException;
import com.example.jpa.common.exception.NotFoundException;
import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Actions a logged-in user does on their own account.
 */
@Service
public class AccountService {

    private static final int MIN_PASSWORD_LENGTH = 8;

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    public AccountService(AppUserRepository appUserRepository,
                          PasswordEncoder passwordEncoder,
                          RefreshTokenService refreshTokenService) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional
    public void changePassword(String username, ChangePasswordRequest dto) {
        AppUser user = appUserRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (dto.currentPassword() == null || !passwordEncoder.matches(dto.currentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is wrong");
        }
        if (dto.newPassword() == null || dto.newPassword().length() < MIN_PASSWORD_LENGTH) {
            throw new BadRequestException("New password must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (passwordEncoder.matches(dto.newPassword(), user.getPassword())) {
            throw new BadRequestException("New password must be different from the current one");
        }

        user.setPassword(passwordEncoder.encode(dto.newPassword()));
        appUserRepository.save(user);
        // New password = log out every other device (anyone who had a stolen token loses it)
        refreshTokenService.revokeAllForUser(user);
    }
}
