package com.example.jpa.config.bootstrap;

import com.example.jpa.student.Student;
import com.example.jpa.student.StudentRepository;
import com.example.jpa.studentprofile.StudentProfile;
import com.example.jpa.studentprofile.StudentProfileRepository;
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

import java.util.UUID;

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
    private final StudentRepository studentRepository;
    private final StudentProfileRepository studentProfileRepository;

    public DevDataInitializer(AppUserRepository appUserRepository,
                              RoleRepository roleRepository,
                              PasswordEncoder passwordEncoder,
                              StudentRepository studentRepository,
                              StudentProfileRepository studentProfileRepository) {
        this.appUserRepository = appUserRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.studentRepository = studentRepository;
        this.studentProfileRepository = studentProfileRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        createIfMissing("student", "student123", RoleNames.STUDENT);
        createIfMissing("trainee", "trainee123", RoleNames.ADMINTRAINEE);
        linkAuthServerStudent();
    }

    /**
     * Single sign-on: users now log in at auth-server, and this API only receives their token.
     * Ownership ("my own profile") compares the student's linked app_user.username with the token's
     * "sub" (auth-server's username). This creates a student linked to auth-server's demo user
     * "student1", so the _own rules can be tested end to end. Its local password is random and never
     * used: the real password lives in auth-server.
     */
    private void linkAuthServerStudent() {
        String subject = "student1";   // = auth-server username = token "sub"
        if (appUserRepository.existsByUsername(subject)
                || studentRepository.existsByEmailIgnoreCase("student1@example.com")) {
            return;   // already linked (every start after the first), or the email is taken
        }
        AppUser link = new AppUser(subject, passwordEncoder.encode(UUID.randomUUID().toString()));
        link.addRole(roleRepository.findByName(RoleNames.STUDENT).orElseThrow());
        appUserRepository.save(link);

        Student student = new Student("Sam", "Student", "student1@example.com");
        student.setUser(link);
        studentRepository.save(student);

        StudentProfile profile = new StudentProfile("Sam's profile (linked to auth-server user student1)");
        profile.setStudent(student);
        studentProfileRepository.save(profile);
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
