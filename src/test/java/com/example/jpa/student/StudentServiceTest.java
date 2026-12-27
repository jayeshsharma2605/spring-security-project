package com.example.jpa.student;

import com.example.jpa.common.exception.ConflictException;
import com.example.jpa.common.exception.NotFoundException;
import com.example.jpa.school.School;
import com.example.jpa.school.SchoolRepository;
import com.example.jpa.user.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentServiceTest {

    @Mock StudentRepository studentRepository;
    @Mock SchoolRepository schoolRepository;
    @Mock StudentLoginService studentLoginService;

    StudentService studentService;

    @BeforeEach
    void setUp() {
        studentService = new StudentService(new StudentMapper(), studentRepository, schoolRepository, studentLoginService);
    }

    @Test
    void create_savesStudentWithLinkedLogin_andReturnsTemporaryPassword() {
        AppUser login = new AppUser("riya@example.com", "hash");
        when(studentRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(studentLoginService.createLogin("riya@example.com"))
                .thenReturn(new StudentLoginService.StudentLogin(login, "Temp12345678"));
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = studentService.create(new CreateStudentRequest("Riya", "Patil", "Riya@Example.com", null));

        assertThat(result.username()).isEqualTo("riya@example.com");
        assertThat(result.temporaryPassword()).isEqualTo("Temp12345678");
        assertThat(result.email()).isEqualTo("riya@example.com");   // stored in lower case
        verify(studentRepository).save(any(Student.class));
    }

    @Test
    void create_duplicateEmail_throwsConflict_andCreatesNoLogin() {
        when(studentRepository.existsByEmailIgnoreCase("riya@example.com")).thenReturn(true);

        assertThatThrownBy(() -> studentService.create(new CreateStudentRequest("Riya", "Patil", "riya@example.com", null)))
                .isInstanceOf(ConflictException.class);
        verify(studentLoginService, never()).createLogin(anyString());
    }

    @Test
    void create_unknownSchool_throwsNotFound() {
        when(studentRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(schoolRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> studentService.create(new CreateStudentRequest("Riya", "Patil", "riya@example.com", 99)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("School 99");
    }

    @Test
    void create_withSchool_setsSchoolOnResponse() {
        School school = new School(7, "Pune Public School");
        when(studentRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(schoolRepository.findById(7)).thenReturn(Optional.of(school));
        when(studentLoginService.createLogin(anyString()))
                .thenReturn(new StudentLoginService.StudentLogin(new AppUser("a@b.com", "h"), "Temp12345678"));
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        studentService.create(new CreateStudentRequest("A", "B", "a@b.com", 7));

        verify(studentRepository).save(org.mockito.ArgumentMatchers.argThat(s -> s.getSchool() == school));
    }

    @Test
    void findById_unknown_throwsNotFound() {
        when(studentRepository.findById(5)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> studentService.findById(5)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void delete_disablesLogin_thenDeletesStudent() {
        Student student = new Student("Riya", "Patil", "riya@example.com");
        AppUser login = new AppUser("riya@example.com", "hash");
        student.setUser(login);
        when(studentRepository.findById(1)).thenReturn(Optional.of(student));

        studentService.delete(1);

        verify(studentLoginService).disable(login);
        verify(studentRepository).delete(student);
    }
}
