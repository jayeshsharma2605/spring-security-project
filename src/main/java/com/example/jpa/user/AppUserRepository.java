package com.example.jpa.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    // Is there at least one user with this role? (joins user_role -> app_role)
    boolean existsByRolesName(String roleName);

    /** token_version of an ENABLED user; empty if the user doesn't exist or is disabled/locked. */
    @Query("""
            select u.tokenVersion from AppUser u
            where u.username = :username and u.enabled = true and u.accountNonLocked = true and u.accountNonExpired = true""")
    java.util.Optional<Integer> findActiveTokenVersion(@Param("username") String username);
}
