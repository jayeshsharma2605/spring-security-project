package com.example.jpa.user;

import jakarta.persistence.*;

/**
 * A single permission stored in the database ("app_permission"), e.g. "student:read".
 * Becomes a Spring Security authority checked by hasAuthority("student:read").
 */
@Entity
@Table(name = "app_permission")
public class Permission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    @Column(length = 200)
    private String description;

    protected Permission() {
        // required by JPA
    }

    public Permission(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public Long getId() { return id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
