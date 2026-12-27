package com.example.jpa.user.admin;

import com.example.jpa.common.security.CanManageUsers;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Admin API for staff logins. Every endpoint needs the user:manage permission (ADMIN). */
@RestController
@CanManageUsers   // applies to all methods in this class
public class UserManagementController {

    private final UserManagementService userManagementService;

    public UserManagementController(UserManagementService userManagementService) {
        this.userManagementService = userManagementService;
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedUserResponse create(@Valid @RequestBody CreateUserRequest dto) {
        return userManagementService.create(dto);
    }

    @GetMapping("/users")
    public List<UserResponse> findAll() {
        return userManagementService.findAll();
    }

    @PostMapping("/users/{user-id}/reset-password")
    public CreatedUserResponse resetPassword(@PathVariable("user-id") Long id) {
        return userManagementService.resetPassword(id);
    }

    @PutMapping("/users/{user-id}/disable")
    public UserResponse disable(@PathVariable("user-id") Long id, Authentication authentication) {
        return userManagementService.setEnabled(id, false, authentication.getName());
    }

    @PutMapping("/users/{user-id}/enable")
    public UserResponse enable(@PathVariable("user-id") Long id, Authentication authentication) {
        return userManagementService.setEnabled(id, true, authentication.getName());
    }
}
