package com.smartinventory.exception;

/**
 * Thrown when a requested product or sale ID cannot be found.
 */
public class EntityNotFoundException extends RuntimeException {
    public EntityNotFoundException(String message) {
        super(message);
    }
}
