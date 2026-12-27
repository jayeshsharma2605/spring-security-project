package com.example.jpa.studentprofile;

import com.example.jpa.common.security.CanCreateStudentProfile;
import com.example.jpa.common.security.CanDeleteStudentProfile;
import com.example.jpa.common.security.CanReadAllStudentProfiles;
import com.example.jpa.common.security.CanReadStudentProfile;
import com.example.jpa.common.security.CanReadStudentProfileOfStudent;
import com.example.jpa.common.security.CanUpdateStudentProfile;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class StudentProfileController {

    private final StudentProfileService studentProfileService;

    public StudentProfileController(StudentProfileService studentProfileService) {
        this.studentProfileService = studentProfileService;
    }

    @CanCreateStudentProfile
    @PostMapping("/student-profiles")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentProfileResponse create(@Valid @RequestBody StudentProfileRequest dto) {
        return studentProfileService.create(dto);
    }

    @CanReadAllStudentProfiles   // everyone's profiles: :read_own is not enough
    @GetMapping("/student-profiles")
    public List<StudentProfileResponse> findAll() {
        return studentProfileService.findAll();
    }

    // Any profile with :read, or your own profile with :read_own
    @CanReadStudentProfile
    @GetMapping("/student-profiles/{profile-id}")
    public StudentProfileResponse findById(@P("id") @PathVariable("profile-id") Integer id) {
        return studentProfileService.findById(id);
    }

    @CanReadStudentProfileOfStudent
    @GetMapping("/students/{student-id}/profile")
    public StudentProfileResponse findByStudentId(@P("studentId") @PathVariable("student-id") Integer studentId) {
        return studentProfileService.findByStudentId(studentId);
    }

    // Any profile with :update, or your own profile with :update_own
    @CanUpdateStudentProfile
    @PutMapping("/student-profiles/{profile-id}")
    public StudentProfileResponse update(@P("id") @PathVariable("profile-id") Integer id,
                                            @Valid @RequestBody StudentProfileRequest dto) {
        return studentProfileService.update(id, dto);
    }

    @CanDeleteStudentProfile
    @DeleteMapping("/student-profiles/{profile-id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("profile-id") Integer id) {
        studentProfileService.delete(id);
    }
}
