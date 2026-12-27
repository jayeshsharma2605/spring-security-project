package com.example.jpa.studentprofile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, Integer> {

    // Derived queries on the nested property student.id
    // Generates: SELECT p FROM StudentProfile p WHERE p.student.id = :studentId
    Optional<StudentProfile> findByStudentId(Integer studentId);

    boolean existsByStudentId(Integer studentId);
}
