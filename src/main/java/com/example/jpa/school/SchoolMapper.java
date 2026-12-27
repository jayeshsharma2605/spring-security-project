package com.example.jpa.school;

import org.springframework.stereotype.Component;

/** Converts between School (JPA entity) and the DTOs used by the API. */
@Component
public class SchoolMapper {

    public School toSchool(CreateSchoolRequest dto) {
        var school = new School();
        school.setName(dto.name().trim());
        return school;
    }

    public SchoolResponse toSchoolResponse(School school) {
        return new SchoolResponse(school.getId(), school.getName());
    }
}
