package com.example.jpa.common.exception;

/** The request clashes with existing data (duplicate email, second profile, ...) → 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
