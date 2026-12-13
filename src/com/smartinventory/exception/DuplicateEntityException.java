package com.smartinventory.exception;

/**
 * Thrown when attempting to create an entity with an ID that already exists.
 */
public class DuplicateEntityException extends RuntimeException {
    public DuplicateEntityException(String message) {
        super(message);
    }
}
