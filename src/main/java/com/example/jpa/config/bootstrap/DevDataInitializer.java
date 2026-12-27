package com.example.jpa.config.bootstrap;

import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import com.example.jpa.user.RoleNames;
import com.example.jpa.user.RoleRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demo users with easy passwords, ONLY for local development.
 * Active only with the "dev" profile (spring.profiles.active=dev) - never in production.
 * Runs after DataInitializer (@Order(2)), so the roles already exist.
 */
@Component
@Profile("dev")
@Order(2)
public class DevDataInitializer implements CommandLineRunner {

    private final AppUserRepository appUserRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public DevDataInitializer(AppUserRepository appUserRepository,
                              RoleRepository roleRepository,
                              PasswordEncoder passwordEncoder) {
        this.appUserRepository = appUserRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        createIfMissing("student", "student123", RoleNames.STUDENT);
        createIfMissing("trainee", "trainee123", RoleNames.ADMINTRAINEE);
    }

    private void createIfMissing(String username, String rawPassword, String roleName) {
        if (appUserRepository.existsByUsername(username)) {
            return;
        }
        AppUser user = new AppUser(username, passwordEncoder.encode(rawPassword));
        user.addRole(roleRepository.findByName(roleName).orElseThrow());
        appUserRepository.save(user);
    }
}
