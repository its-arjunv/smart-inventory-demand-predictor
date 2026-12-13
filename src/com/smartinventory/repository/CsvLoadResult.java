package com.smartinventory.repository;

import java.util.Collections;
import java.util.List;

/**
 * Generic container holding successfully parsed records alongside any row-level parse errors.
 *
 * @param <T> the domain entity type loaded from CSV
 */
public class CsvLoadResult<T> {
    private final List<T> records;
    private final List<String> errors;

    public CsvLoadResult(List<T> records, List<String> errors) {
        this.records = Collections.unmodifiableList(records);
        this.errors = Collections.unmodifiableList(errors);
    }

    public List<T> getRecords() {
        return records;
    }

    public List<String> getErrors() {
        return errors;
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }
}
