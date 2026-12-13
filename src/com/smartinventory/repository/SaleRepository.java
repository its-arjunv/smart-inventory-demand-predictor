package com.smartinventory.repository;

import com.smartinventory.model.Sale;

import java.time.LocalDate;
import java.util.List;

/**
 * Data access contract for Sale persistence and transactional stock deduction.
 */
public interface SaleRepository extends Repository<Sale, String> {
    /**
     * Atomically verifies stock, inserts the sale, and deducts product stock inside one transaction.
     */
    Sale recordSaleTransaction(String saleId, String productId, int quantitySold, LocalDate saleDate);

    /**
     * Inserts a historical sale without modifying current stock (used during CA-3 CSV migration).
     */
    void insertHistoricalSale(Sale sale);

    boolean existsById(String saleId);

    List<Sale> findPage(int pageNumber, int pageSize);

    int countAll();

    int findMaxNumericId(String prefix);
}
