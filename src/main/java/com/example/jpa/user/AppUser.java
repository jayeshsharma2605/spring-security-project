package com.example.jpa.user;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Database table for login users ("app_user").
 * Since single sign-on, people log in at auth-server; this table links a student to the auth-server
 * user with the same username (the token's "sub"). Its password and roles are from the time before SSO.
 * A user can have several roles (join table "user_role"); each role carries its permissions.
 * A user can also be granted extra permissions directly (join table "user_permission"),
 * without creating a new role. Effective permissions = permissions of all roles + direct permissions.
 */
@Entity
@Table(name = "app_user")
public class AppUser {

    /**
     * Stored in "password" since single sign-on: people sign in at auth-server, never here, so this API
     * keeps no password (hash) at all. Not a valid hash of anything, so it can never match.
     */
    public static final String NO_LOCAL_PASSWORD = "{sso}";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    // Always a BCrypt hash, never the plain password
    @Column(nullable = false)
    private String password;

    // EAGER: roles (and their permissions) are needed at login, outside any open transaction
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_role",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    // Extra permissions given to this user only (on top of what the roles give)
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_permission",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    // Account status flags used by Spring Security (all true = normal active account)
    @Column(nullable = false)
    private boolean accountNonExpired = true;

    @Column(nullable = false)
    private boolean accountNonLocked = true;

    @Column(nullable = false)
    private boolean credentialsNonExpired = true;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    // From the time this API issued its own tokens; revocation now happens at auth-server.
    @Column(name = "token_version", nullable = false)
    private int tokenVersion = 0;

    protected AppUser() {
        // required by JPA
    }

    public AppUser(String username, String password) {
        this.username = username;
        this.password = password;
    }

    public Long getId() { return id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public Set<Role> getRoles() { return roles; }
    public void setRoles(Set<Role> roles) { this.roles = roles; }
    public void addRole(Role role) { this.roles.add(role); }

    public Set<Permission> getPermissions() { return permissions; }
    public void setPermissions(Set<Permission> permissions) { this.permissions = permissions; }
    public void addPermission(Permission permission) { this.permissions.add(permission); }

    public boolean isAccountNonExpired() { return accountNonExpired; }
    public void setAccountNonExpired(boolean accountNonExpired) { this.accountNonExpired = accountNonExpired; }

    public boolean isAccountNonLocked() { return accountNonLocked; }
    public void setAccountNonLocked(boolean accountNonLocked) { this.accountNonLocked = accountNonLocked; }

    public boolean isCredentialsNonExpired() { return credentialsNonExpired; }
    public void setCredentialsNonExpired(boolean credentialsNonExpired) { this.credentialsNonExpired = credentialsNonExpired; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    public int getTokenVersion() { return tokenVersion; }
    public void incrementTokenVersion() { this.tokenVersion++; }
}
