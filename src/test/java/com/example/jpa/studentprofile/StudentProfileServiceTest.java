package com.example.jpa.studentprofile;

import com.example.jpa.common.exception.BadRequestException;
import com.example.jpa.common.exception.ConflictException;
import com.example.jpa.common.exception.NotFoundException;
import com.example.jpa.student.Student;
import com.example.jpa.student.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentProfileServiceTest {

    @Mock StudentProfileRepository studentProfileRepository;
    @Mock StudentRepository studentRepository;

    StudentProfileService service;

    @BeforeEach
    void setUp() {
        service = new StudentProfileService(studentProfileRepository, studentRepository, new StudentProfileMapper());
    }

    @Test
    void create_withoutStudentId_isBadRequest() {
        assertThatThrownBy(() -> service.create(new StudentProfileRequest("bio", null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_unknownStudent_isNotFound() {
        when(studentRepository.findById(9)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(new StudentProfileRequest("bio", 9)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void create_secondProfileForSameStudent_isConflict() {
        Student student = new Student("Riya", "Patil", "riya@example.com");
        student.setId(1);
        when(studentRepository.findById(1)).thenReturn(Optional.of(student));
        when(studentProfileRepository.existsByStudentId(1)).thenReturn(true);

        assertThatThrownBy(() -> service.create(new StudentProfileRequest("bio", 1)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void create_savesProfileLinkedToStudent() {
        Student student = new Student("Riya", "Patil", "riya@example.com");
        student.setId(1);
        when(studentRepository.findById(1)).thenReturn(Optional.of(student));
        when(studentProfileRepository.existsByStudentId(1)).thenReturn(false);
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = service.create(new StudentProfileRequest("Loves Java", 1));

        assertThat(result.bio()).isEqualTo("Loves Java");
        assertThat(result.studentId()).isEqualTo(1);
        assertThat(result.studentName()).isEqualTo("Riya Patil");
    }

    @Test
    void update_changesOnlyTheBio() {
        Student student = new Student("Riya", "Patil", "riya@example.com");
        student.setId(1);
        StudentProfile profile = new StudentProfile("old");
        profile.setStudent(student);
        when(studentProfileRepository.findById(5)).thenReturn(Optional.of(profile));

        var result = service.update(5, new StudentProfileRequest("new bio", 999));

        assertThat(result.bio()).isEqualTo("new bio");
        assertThat(result.studentId()).isEqualTo(1);   // studentId in the body is ignored on update
    }
}
