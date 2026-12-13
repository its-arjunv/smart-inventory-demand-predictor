package com.smartinventory.exception;

/**
 * Thrown when user input or imported data violates business validation rules.
 */
public class ValidationException extends RuntimeException {
    public ValidationException(String message) {
        super(message);
    }
}
