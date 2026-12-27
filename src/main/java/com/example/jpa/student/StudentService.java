package com.example.jpa.student;

import com.example.jpa.common.exception.ConflictException;
import com.example.jpa.common.exception.NotFoundException;
import com.example.jpa.school.School;
import com.example.jpa.school.SchoolRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class StudentService {

    private final StudentMapper studentMapper;
    private final StudentRepository studentRepository;
    private final SchoolRepository schoolRepository;
    private final StudentLoginService studentLoginService;

    public StudentService(StudentMapper studentMapper,
                          StudentRepository studentRepository,
                          SchoolRepository schoolRepository,
                          StudentLoginService studentLoginService) {
        this.studentMapper = studentMapper;
        this.studentRepository = studentRepository;
        this.schoolRepository = schoolRepository;
        this.studentLoginService = studentLoginService;
    }

    /**
     * Creates the student AND its login (username = email, STUDENT role) in one transaction:
     * if either fails, nothing is saved.
     */
    @Transactional
    public StudentRegistrationResponse create(CreateStudentRequest dto) {
        if (studentRepository.existsByEmailIgnoreCase(dto.email().trim())) {
            throw new ConflictException("A student with email " + dto.email() + " already exists");
        }
        School school = dto.schoolId() == null ? null : schoolRepository.findById(dto.schoolId())
                .orElseThrow(() -> new NotFoundException("School " + dto.schoolId() + " not found"));

        Student student = studentMapper.toStudent(dto, school);
        var login = studentLoginService.createLogin(student.getEmail());
        student.setUser(login.user());
        Student saved = studentRepository.save(student);

        return new StudentRegistrationResponse(
                saved.getId(),
                saved.getFirstname(),
                saved.getLastname(),
                saved.getEmail(),
                login.user().getUsername(),
                login.temporaryPassword());
    }

    @Transactional(readOnly = true)
    public List<StudentResponse> findAll() {
        return studentRepository.findAll().stream()
                .map(studentMapper::toStudentResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public StudentResponse findById(Integer id) {
        return studentMapper.toStudentResponse(getStudent(id));
    }

    @Transactional(readOnly = true)
    public List<StudentResponse> searchByFirstname(String name) {
        return studentRepository.findAllByFirstnameContainingIgnoreCase(name).stream()
                .map(studentMapper::toStudentResponse)
                .toList();
    }

    /** Admin action: new temporary password for the student's login (creates the login if missing). */
    @Transactional
    public PasswordResetResponse resetPassword(Integer id) {
        Student student = getStudent(id);
        if (student.getUser() == null) {
            var login = studentLoginService.createLogin(student.getEmail());
            student.setUser(login.user());
            return new PasswordResetResponse(login.user().getUsername(), login.temporaryPassword());
        }
        String temporaryPassword = studentLoginService.resetPassword(student.getUser());
        return new PasswordResetResponse(student.getUser().getUsername(), temporaryPassword);
    }

    /** Deletes the student and disables (not deletes) its login, so nobody can sign in as them. */
    @Transactional
    public void delete(Integer id) {
        Student student = getStudent(id);
        if (student.getUser() != null) {
            studentLoginService.disable(student.getUser());
        }
        studentRepository.delete(student);
    }

    private Student getStudent(Integer id) {
        return studentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Student " + id + " not found"));
    }
}
