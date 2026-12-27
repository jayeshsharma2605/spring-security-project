package com.example.jpa.studentprofile;

import com.example.jpa.student.StudentRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ownership checks used in @PreAuthorize, e.g.
 *   @PreAuthorize("... @profileSecurity.isProfileOwner(#id, authentication)")
 * "Owner" = the student record linked (student.user_id) to the logged-in app_user.
 */
@Component("profileSecurity")
public class ProfileSecurity {

    private final StudentProfileRepository studentProfileRepository;
    private final StudentRepository studentRepository;

    public ProfileSecurity(StudentProfileRepository studentProfileRepository,
                           StudentRepository studentRepository) {
        this.studentProfileRepository = studentProfileRepository;
        this.studentRepository = studentRepository;
    }

    /** True if profile {profileId} belongs to the logged-in user. */
    @Transactional(readOnly = true)
    public boolean isProfileOwner(Integer profileId, Authentication authentication) {
        if (profileId == null || authentication == null) {
            return false;
        }
        return studentProfileRepository.findById(profileId)
                .map(profile -> profile.getStudent() != null
                        && profile.getStudent().getUser() != null
                        && profile.getStudent().getUser().getUsername().equals(authentication.getName()))
                .orElse(false);   // unknown profile: deny (403), don't reveal whether it exists
    }

    /** True if student {studentId} is the logged-in user. */
    @Transactional(readOnly = true)
    public boolean isStudentOwner(Integer studentId, Authentication authentication) {
        if (studentId == null || authentication == null) {
            return false;
        }
        return studentRepository.findById(studentId)
                .map(student -> student.getUser() != null
                        && student.getUser().getUsername().equals(authentication.getName()))
                .orElse(false);
    }
}
