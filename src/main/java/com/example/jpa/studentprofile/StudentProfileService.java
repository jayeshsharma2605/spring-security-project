package com.example.jpa.studentprofile;

import com.example.jpa.common.exception.BadRequestException;
import com.example.jpa.common.exception.ConflictException;
import com.example.jpa.common.exception.NotFoundException;
import com.example.jpa.student.Student;
import com.example.jpa.student.StudentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class StudentProfileService {

    private final StudentProfileRepository studentProfileRepository;
    private final StudentRepository studentRepository;
    private final StudentProfileMapper studentProfileMapper;

    public StudentProfileService(StudentProfileRepository studentProfileRepository,
                                 StudentRepository studentRepository,
                                 StudentProfileMapper studentProfileMapper) {
        this.studentProfileRepository = studentProfileRepository;
        this.studentRepository = studentRepository;
        this.studentProfileMapper = studentProfileMapper;
    }

    @Transactional
    public StudentProfileResponse create(StudentProfileRequest dto) {
        if (dto.studentId() == null) {
            throw new BadRequestException("studentId is required");
        }
        Student student = studentRepository.findById(dto.studentId())
                .orElseThrow(() -> new NotFoundException("Student " + dto.studentId() + " not found"));

        // One-to-one: a student can have only one profile
        if (studentProfileRepository.existsByStudentId(student.getId())) {
            throw new ConflictException("Student " + student.getId() + " already has a profile");
        }

        StudentProfile saved = studentProfileRepository.save(studentProfileMapper.toStudentProfile(dto, student));
        return studentProfileMapper.toStudentProfileResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<StudentProfileResponse> findAll() {
        return studentProfileRepository.findAll().stream()
                .map(studentProfileMapper::toStudentProfileResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public StudentProfileResponse findById(Integer id) {
        return studentProfileMapper.toStudentProfileResponse(getProfile(id));
    }

    @Transactional(readOnly = true)
    public StudentProfileResponse findByStudentId(Integer studentId) {
        return studentProfileRepository.findByStudentId(studentId)
                .map(studentProfileMapper::toStudentProfileResponse)
                .orElseThrow(() -> new NotFoundException("No profile for student " + studentId));
    }

    // Only the bio can change; the profile stays with its student
    @Transactional
    public StudentProfileResponse update(Integer id, StudentProfileRequest dto) {
        StudentProfile profile = getProfile(id);
        profile.setBio(dto.bio());
        return studentProfileMapper.toStudentProfileResponse(profile);   // saved on commit (dirty checking)
    }

    @Transactional
    public void delete(Integer id) {
        StudentProfile profile = getProfile(id);
        // Unlink from the student first, so the Student's cascade doesn't keep the profile alive
        if (profile.getStudent() != null) {
            profile.getStudent().setStudentProfile(null);
        }
        studentProfileRepository.delete(profile);
    }

    private StudentProfile getProfile(Integer id) {
        return studentProfileRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Student profile " + id + " not found"));
    }
}
