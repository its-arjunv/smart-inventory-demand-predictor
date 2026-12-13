package com.smartinventory.util;

import com.smartinventory.exception.ValidationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Centralized input and domain validation helpers.
 */
public final class ValidationUtils {

    private ValidationUtils() {
        // Utility class
    }

    public static String requireNonBlank(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new ValidationException(fieldName + " cannot be blank.");
        }
        return value.trim();
    }

    public static int requireNonNegativeInt(int value, String fieldName) {
        if (value < 0) {
            throw new ValidationException(fieldName + " cannot be negative (received: " + value + ").");
        }
        return value;
    }

    public static int requirePositiveInt(int value, String fieldName) {
        if (value <= 0) {
            throw new ValidationException(fieldName + " must be greater than zero (received: " + value + ").");
        }
        return value;
    }

    public static BigDecimal requireNonNegativePrice(BigDecimal price, String fieldName) {
        if (price == null) {
            throw new ValidationException(fieldName + " cannot be null.");
        }
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException(fieldName + " cannot be negative (received: " + price + ").");
        }
        return price;
    }

    public static int parseIntStrict(String raw, String fieldName) {
        String cleaned = requireNonBlank(raw, fieldName);
        try {
            return Integer.parseInt(cleaned);
        } catch (NumberFormatException e) {
            throw new ValidationException(fieldName + " must be a valid whole number (received: '" + raw + "').");
        }
    }

    public static BigDecimal parseBigDecimalStrict(String raw, String fieldName) {
        String cleaned = requireNonBlank(raw, fieldName);
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            throw new ValidationException(fieldName + " must be a valid decimal number (received: '" + raw + "').");
        }
    }

    public static LocalDate parseDateStrict(String raw, String fieldName) {
        String cleaned = requireNonBlank(raw, fieldName);
        try {
            return LocalDate.parse(cleaned);
        } catch (DateTimeParseException e) {
            throw new ValidationException(fieldName + " must follow YYYY-MM-DD format (received: '" + raw + "').");
        }
    }

    public static void requireValidIdFormat(String id, String fieldName) {
        String cleaned = requireNonBlank(id, fieldName);
        if (cleaned.contains(",") || cleaned.contains("\"")) {
            throw new ValidationException(fieldName + " cannot contain commas or quotes.");
        }
    }
}
