package com.example.jpa.user.admin;

import java.util.Set;

/** Returned once when a login is created or reset: the temporary password is not stored in plain text. */
public record CreatedUserResponse(
        Long id,
        String username,
        Set<String> roles,
        String temporaryPassword
) {
}
