package com.example.jpa.auth.user;

import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import com.example.jpa.user.Permission;
import com.example.jpa.user.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JpaSecurityUserDaoTest {

    @Mock AppUserRepository appUserRepository;

    @Test
    void authorities_areRoles_plusRolePermissions_plusDirectPermissions() {
        Role trainee = new Role("ADMINTRAINEE", "");
        trainee.getPermissions().add(new Permission("student:read", ""));
        trainee.getPermissions().add(new Permission("course:read", ""));
        AppUser user = new AppUser("priya", "hash");
        user.addRole(trainee);
        user.addPermission(new Permission("student:write", ""));   // granted directly
        when(appUserRepository.findByUsername("priya")).thenReturn(Optional.of(user));

        var dao = new JpaSecurityUserDao(appUserRepository);
        SecurityUser loaded = dao.selectSecurityUserByUsername("priya").orElseThrow();

        assertThat(loaded.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_ADMINTRAINEE", "student:read", "course:read", "student:write");
        assertThat(loaded.getPassword()).isEqualTo("hash");
    }

    @Test
    void unknownUser_isEmpty() {
        when(appUserRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThat(new JpaSecurityUserDao(appUserRepository)
                .selectSecurityUserByUsername("ghost")).isEmpty();
    }
}
