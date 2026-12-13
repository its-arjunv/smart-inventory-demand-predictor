package com.smartinventory.service;

import com.smartinventory.database.DatabaseConnection;
import com.smartinventory.exception.DuplicateEntityException;
import com.smartinventory.exception.EntityNotFoundException;
import com.smartinventory.exception.ValidationException;
import com.smartinventory.migration.CsvToMySqlMigrator;
import com.smartinventory.model.Product;
import com.smartinventory.model.Sale;
import com.smartinventory.repository.CsvLoadResult;
import com.smartinventory.repository.ProductFileRepository;
import com.smartinventory.repository.ProductRepository;
import com.smartinventory.repository.SaleFileRepository;
import com.smartinventory.repository.SaleRepository;
import com.smartinventory.util.FileBackupUtil;
import com.smartinventory.util.ValidationUtils;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Core business service managing products, transactional sales, CSV import/backup,
 * CA-3 CSV-to-MySQL migration, and Stream-based queries.
 *
 * Primary live persistence is delegated to ProductRepository and SaleRepository (MySQL via JDBC).
 */
public class InventoryService {

    private final ProductRepository productRepository;
    private final SaleRepository saleRepository;
    private final DatabaseConnection databaseConnection;

    public InventoryService(ProductRepository productRepository,
                            SaleRepository saleRepository,
                            DatabaseConnection databaseConnection) {
        this.productRepository = productRepository;
        this.saleRepository = saleRepository;
        this.databaseConnection = databaseConnection;
    }

    /**
     * Tests live connectivity to MySQL (returns info string when DatabaseConnection is configured).
     */
    public String testDatabaseConnection() {
        if (databaseConnection == null) {
            return "Running in offline / in-memory test mode (no live DatabaseConnection configured).";
        }
        return databaseConnection.testConnection();
    }

    private String generateProductId() {
        int nextSeq = productRepository.findMaxNumericId("PRD-") + 1;
        String candidate;
        do {
            candidate = String.format("PRD-%03d", nextSeq++);
        } while (productRepository.existsById(candidate));
        return candidate;
    }

    private String generateSaleId() {
        int nextSeq = saleRepository.findMaxNumericId("SAL-") + 1;
        String candidate;
        do {
            candidate = String.format("SAL-%04d", nextSeq++);
        } while (saleRepository.existsById(candidate));
        return candidate;
    }

    /**
     * Adds a new product into MySQL. Auto-generates a collision-safe ID if customProductId is blank.
     */
    public Product addProduct(String customProductId, String name, String category,
                              int currentStock, int minStock, BigDecimal unitPrice, String supplierName) {
        String cleanName = ValidationUtils.requireNonBlank(name, "Product Name");
        String cleanCategory = ValidationUtils.requireNonBlank(category, "Category");
        ValidationUtils.requireNonNegativeInt(currentStock, "Current Stock");
        ValidationUtils.requireNonNegativeInt(minStock, "Minimum Stock");
        ValidationUtils.requireNonNegativePrice(unitPrice, "Unit Price");
        String cleanSupplier = ValidationUtils.requireNonBlank(supplierName, "Supplier Name");

        String finalId;
        if (customProductId == null || customProductId.trim().isEmpty()) {
            finalId = generateProductId();
        } else {
            ValidationUtils.requireValidIdFormat(customProductId, "Product ID");
            finalId = customProductId.trim().toUpperCase();
            if (productRepository.existsById(finalId)) {
                throw new DuplicateEntityException("Product ID '" + finalId + "' already exists.");
            }
        }

        Product product = new Product(finalId, cleanName, cleanCategory,
                currentStock, minStock, unitPrice, cleanSupplier);
        productRepository.insert(product);
        return product.copy();
    }

    public List<Product> getAllProducts() {
        return productRepository.findAll().stream()
                .map(Product::copy)
                .collect(Collectors.toList());
    }

    public Product getProductById(String productId) {
        String cleanId = ValidationUtils.requireNonBlank(productId, "Product ID");
        return productRepository.findById(cleanId.toUpperCase())
                .map(Product::copy)
                .orElseThrow(() -> new EntityNotFoundException("No product found with ID: " + cleanId));
    }

    /**
     * Searches products by ID, name, or category via JDBC PreparedStatement.
     */
    public List<Product> searchProducts(String query) {
        String cleanQuery = ValidationUtils.requireNonBlank(query, "Search query");
        return productRepository.search(cleanQuery).stream()
                .sorted(Comparator.comparing(Product::getProductId))
                .map(Product::copy)
                .collect(Collectors.toList());
    }

    /**
     * Returns sorted distinct product categories using Stream API.
     */
    public List<String> getDistinctCategories() {
        return productRepository.findAll().stream()
                .map(Product::getCategory)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
    }

    public Product updateProduct(String productId, String name, String category,
                                 int currentStock, int minStock, BigDecimal unitPrice, String supplierName) {
        String cleanId = ValidationUtils.requireNonBlank(productId, "Product ID").toUpperCase();
        if (!productRepository.existsById(cleanId)) {
            throw new EntityNotFoundException("No product found with ID: " + cleanId);
        }

        String cleanName = ValidationUtils.requireNonBlank(name, "Product Name");
        String cleanCategory = ValidationUtils.requireNonBlank(category, "Category");
        ValidationUtils.requireNonNegativeInt(currentStock, "Current Stock");
        ValidationUtils.requireNonNegativeInt(minStock, "Minimum Stock");
        ValidationUtils.requireNonNegativePrice(unitPrice, "Unit Price");
        String cleanSupplier = ValidationUtils.requireNonBlank(supplierName, "Supplier Name");

        Product updated = new Product(cleanId, cleanName, cleanCategory,
                currentStock, minStock, unitPrice, cleanSupplier);
        boolean ok = productRepository.update(updated);
        if (!ok) {
            throw new EntityNotFoundException("No product found with ID: " + cleanId);
        }
        return updated.copy();
    }

