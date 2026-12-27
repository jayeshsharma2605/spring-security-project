package com.example.jpa.student;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StudentRepository extends JpaRepository<Student, Integer> {

    // Derived query: Spring builds it from the method name ("Firstname" = the field firstname).
    // Generates: SELECT s FROM Student s WHERE UPPER(s.firstname) LIKE UPPER(%:name%)
    List<Student> findAllByFirstnameContainingIgnoreCase(String name);

    boolean existsByEmailIgnoreCase(String email);

    // Students that don't have a login account yet (student.user_id IS NULL)
    List<Student> findAllByUserIsNull();
}
