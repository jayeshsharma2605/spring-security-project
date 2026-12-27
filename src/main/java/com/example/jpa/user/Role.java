package com.example.jpa.user;

import jakarta.persistence.*;

import java.util.HashSet;
import java.util.Set;

/**
 * A role stored in the database ("app_role"), e.g. "ADMIN".
 * Its permissions are linked through the join table "role_permission".
 * Spring Security sees the role as "ROLE_ADMIN" (checked by hasRole("ADMIN")).
 */
@Entity
@Table(name = "app_role")
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Stored without the "ROLE_" prefix, e.g. "ADMIN"
    @Column(nullable = false, unique = true, length = 30)
    private String name;

    @Column(length = 200)
    private String description;

    // EAGER: permissions are needed at login, outside any open transaction
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "role_permission",
            joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    protected Role() {
        // required by JPA
    }

    public Role(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public Long getId() { return id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Set<Permission> getPermissions() { return permissions; }
    public void setPermissions(Set<Permission> permissions) { this.permissions = permissions; }
}
