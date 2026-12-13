package com.smartinventory.migration;

import com.smartinventory.database.DatabaseConfig;
import com.smartinventory.database.DatabaseConnection;
import com.smartinventory.exception.DuplicateEntityException;
import com.smartinventory.exception.EntityNotFoundException;
import com.smartinventory.model.Product;
import com.smartinventory.model.Sale;
import com.smartinventory.repository.CsvLoadResult;
import com.smartinventory.repository.JdbcProductRepository;
import com.smartinventory.repository.JdbcSaleRepository;
import com.smartinventory.repository.ProductFileRepository;
import com.smartinventory.repository.ProductRepository;
import com.smartinventory.repository.SaleFileRepository;
import com.smartinventory.repository.SaleRepository;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Migrates existing CA-3 CSV data (data/products.csv and data/sales.csv) into MySQL 8.
 *
 * Guarantees:
 * - Validates every CSV row using the existing CA-3 file repositories.
 * - Inserts products first, then sales with valid foreign-key product references.
 * - Skips duplicates safely so re-running migration will not create errors or duplicates.
 * - Never modifies, overwrites, or deletes the original CSV files.
 */
public class CsvToMySqlMigrator {

    private final ProductRepository productRepository;
    private final SaleRepository saleRepository;

    public CsvToMySqlMigrator(ProductRepository productRepository, SaleRepository saleRepository) {
        this.productRepository = productRepository;
        this.saleRepository = saleRepository;
    }

    public MigrationSummary migrate(Path productsCsvPath, Path salesCsvPath) {
        int productsInserted = 0;
        int productsSkippedDuplicate = 0;
        int salesInserted = 0;
        int salesSkippedDuplicate = 0;
        List<String> messages = new ArrayList<>();

        // 1. Migrate Products
        if (productsCsvPath == null || !Files.exists(productsCsvPath)) {
            messages.add("Products CSV not found at " + productsCsvPath + " (skipped).");
        } else {
            ProductFileRepository csvProducts = new ProductFileRepository(productsCsvPath);
            CsvLoadResult<Product> loadResult = csvProducts.loadFromPath(productsCsvPath);
            for (String err : loadResult.getErrors()) {
                messages.add("[products.csv] " + err);
            }

            for (Product p : loadResult.getRecords()) {
                String normalizedId = p.getProductId().trim().toUpperCase();
                if (productRepository.existsById(normalizedId)) {
                    productsSkippedDuplicate++;
                    messages.add("Skipped duplicate product ID '" + normalizedId + "' (already in MySQL).");
                    continue;
                }
                try {
                    Product normalized = new Product(
                            normalizedId,
                            p.getName(),
                            p.getCategory(),
                            p.getCurrentStock(),
                            p.getMinStock(),
                            p.getUnitPrice(),
                            p.getSupplierName()
                    );
                    productRepository.insert(normalized);
                    productsInserted++;
                } catch (DuplicateEntityException ex) {
                    productsSkippedDuplicate++;
                    messages.add("Skipped duplicate product ID '" + normalizedId + "'.");
                }
            }
        }

        // 2. Migrate Historical Sales (preserving existing stock counts)
        if (salesCsvPath == null || !Files.exists(salesCsvPath)) {
            messages.add("Sales CSV not found at " + salesCsvPath + " (skipped).");
        } else {
            SaleFileRepository csvSales = new SaleFileRepository(salesCsvPath);
            CsvLoadResult<Sale> loadResult = csvSales.loadFromPath(salesCsvPath);
            for (String err : loadResult.getErrors()) {
                messages.add("[sales.csv] " + err);
            }

            for (Sale s : loadResult.getRecords()) {
                String normalizedSaleId = s.getSaleId().trim().toUpperCase();
                String normalizedProductId = s.getProductId().trim().toUpperCase();

                if (saleRepository.existsById(normalizedSaleId)) {
                    salesSkippedDuplicate++;
                    messages.add("Skipped duplicate sale ID '" + normalizedSaleId + "' (already in MySQL).");
                    continue;
                }
                if (!productRepository.existsById(normalizedProductId)) {
                    messages.add("[sales.csv] Skipped sale '" + normalizedSaleId
                            + "': referenced product ID '" + normalizedProductId + "' does not exist in MySQL.");
                    continue;
                }

                try {
                    saleRepository.insertHistoricalSale(
                            new Sale(normalizedSaleId, normalizedProductId, s.getQuantitySold(), s.getSaleDate()));
                    salesInserted++;
                } catch (DuplicateEntityException ex) {
                    salesSkippedDuplicate++;
                    messages.add("Skipped duplicate sale ID '" + normalizedSaleId + "'.");
                } catch (EntityNotFoundException ex) {
                    messages.add("[sales.csv] " + ex.getMessage());
                }
            }
        }

        return new MigrationSummary(
                productsInserted,
                productsSkippedDuplicate,
                salesInserted,
                salesSkippedDuplicate,
                messages
        );
    }

    /**
     * Allows running migration directly from the terminal without opening the menu.
     */
    public static void main(String[] args) {
        Path productsCsv = args.length > 0 ? Paths.get(args[0]) : Paths.get("data", "products.csv");
        Path salesCsv = args.length > 1 ? Paths.get(args[1]) : Paths.get("data", "sales.csv");

        DatabaseConfig config = DatabaseConfig.loadDefault();
        DatabaseConnection dbConn = new DatabaseConnection(config);
        System.out.println("Connecting to MySQL...");
        System.out.println(dbConn.testConnection());

        CsvToMySqlMigrator migrator = new CsvToMySqlMigrator(
                new JdbcProductRepository(dbConn),
                new JdbcSaleRepository(dbConn)
        );

        System.out.println("Starting non-destructive migration from " + productsCsv + " and " + salesCsv + "...");
        MigrationSummary summary = migrator.migrate(productsCsv, salesCsv);
        System.out.printf("Products: %d inserted, %d duplicate(s) skipped.%n",
                summary.getProductsInserted(), summary.getProductsSkippedDuplicate());
        System.out.printf("Sales:    %d inserted, %d duplicate(s) skipped.%n",
                summary.getSalesInserted(), summary.getSalesSkippedDuplicate());
        if (!summary.getMessages().isEmpty()) {
            System.out.println("Details:");
            for (String msg : summary.getMessages()) {
                System.out.println("  - " + msg);
            }
        }
        System.out.println("Original CSV files were left untouched.");
    }

    public static class MigrationSummary {
        private final int productsInserted;
        private final int productsSkippedDuplicate;
        private final int salesInserted;
        private final int salesSkippedDuplicate;
        private final List<String> messages;

        public MigrationSummary(int productsInserted,
                                int productsSkippedDuplicate,
                                int salesInserted,
                                int salesSkippedDuplicate,
                                List<String> messages) {
            this.productsInserted = productsInserted;
            this.productsSkippedDuplicate = productsSkippedDuplicate;
            this.salesInserted = salesInserted;
            this.salesSkippedDuplicate = salesSkippedDuplicate;
            this.messages = Collections.unmodifiableList(messages);
        }

        public int getProductsInserted() {
            return productsInserted;
        }

        public int getProductsSkippedDuplicate() {
            return productsSkippedDuplicate;
        }

        public int getSalesInserted() {
            return salesInserted;
        }

        public int getSalesSkippedDuplicate() {
            return salesSkippedDuplicate;
        }

        public List<String> getMessages() {
            return messages;
        }
    }
}
