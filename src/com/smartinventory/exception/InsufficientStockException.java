package com.smartinventory.exception;

/**
 * Thrown when a sale quantity exceeds the currently available stock for a product.
 */
public class InsufficientStockException extends RuntimeException {
    public InsufficientStockException(String message) {
        super(message);
    }
}
