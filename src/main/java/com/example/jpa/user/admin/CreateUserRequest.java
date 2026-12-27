package com.example.jpa.user.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** Request to create a staff login, e.g. { "username": "priya", "roles": ["ADMINTRAINEE"] } */
public record CreateUserRequest(
        @NotBlank(message = "username is required")
        @Size(max = 50, message = "username must be at most 50 characters")
        String username,

        @NotEmpty(message = "at least one role is required")
        Set<String> roles
) {
}