    public Product deleteProduct(String productId) {
        String cleanId = ValidationUtils.requireNonBlank(productId, "Product ID").toUpperCase();
        Product existing = getProductById(cleanId);
        boolean deleted = productRepository.deleteById(cleanId);
        if (!deleted) {
            throw new EntityNotFoundException("No product found with ID: " + cleanId);
        }
        return existing;
    }

    /**
     * Records a sale and deducts stock atomically inside a MySQL JDBC transaction.
     * Validates inputs before opening the transaction.
     */
    public Sale recordSale(String productId, int quantitySold, LocalDate saleDate) {
        String cleanId = ValidationUtils.requireNonBlank(productId, "Product ID").toUpperCase();
        ValidationUtils.requirePositiveInt(quantitySold, "Quantity Sold");
        if (saleDate == null) {
            throw new ValidationException("Sale Date cannot be null.");
        }

        String saleId = generateSaleId();
        return saleRepository.recordSaleTransaction(saleId, cleanId, quantitySold, saleDate);
    }

    public List<Sale> getAllSales() {
        return saleRepository.findAll();
    }

    /**
     * Returns one page of sales history (newest first).
     */
    public List<Sale> getSalesPage(int pageNumber, int pageSize) {
        return saleRepository.findPage(pageNumber, pageSize);
    }

    public int getTotalSalesCount() {
        return saleRepository.countAll();
    }

    /**
     * Imports products from a CSV file into MySQL with strict validation and duplicate skipping.
     * Existing products in MySQL are never overwritten.
     */
    public ImportSummary importProductsFromCsv(Path importPath) {
        if (importPath == null || !Files.exists(importPath)) {
            throw new ValidationException("Import file not found: " + importPath);
        }

        ProductFileRepository csvHelper = new ProductFileRepository(importPath);
        CsvLoadResult<Product> loadResult = csvHelper.loadFromPath(importPath);
        List<String> errors = new ArrayList<>(loadResult.getErrors());
        int importedCount = 0;
        int duplicateSkipped = 0;

        for (Product candidate : loadResult.getRecords()) {
            String normalizedId = candidate.getProductId().trim().toUpperCase();
            if (productRepository.existsById(normalizedId)) {
                duplicateSkipped++;
                errors.add("Skipped duplicate product ID '" + normalizedId + "' (already exists in MySQL).");
                continue;
            }
            Product normalized = new Product(
                    normalizedId,
                    candidate.getName(),
                    candidate.getCategory(),
                    candidate.getCurrentStock(),
                    candidate.getMinStock(),
                    candidate.getUnitPrice(),
                    candidate.getSupplierName()
            );
            productRepository.insert(normalized);
            importedCount++;
        }

        return new ImportSummary(importedCount, duplicateSkipped, errors);
    }

    /**
     * Migrates existing CA-3 CSV files (data/products.csv & data/sales.csv) into MySQL
     * without overwriting or deleting the original CSV files.
     */
    public CsvToMySqlMigrator.MigrationSummary migrateExistingCsvData(Path productsCsv, Path salesCsv) {
        CsvToMySqlMigrator migrator = new CsvToMySqlMigrator(productRepository, saleRepository);
        return migrator.migrate(productsCsv, salesCsv);
    }

    /**
     * Exports a live CSV snapshot of MySQL products & sales into data/ and then
     * creates a timestamped raw byte-stream backup under backups/ using FileBackupUtil.
     */
    public List<Path> createCsvSnapshotAndBinaryBackup(Path snapshotDir, Path backupRootDir) {
        Path productsSnapshot = snapshotDir.resolve("products_snapshot.csv");
        Path salesSnapshot = snapshotDir.resolve("sales_snapshot.csv");

        new ProductFileRepository(productsSnapshot).saveAll(productRepository.findAll());
        new SaleFileRepository(salesSnapshot).saveAll(saleRepository.findAll());

        List<Path> filesToBackup = new ArrayList<>();
        filesToBackup.add(productsSnapshot);
        filesToBackup.add(salesSnapshot);

        // Also include original CA-3 CSV files if present
        Path legacyProducts = Paths.get("data", "products.csv");
        Path legacySales = Paths.get("data", "sales.csv");
        if (Files.exists(legacyProducts)) {
            filesToBackup.add(legacyProducts);
        }
        if (Files.exists(legacySales)) {
            filesToBackup.add(legacySales);
        }

        return FileBackupUtil.backupFiles(backupRootDir, filesToBackup);
    }

    /**
     * Immutable summary returned after a CSV product import operation.
     */
    public static class ImportSummary {
        private final int importedCount;
        private final int duplicateSkippedCount;
        private final List<String> messages;

        public ImportSummary(int importedCount, int duplicateSkippedCount, List<String> messages) {
            this.importedCount = importedCount;
            this.duplicateSkippedCount = duplicateSkippedCount;
            this.messages = Collections.unmodifiableList(messages);
        }

        public int getImportedCount() {
            return importedCount;
        }

        public int getDuplicateSkippedCount() {
            return duplicateSkippedCount;
        }

        public List<String> getMessages() {
            return messages;
        }
    }
}
