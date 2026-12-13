package com.smartinventory.exception;

/**
 * Thrown when reading from or writing to local CSV/backup files fails.
 */
public class StorageException extends RuntimeException {
    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }

    public StorageException(String message) {
        super(message);
    }
}
