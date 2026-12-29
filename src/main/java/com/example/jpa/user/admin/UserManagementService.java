package com.example.jpa.user.admin;

import com.example.jpa.auth.server.AuthServerUsers;
import com.example.jpa.common.exception.BadRequestException;
import com.example.jpa.common.exception.ConflictException;
import com.example.jpa.common.exception.NotFoundException;
import com.example.jpa.common.security.TemporaryPasswordGenerator;
import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import com.example.jpa.user.Role;
import com.example.jpa.user.RoleNames;
import com.example.jpa.user.RoleRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Admin management of login accounts (staff: admins, trainees, ...).
 * Student logins are created together with the student via POST /students.
 *
 * Since single sign-on the LOGIN itself lives at auth-server: creating, resetting the password and
 * disabling/enabling happen there (AuthServerUsers). The local app_user row stays as this API's link to
 * the person (ownership, students), with the same username.
 */
@Service
public class UserManagementService {

    private final AppUserRepository appUserRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final TemporaryPasswordGenerator passwordGenerator;
    private final AuthServerUsers authServerUsers;

    public UserManagementService(AppUserRepository appUserRepository,
                                 RoleRepository roleRepository,
                                 PasswordEncoder passwordEncoder,
                                 TemporaryPasswordGenerator passwordGenerator,
                                 AuthServerUsers authServerUsers) {
        this.appUserRepository = appUserRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordGenerator = passwordGenerator;
        this.authServerUsers = authServerUsers;
    }

    @Transactional
    public CreatedUserResponse create(CreateUserRequest dto) {
        if (dto.username() == null || dto.username().isBlank()) {
            throw new BadRequestException("username is required");
        }
        if (dto.roles() == null || dto.roles().isEmpty()) {
            throw new BadRequestException("at least one role is required");
        }
        String username = dto.username().trim().toLowerCase();
        if (appUserRepository.existsByUsername(username)) {
            throw new ConflictException("A login with username " + username + " already exists");
        }

        String temporaryPassword = passwordGenerator.generate();
        AppUser user = new AppUser(username, passwordEncoder.encode(temporaryPassword));
        for (String roleName : dto.roles()) {
            String name = roleName.trim().toUpperCase();
            if (name.equals(RoleNames.STUDENT)) {
                // A student login must be linked to a student record, which POST /students does
                throw new BadRequestException("Create students with POST /students (it creates their login too)");
            }
            user.addRole(roleRepository.findByName(name)
                    .orElseThrow(() -> new BadRequestException("Unknown role " + name)));
        }
        // The login itself: at auth-server, with the same roles (student-api roles there)
        List<String> roles = user.getRoles().stream().map(Role::getName).sorted().toList();
        authServerUsers.createUser(username, temporaryPassword, null, roles.getFirst());
        roles.stream().skip(1).forEach(role -> authServerUsers.addRole(username, role));

        AppUser saved = appUserRepository.save(user);
        return new CreatedUserResponse(saved.getId(), saved.getUsername(), roleNames(saved), temporaryPassword);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> findAll() {
        return appUserRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public CreatedUserResponse resetPassword(Long id) {
        AppUser user = getUser(id);
        String temporaryPassword = passwordGenerator.generate();
        user.setPassword(passwordEncoder.encode(temporaryPassword));
        authServerUsers.setPassword(user.getUsername(), temporaryPassword);   // also ends every old session
        return new CreatedUserResponse(user.getId(), user.getUsername(), roleNames(user), temporaryPassword);
    }

    @Transactional
    public UserResponse setEnabled(Long id, boolean enabled, String currentUsername) {
        AppUser user = getUser(id);
        if (!enabled && user.getUsername().equals(currentUsername)) {
            throw new BadRequestException("You can't disable your own account");
        }
        if (!enabled && isLastEnabledAdmin(user)) {
            throw new BadRequestException("You can't disable the last active admin");
        }
        user.setEnabled(enabled);
        authServerUsers.setEnabled(user.getUsername(), enabled);   // disabled = logged out everywhere, at once
        return toResponse(user);
    }

    private boolean isLastEnabledAdmin(AppUser user) {
        boolean isAdmin = roleNames(user).contains(RoleNames.ADMIN);
        if (!isAdmin) {
            return false;
        }
        long enabledAdmins = appUserRepository.findAll().stream()
                .filter(AppUser::isEnabled)
                .filter(u -> roleNames(u).contains(RoleNames.ADMIN))
                .count();
        return enabledAdmins <= 1;
    }

    private AppUser getUser(Long id) {
        return appUserRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("User " + id + " not found"));
    }

    private Set<String> roleNames(AppUser user) {
        return user.getRoles().stream().map(Role::getName).collect(Collectors.toSet());
    }

    private UserResponse toResponse(AppUser user) {
        return new UserResponse(user.getId(), user.getUsername(), roleNames(user), user.isEnabled());
    }
}
