package com.example.jpa.studentprofile;

/**
 * What the API returns for a profile: no JPA entity, so no lazy-loading or JSON loop problems.
 */
public record StudentProfileResponse(
        Integer id,
        String bio,
        Integer studentId,
        String studentName
) {
}
