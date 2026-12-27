package com.example.jpa.school;

import com.example.jpa.common.security.CanReadSchools;
import com.example.jpa.common.security.CanWriteSchools;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/schools")
public class SchoolController {

    private final SchoolService schoolService;

    public SchoolController(SchoolService schoolService) {
        this.schoolService = schoolService;
    }

    @CanWriteSchools
    @PostMapping
    public SchoolResponse create(@Valid @RequestBody CreateSchoolRequest dto) {
        return schoolService.create(dto);
    }

    @CanReadSchools
    @GetMapping
    public List<SchoolResponse> findAll() {
        return schoolService.findAll();
    }
}
