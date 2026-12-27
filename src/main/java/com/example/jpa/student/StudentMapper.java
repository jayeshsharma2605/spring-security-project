package com.example.jpa.student;

import com.example.jpa.school.School;
import org.springframework.stereotype.Component;

/** Converts between Student (JPA entity) and the DTOs used by the API. */
@Component
public class StudentMapper {

    public Student toStudent(CreateStudentRequest dto, School school) {
        var student = new Student(dto.firstname().trim(), dto.lastname().trim(), dto.email().trim().toLowerCase());
        student.setSchool(school);   // may be null
        return student;
    }

    public StudentResponse toStudentResponse(Student student) {
        School school = student.getSchool();
        return new StudentResponse(
                student.getId(),
                student.getFirstname(),
                student.getLastname(),
                student.getEmail(),
                school != null ? school.getId() : null,
                school != null ? school.getName() : null
        );
    }
}
