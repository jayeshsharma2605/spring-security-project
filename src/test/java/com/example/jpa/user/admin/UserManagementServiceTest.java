package com.example.jpa.user.admin;

import com.example.jpa.auth.server.AuthServerUsers;
import com.example.jpa.common.exception.BadRequestException;
import com.example.jpa.common.exception.ConflictException;
import com.example.jpa.common.security.TemporaryPasswordGenerator;
import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import com.example.jpa.user.Role;
import com.example.jpa.user.RoleNames;
import com.example.jpa.user.RoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserManagementServiceTest {

    @Mock AppUserRepository appUserRepository;
    @Mock RoleRepository roleRepository;
    @Mock AuthServerUsers authServerUsers;

    UserManagementService service;

    @BeforeEach
    void setUp() {
        service = new UserManagementService(appUserRepository, roleRepository,
                new BCryptPasswordEncoder(4), new TemporaryPasswordGenerator(), authServerUsers);
    }

    @Test
    void create_staffUser_returnsTemporaryPasswordAndRole() {
        when(appUserRepository.existsByUsername("priya")).thenReturn(false);
        when(roleRepository.findByName("ADMINTRAINEE")).thenReturn(Optional.of(new Role("ADMINTRAINEE", "")));
        when(appUserRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = service.create(new CreateUserRequest(" Priya ", Set.of("admintrainee")));

        assertThat(result.username()).isEqualTo("priya");
        assertThat(result.roles()).containsExactly("ADMINTRAINEE");
        assertThat(result.temporaryPassword()).hasSize(12);
        // the login itself is created at auth-server, with the same temporary password and role
        verify(authServerUsers).createUser("priya", result.temporaryPassword(), null, "ADMINTRAINEE");
    }

    @Test
    void create_studentRole_isRefused() {
        when(appUserRepository.existsByUsername("x")).thenReturn(false);

        assertThatThrownBy(() -> service.create(new CreateUserRequest("x", Set.of(RoleNames.STUDENT))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("POST /students");
    }

    @Test
    void create_existingUsername_isConflict() {
        when(appUserRepository.existsByUsername("priya")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateUserRequest("priya", Set.of("ADMINTRAINEE"))))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void disable_ownAccount_isRefused() {
        AppUser admin = new AppUser("admin", "h");
        when(appUserRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.setEnabled(1L, false, "admin"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("your own");
    }

    @Test
    void disable_lastActiveAdmin_isRefused() {
        AppUser onlyAdmin = new AppUser("boss", "h");
        onlyAdmin.addRole(new Role(RoleNames.ADMIN, ""));
        when(appUserRepository.findById(2L)).thenReturn(Optional.of(onlyAdmin));
        when(appUserRepository.findAll()).thenReturn(List.of(onlyAdmin));

        assertThatThrownBy(() -> service.setEnabled(2L, false, "someone-else"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("last active admin");
    }

    @Test
    void disable_trainee_works() {
        AppUser trainee = new AppUser("priya", "h");
        trainee.addRole(new Role(RoleNames.ADMINTRAINEE, ""));
        when(appUserRepository.findById(3L)).thenReturn(Optional.of(trainee));

        var result = service.setEnabled(3L, false, "admin");

        assertThat(result.enabled()).isFalse();
        assertThat(trainee.isEnabled()).isFalse();
        verify(authServerUsers).setEnabled("priya", false);   // disabled at auth-server: logged out everywhere
    }
}
