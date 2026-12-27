package com.example.jpa.auth.user;

import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import com.example.jpa.user.Permission;
import com.example.jpa.user.Role;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * SecurityUserDao implementation backed by the "app_user" table (PostgreSQL).
 * Loads an AppUser entity and turns it into an SecurityUser (UserDetails) with its authorities,
 * read from the database:
 *   user -> user_role -> app_role -> role_permission -> app_permission   (permissions via roles)
 *   user -> user_permission -> app_permission                            (permissions granted directly)
 */
@Repository("postgres")
public class JpaSecurityUserDao implements SecurityUserDao {

    private final AppUserRepository appUserRepository;

    public JpaSecurityUserDao(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @Override
    public Optional<SecurityUser> selectSecurityUserByUsername(String username) {
        return appUserRepository.findByUsername(username)
                .map(this::toSecurityUser);
    }

    private SecurityUser toSecurityUser(AppUser user) {
        return new SecurityUser(
                new ArrayList<>(toAuthorities(user)),
                user.getPassword(),
                user.getUsername(),
                user.isAccountNonExpired(),
                user.isAccountNonLocked(),
                user.isCredentialsNonExpired(),
                user.isEnabled()
        );
    }

    /**
     * Each role becomes "ROLE_<name>" (for hasRole), and every permission - from the roles
     * and from direct grants - becomes an authority like "student:read" (for hasAuthority).
     * A Set removes duplicates when the same permission comes from two places.
     */
    private Set<SimpleGrantedAuthority> toAuthorities(AppUser user) {
        Set<SimpleGrantedAuthority> authorities = new HashSet<>();
        for (Role role : user.getRoles()) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role.getName()));
            for (Permission permission : role.getPermissions()) {
                authorities.add(new SimpleGrantedAuthority(permission.getName()));
            }
        }
        for (Permission permission : user.getPermissions()) {
            authorities.add(new SimpleGrantedAuthority(permission.getName()));
        }
        return authorities;
    }
}
