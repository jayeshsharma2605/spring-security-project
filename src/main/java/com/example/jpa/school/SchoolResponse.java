package com.example.jpa.school;

/** A school as returned by the API. Use the id as "schoolId" when creating a student. */
public record SchoolResponse(
        Integer id,
        String name
) {
}
