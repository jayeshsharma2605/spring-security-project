package com.example.jpa.student;

import com.example.jpa.common.security.CanReadStudents;
import com.example.jpa.common.security.CanWriteStudents;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/students")
public class StudentController {

    private final StudentService studentService;

    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    // Creates the student and their login; the response shows the temporary password once
    @CanWriteStudents
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StudentRegistrationResponse create(@Valid @RequestBody CreateStudentRequest dto) {
        return studentService.create(dto);
    }

    @CanReadStudents
    @GetMapping
    public List<StudentResponse> findAll() {
        return studentService.findAll();
    }

    @CanReadStudents
    @GetMapping("/{student-id}")
    public StudentResponse findById(@PathVariable("student-id") Integer id) {
        return studentService.findById(id);
    }

    @CanReadStudents
    @GetMapping("/search/{student-name}")
    public List<StudentResponse> searchByFirstname(@PathVariable("student-name") String name) {
        return studentService.searchByFirstname(name);
    }

    @CanWriteStudents
    @DeleteMapping("/{student-id}")
    public void delete(@PathVariable("student-id") Integer id) {
        studentService.delete(id);
    }

    // Admin: give the student a new temporary password (or create their login if they have none)
    @CanWriteStudents
    @PostMapping("/{student-id}/reset-password")
    public PasswordResetResponse resetPassword(@PathVariable("student-id") Integer id) {
        return studentService.resetPassword(id);
    }
}
