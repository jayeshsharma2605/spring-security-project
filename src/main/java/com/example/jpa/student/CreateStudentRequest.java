package com.example.jpa.student;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request body for creating a student. schoolId is optional. */
public record CreateStudentRequest(
        @NotBlank(message = "firstname is required")
        @Size(max = 50, message = "firstname must be at most 50 characters")
        String firstname,

        @NotBlank(message = "lastname is required")
        @Size(max = 50, message = "lastname must be at most 50 characters")
        String lastname,

        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address")
        String email,

        Integer schoolId
) {
}
