package com.smartinventory;

import com.smartinventory.database.DatabaseConfig;
import com.smartinventory.database.DatabaseConnection;
import com.smartinventory.exception.DuplicateEntityException;
import com.smartinventory.exception.InsufficientStockException;
import com.smartinventory.exception.StorageException;
import com.smartinventory.model.Product;
import com.smartinventory.model.Sale;
import com.smartinventory.repository.JdbcProductRepository;
import com.smartinventory.repository.JdbcSaleRepository;
import com.smartinventory.service.InventoryService;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;

/**
 * Live MySQL 8 JDBC Integration & Transaction Rollback Test.
 * Run on your local machine after executing sql/schema.sql and configuring config/db.properties.
 * Uses isolated test IDs (TST-901, TSAL-9001) and cleans them up after execution.
 */
public class JdbcIntegrationTest {

    private static final String TEST_PRODUCT_ID = "TST-901";
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        DatabaseConfig config = DatabaseConfig.loadDefault();
        DatabaseConnection dbConn = new DatabaseConnection(config);
        JdbcProductRepository prodRepo = new JdbcProductRepository(dbConn);
        JdbcSaleRepository saleRepo = new JdbcSaleRepository(dbConn);
        InventoryService service = new InventoryService(prodRepo, saleRepo, dbConn);

        try {
            // 1. Connection test
            String connStatus = service.testDatabaseConnection();
            assertTrue("Live MySQL connection succeeds", connStatus.contains("Connected successfully"));

            // Clean any leftover test rows from an earlier interrupted run
            cleanupTestRows(dbConn);

            // 2. Insert product
            Product inserted = service.addProduct(
                    TEST_PRODUCT_ID, "JDBC Test Pen", "Stationery", 20, 5, new BigDecimal("25.00"), "TestVendor");
            assertTrue("Product inserted into MySQL", TEST_PRODUCT_ID.equals(inserted.getProductId()));

            // 3. Reject duplicate product
            assertThrows("Duplicate product rejected by MySQL PK", DuplicateEntityException.class,
                    () -> service.addProduct(TEST_PRODUCT_ID, "Dup Pen", "Stationery", 10, 2, new BigDecimal("20.00"), "V"));

            // 4. Update product
            Product updated = service.updateProduct(
                    TEST_PRODUCT_ID, "JDBC Test Pen Pro", "Stationery", 20, 5, new BigDecimal("30.00"), "TestVendor");
            assertTrue("Product updated in MySQL", "JDBC Test Pen Pro".equals(updated.getName()));

            // 5. Record valid sale (Transaction Commit) & verify stock deduction
            Sale sale = service.recordSale(TEST_PRODUCT_ID, 8, LocalDate.now());
            int stockAfterSale = service.getProductById(TEST_PRODUCT_ID).getCurrentStock();
            assertTrue("Sale committed and stock deducted from 20 to 12", stockAfterSale == 12);

            // 6. Reject sale exceeding stock (Transaction Rollback)
            int salesCountBefore = service.getTotalSalesCount();
            assertThrows("Sale exceeding stock throws InsufficientStockException", InsufficientStockException.class,
                    () -> service.recordSale(TEST_PRODUCT_ID, 50, LocalDate.now()));
            assertTrue("Stock unchanged after insufficient-stock rollback (still 12)",
                    service.getProductById(TEST_PRODUCT_ID).getCurrentStock() == 12);
            assertTrue("No partial sale row persisted on rollback",
                    service.getTotalSalesCount() == salesCountBefore);

            // 7. Forced-failure rollback test: duplicate sale_id inside recordSaleTransaction
            assertThrows("Duplicate sale_id forces transaction rollback", DuplicateEntityException.class,
                    () -> saleRepo.recordSaleTransaction(sale.getSaleId(), TEST_PRODUCT_ID, 2, LocalDate.now()));
            assertTrue("Stock remains 12 after forced duplicate-sale rollback",
                    service.getProductById(TEST_PRODUCT_ID).getCurrentStock() == 12);

            // 8. Failed connection diagnostics test (bad password / invalid port)
            DatabaseConnection badConn = new DatabaseConnection(
                    new DatabaseConfig("jdbc:mysql://localhost:3399/smart_inventory_db", "root", "wrong", "test"));
            assertThrows("Unreachable MySQL throws clear StorageException", StorageException.class,
                    badConn::testConnection);

        } finally {
            cleanupTestRows(dbConn);
        }

        System.out.println("\nLive JDBC Integration Test Summary: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void cleanupTestRows(DatabaseConnection dbConn) {
        try (Connection conn = dbConn.getConnection()) {
            try (PreparedStatement ps1 = conn.prepareStatement("DELETE FROM sales WHERE product_id = ?")) {
                ps1.setString(1, TEST_PRODUCT_ID);
                ps1.executeUpdate();
            }
            try (PreparedStatement ps2 = conn.prepareStatement("DELETE FROM products WHERE product_id = ?")) {
                ps2.setString(1, TEST_PRODUCT_ID);
                ps2.executeUpdate();
            }
        } catch (Exception ignored) {
            // Cleanup best-effort
        }
    }

    private static void assertTrue(String label, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("[PASS] " + label);
        } else {
            failed++;
            System.out.println("[FAIL] " + label);
        }
    }

    private static void assertThrows(String label, Class<? extends Throwable> expectedType, Runnable action) {
        try {
            action.run();
            failed++;
            System.out.println("[FAIL] " + label + " (no exception thrown)");
        } catch (Throwable t) {
            if (expectedType.isInstance(t)) {
                passed++;
                System.out.println("[PASS] " + label);
            } else {
                failed++;
                System.out.println("[FAIL] " + label + " (expected " + expectedType.getSimpleName()
                        + " but got " + t.getClass().getSimpleName() + ": " + t.getMessage() + ")");
            }
        }
    }
}
