package com.example.jpa.studentprofile;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating / updating a profile.
 * studentId is required on create only (a profile can't be moved to another student),
 * so it is checked in StudentProfileService rather than here.
 */
public record StudentProfileRequest(
        @NotBlank(message = "bio is required")
        @Size(max = 255, message = "bio must be at most 255 characters")
        String bio,

        Integer studentId
) {
}
