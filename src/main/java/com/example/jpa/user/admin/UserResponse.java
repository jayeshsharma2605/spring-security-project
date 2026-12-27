package com.example.jpa.user.admin;

import java.util.Set;

/** A login account as shown to admins: never includes the password. */
public record UserResponse(
        Long id,
        String username,
        Set<String> roles,
        boolean enabled
) {
}
