package com.example.jpa.student;

import com.example.jpa.auth.token.RefreshTokenService;
import com.example.jpa.common.exception.BadRequestException;
import com.example.jpa.common.exception.ConflictException;
import com.example.jpa.common.security.TemporaryPasswordGenerator;
import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import com.example.jpa.user.RoleNames;
import com.example.jpa.user.RoleRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates and manages the login account (app_user) that belongs to a student.
 * Username = the student's email. The password starts as a random temporary password,
 * which is shown only once and should be changed with PUT /account/password.
 */
@Service
public class StudentLoginService {

    private final AppUserRepository appUserRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final TemporaryPasswordGenerator passwordGenerator;
    private final RefreshTokenService refreshTokenService;

    public StudentLoginService(AppUserRepository appUserRepository,
                               RoleRepository roleRepository,
                               PasswordEncoder passwordEncoder,
                               TemporaryPasswordGenerator passwordGenerator,
                               RefreshTokenService refreshTokenService) {
        this.appUserRepository = appUserRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordGenerator = passwordGenerator;
        this.refreshTokenService = refreshTokenService;
    }

    /** The new account plus its plain temporary password (never stored, only returned once). */
    public record StudentLogin(AppUser user, String temporaryPassword) {
    }

    @Transactional
    public StudentLogin createLogin(String email) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("email is required to create the student's login");
        }
        String username = email.trim().toLowerCase();
        if (appUserRepository.existsByUsername(username)) {
            throw new ConflictException("A login with username " + username + " already exists");
        }

        String temporaryPassword = passwordGenerator.generate();
        AppUser user = new AppUser(username, passwordEncoder.encode(temporaryPassword));
        user.addRole(roleRepository.findByName(RoleNames.STUDENT)
                .orElseThrow(() -> new IllegalStateException("STUDENT role is missing")));
        return new StudentLogin(appUserRepository.save(user), temporaryPassword);
    }

    /** Gives the user a new temporary password and returns it (e.g. "forgot password" handled by an admin). */
    @Transactional
    public String resetPassword(AppUser user) {
        String temporaryPassword = passwordGenerator.generate();
        user.setPassword(passwordEncoder.encode(temporaryPassword));
        user.setEnabled(true);
        appUserRepository.save(user);
        refreshTokenService.revokeAllForUser(user);   // old sessions end with the old password
        return temporaryPassword;
    }

    /** Blocks the login without deleting it (keeps history; can be re-enabled). */
    @Transactional
    public void disable(AppUser user) {
        user.setEnabled(false);
        appUserRepository.save(user);
        refreshTokenService.revokeAllForUser(user);   // no new access tokens for this account
    }
}
