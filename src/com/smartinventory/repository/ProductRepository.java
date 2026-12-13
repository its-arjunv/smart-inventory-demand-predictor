package com.smartinventory.repository;

import com.smartinventory.model.Product;

import java.util.List;

/**
 * Data access contract for Product persistence (implemented by JdbcProductRepository).
 */
public interface ProductRepository extends Repository<Product, String> {
    void insert(Product product);

    boolean update(Product product);

    boolean deleteById(String productId);

    List<Product> search(String keyword);

    boolean existsById(String productId);

    int findMaxNumericId(String prefix);
}
