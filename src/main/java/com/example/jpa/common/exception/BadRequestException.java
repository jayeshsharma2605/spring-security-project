package com.example.jpa.common.exception;

/** The request is invalid for a business reason (wrong current password, unknown role, ...) → 400. */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
