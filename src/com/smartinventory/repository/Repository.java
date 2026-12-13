package com.smartinventory.repository;

import java.util.List;
import java.util.Optional;

/**
 * Generic repository contract shared by both JDBC (MySQL) and CSV file repositories.
 *
 * @param <T>  entity type (e.g., Product, Sale)
 * @param <ID> identifier type (e.g., String)
 */
public interface Repository<T, ID> {
    List<T> findAll();

    Optional<T> findById(ID id);

    void saveAll(List<T> items);
}
