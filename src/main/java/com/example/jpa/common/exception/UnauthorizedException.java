package com.example.jpa.common.exception;

/** The caller must log in (again): invalid, expired or reused refresh token, disabled account ... → 401. */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
