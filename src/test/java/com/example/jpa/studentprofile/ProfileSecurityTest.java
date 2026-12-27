package com.example.jpa.studentprofile;

import com.example.jpa.student.Student;
import com.example.jpa.student.StudentRepository;
import com.example.jpa.user.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileSecurityTest {

    @Mock StudentProfileRepository studentProfileRepository;
    @Mock StudentRepository studentRepository;

    ProfileSecurity profileSecurity;
    StudentProfile riyasProfile;

    @BeforeEach
    void setUp() {
        profileSecurity = new ProfileSecurity(studentProfileRepository, studentRepository);
        Student riya = new Student("Riya", "Patil", "riya@example.com");
        riya.setUser(new AppUser("riya@example.com", "hash"));
        riyasProfile = new StudentProfile("bio");
        riyasProfile.setStudent(riya);
    }

    private Authentication loggedInAs(String username) {
        return new UsernamePasswordAuthenticationToken(username, null, List.of());
    }

    @Test
    void owner_isAllowed() {
        when(studentProfileRepository.findById(1)).thenReturn(Optional.of(riyasProfile));

        assertThat(profileSecurity.isProfileOwner(1, loggedInAs("riya@example.com"))).isTrue();
    }

    @Test
    void someoneElse_isNotAllowed() {
        when(studentProfileRepository.findById(1)).thenReturn(Optional.of(riyasProfile));

        assertThat(profileSecurity.isProfileOwner(1, loggedInAs("student"))).isFalse();
    }

    @Test
    void unknownProfile_isNotAllowed() {
        when(studentProfileRepository.findById(2)).thenReturn(Optional.empty());

        assertThat(profileSecurity.isProfileOwner(2, loggedInAs("riya@example.com"))).isFalse();
    }

    @Test
    void studentWithoutLogin_hasNoOwner() {
        riyasProfile.getStudent().setUser(null);
        when(studentProfileRepository.findById(1)).thenReturn(Optional.of(riyasProfile));

        assertThat(profileSecurity.isProfileOwner(1, loggedInAs("riya@example.com"))).isFalse();
    }
}
