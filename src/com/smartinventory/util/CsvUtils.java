package com.smartinventory.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight RFC-4180 style CSV helper for single-line records.
 * Properly escapes and parses fields containing commas or double quotes.
 */
public final class CsvUtils {

    private CsvUtils() {
        // Utility class
    }

    /**
     * Escapes a single CSV field. Wraps in quotes if it contains a comma,
     * quote, or newline, and doubles any embedded double quotes.
     */
    public static String escapeField(String value) {
        if (value == null) {
            return "";
        }
        String sanitized = value.replace("\r", " ").replace("\n", " ");
        boolean needsQuotes = sanitized.contains(",") || sanitized.contains("\"");
        if (!needsQuotes) {
            return sanitized;
        }
        return "\"" + sanitized.replace("\"", "\"\"") + "\"";
    }

    /**
     * Joins multiple fields into one properly escaped CSV line.
     */
    public static String toCsvLine(String... fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeField(fields[i]));
        }
        return sb.toString();
    }

    /**
     * Parses a single CSV line into fields, respecting quoted commas and doubled quotes.
     *
     * @throws IllegalArgumentException if quotes are unclosed or malformed
     */
    public static List<String> parseLine(String line) {
        List<String> fields = new ArrayList<>();
        if (line == null) {
            return fields;
        }

        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        int i = 0;
        int length = line.length();

        while (i < length) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < length && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i += 2;
                    } else {
                        inQuotes = false;
                        i++;
                        // After closing quote, next char must be comma or end-of-line
                        if (i < length && line.charAt(i) != ',') {
                            throw new IllegalArgumentException("Unexpected character after closing quote in CSV line.");
                        }
                    }
                } else {
                    current.append(ch);
                    i++;
                }
            } else {
                if (ch == ',') {
                    fields.add(current.toString().trim());
                    current.setLength(0);
                    i++;
                } else if (ch == '"' && current.length() == 0) {
                    inQuotes = true;
                    i++;
                } else {
                    current.append(ch);
                    i++;
                }
            }
        }

        if (inQuotes) {
            throw new IllegalArgumentException("Unclosed double quote in CSV line.");
        }

        fields.add(current.toString().trim());
        return fields;
    }
}
