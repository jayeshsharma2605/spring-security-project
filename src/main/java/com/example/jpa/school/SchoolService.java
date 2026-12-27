package com.example.jpa.school;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Business logic for schools. The controller only handles HTTP; the work happens here. */
@Service
public class SchoolService {

    private final SchoolRepository schoolRepository;
    private final SchoolMapper schoolMapper;

    public SchoolService(SchoolRepository schoolRepository, SchoolMapper schoolMapper) {
        this.schoolRepository = schoolRepository;
        this.schoolMapper = schoolMapper;
    }

    @Transactional
    public SchoolResponse create(CreateSchoolRequest dto) {
        School saved = schoolRepository.save(schoolMapper.toSchool(dto));
        return schoolMapper.toSchoolResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SchoolResponse> findAll() {
        return schoolRepository.findAll().stream()
                .map(schoolMapper::toSchoolResponse)
                .toList();
    }
}
