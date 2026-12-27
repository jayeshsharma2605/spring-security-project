package com.example.jpa.studentprofile;

import com.example.jpa.student.Student;
import org.springframework.stereotype.Component;

@Component
public class StudentProfileMapper {

    public StudentProfile toStudentProfile(StudentProfileRequest dto, Student student) {
        var profile = new StudentProfile(dto.bio());
        profile.setStudent(student);
        return profile;
    }

    public StudentProfileResponse toStudentProfileResponse(StudentProfile profile) {
        Student student = profile.getStudent();
        return new StudentProfileResponse(
                profile.getId(),
                profile.getBio(),
                student != null ? student.getId() : null,
                student != null ? student.getFirstname() + " " + student.getLastname() : null
        );
    }
}
