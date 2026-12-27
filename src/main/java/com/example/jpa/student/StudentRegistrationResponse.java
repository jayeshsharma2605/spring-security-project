package com.example.jpa.student;

/**
 * Returned once, when a student is created: includes the login details.
 * temporaryPassword is not stored anywhere in plain text - hand it to the student,
 * who should change it with PUT /account/password.
 */
public record StudentRegistrationResponse(
        Integer id,
        String firstname,
        String lastname,
        String email,
        String username,
        String temporaryPassword
) {
}
