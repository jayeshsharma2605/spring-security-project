package com.example.jpa.student;

/** A student as returned by the API. schoolId / schoolName are null when the student has no school. */
public record StudentResponse(
        Integer id,
        String firstname,
        String lastname,
        String email,
        Integer schoolId,
        String schoolName
) {
}
