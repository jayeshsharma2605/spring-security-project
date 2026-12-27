package com.example.jpa.student;

public record PasswordResetResponse(
        String username,
        String temporaryPassword
) {
}
