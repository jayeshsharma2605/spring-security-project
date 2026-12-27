package com.example.jpa.config.bootstrap;

import com.example.jpa.common.security.TemporaryPasswordGenerator;
import com.example.jpa.student.Student;
import com.example.jpa.student.StudentLoginService;
import com.example.jpa.student.StudentRepository;
import com.example.jpa.user.AppUser;
import com.example.jpa.user.AppUserRepository;
import com.example.jpa.user.RoleNames;
import com.example.jpa.user.RoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs on every startup, AFTER Flyway has created/updated the tables and seeded roles and
 * permissions (db/migration/V2__seed_roles_and_permissions.sql). It only does what SQL can't:
 *   1. the FIRST admin, only if no user has the ADMIN role yet (password must be BCrypt-hashed)
 *   2. logins for students that were added before logins existed
 * Demo users (student, trainee) are created by DevDataInitializer, only with the "dev" profile.
 */
@Component
@Order(1)
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final AppUserRepository appUserRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final StudentRepository studentRepository;
    private final StudentLoginService studentLoginService;
    private final TemporaryPasswordGenerator passwordGenerator;
    private final String bootstrapAdminUsername;
    private final String bootstrapAdminPassword;

    public DataInitializer(AppUserRepository appUserRepository,
                           RoleRepository roleRepository,
                           PasswordEncoder passwordEncoder,
                           StudentRepository studentRepository,
                           StudentLoginService studentLoginService,
                           TemporaryPasswordGenerator passwordGenerator,
                           @Value("${app.bootstrap.admin.username:admin}") String bootstrapAdminUsername,
                           @Value("${app.bootstrap.admin.password:}") String bootstrapAdminPassword) {
        this.appUserRepository = appUserRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.studentRepository = studentRepository;
        this.studentLoginService = studentLoginService;
        this.passwordGenerator = passwordGenerator;
        this.bootstrapAdminUsername = bootstrapAdminUsername;
        this.bootstrapAdminPassword = bootstrapAdminPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        createBootstrapAdminIfNoAdminExists();
        createLoginsForExistingStudents();
    }

    /**
     * Students added before logins existed get one now (username = email, STUDENT role).
     * The random password is NOT printed: an admin gets one with POST /students/{id}/reset-password.
     */
    private void createLoginsForExistingStudents() {
        for (Student student : studentRepository.findAllByUserIsNull()) {
            String email = student.getEmail();
            if (email == null || email.isBlank()) {
                continue;
            }
            if (appUserRepository.existsByUsername(email.trim().toLowerCase())) {
                // Don't attach someone else's existing account automatically
                log.warn("Student {} not linked: a login named {} already exists", student.getId(), email);
                continue;
            }
            student.setUser(studentLoginService.createLogin(email).user());
            log.info("Created login {} for existing student {}", email, student.getId());
        }
    }

    private void createBootstrapAdminIfNoAdminExists() {
        if (appUserRepository.existsByRolesName(RoleNames.ADMIN)) {
            return;
        }
        if (appUserRepository.existsByUsername(bootstrapAdminUsername)) {
            log.warn("No admin exists, but user '{}' exists without the ADMIN role - not changing it. "
                    + "Set APP_ADMIN_USERNAME to a free username.", bootstrapAdminUsername);
            return;
        }

        boolean generated = bootstrapAdminPassword == null || bootstrapAdminPassword.isBlank();
        String password = generated ? passwordGenerator.generate() : bootstrapAdminPassword;

        AppUser admin = new AppUser(bootstrapAdminUsername, passwordEncoder.encode(password));
        admin.addRole(roleRepository.findByName(RoleNames.ADMIN).orElseThrow());
        appUserRepository.save(admin);

        if (generated) {
            log.warn("""

                    ==========================================================
                     First admin created:  username = {}   password = {}
                     This is shown only once. Change it now: PUT /account/password
                    ==========================================================""", bootstrapAdminUsername, password);
        } else {
            log.info("First admin '{}' created from configuration", bootstrapAdminUsername);
        }
    }
}
