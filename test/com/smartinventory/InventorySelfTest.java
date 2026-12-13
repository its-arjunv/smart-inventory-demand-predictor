package com.smartinventory;

import com.smartinventory.exception.DuplicateEntityException;
import com.smartinventory.exception.EntityNotFoundException;
import com.smartinventory.exception.InsufficientStockException;
import com.smartinventory.exception.ValidationException;
import com.smartinventory.model.CategorySummary;
import com.smartinventory.model.DemandReport;
import com.smartinventory.model.Product;
import com.smartinventory.model.Sale;
import com.smartinventory.model.UrgencyLevel;
import com.smartinventory.repository.ProductFileRepository;
import com.smartinventory.repository.ProductRepository;
import com.smartinventory.repository.SaleRepository;
import com.smartinventory.service.DemandAnalysisService;
import com.smartinventory.service.InventoryService;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Pure-Java offline automated unit test suite (runs without a MySQL server)
 * verifying business rules, validation, Stream-based reporting, CSV import/export,
 * and demand calculations using lightweight in-memory repository implementations.
 *
 * For live MySQL + JDBC transaction/rollback tests, run JdbcIntegrationTest.
 */
public class InventorySelfTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        InMemoryProductRepo prodRepo = new InMemoryProductRepo();
        InMemorySaleRepo saleRepo = new InMemorySaleRepo(prodRepo);
        InventoryService inv = new InventoryService(prodRepo, saleRepo, null);
        DemandAnalysisService demand = new DemandAnalysisService();

        // 1. Add valid product & auto-ID
        Product p1 = inv.addProduct("", "Basmati Rice, 5kg", "Grains", 30, 10, new BigDecimal("540.00"), "Shree Agro");
        assertTrue("Auto-generated first product ID is PRD-001", "PRD-001".equals(p1.getProductId()));

        // 2. Reject blank product name & duplicate ID & negative stock/price
        assertThrows("Reject blank product name", ValidationException.class,
                () -> inv.addProduct("", "   ", "Grains", 10, 5, new BigDecimal("100.00"), "Supplier A"));
        assertThrows("Reject duplicate product ID", DuplicateEntityException.class,
                () -> inv.addProduct("PRD-001", "Duplicate Item", "Grains", 5, 2, new BigDecimal("50.00"), "Supplier A"));
        assertThrows("Reject negative stock", ValidationException.class,
                () -> inv.addProduct("", "Sugar", "Staples", -1, 5, new BigDecimal("45.00"), "Supplier A"));
        assertThrows("Reject negative price", ValidationException.class,
                () -> inv.addProduct("", "Sugar", "Staples", 10, 5, new BigDecimal("-5.00"), "Supplier A"));

        // 3. Record valid sale and verify stock deduction
        LocalDate refDate = LocalDate.of(2026, 12, 13);
        Sale s1 = inv.recordSale("PRD-001", 15, refDate.minusDays(5));
        assertTrue("Sale ID generated as SAL-0001", "SAL-0001".equals(s1.getSaleId()));
        assertTrue("Stock deducted from 30 to 15", inv.getProductById("PRD-001").getCurrentStock() == 15);

        // 4. Reject invalid sales
        assertThrows("Reject zero sale qty", ValidationException.class,
                () -> inv.recordSale("PRD-001", 0, refDate));
        assertThrows("Reject sale exceeding stock", InsufficientStockException.class,
                () -> inv.recordSale("PRD-001", 16, refDate));
        assertThrows("Reject unknown product sale", EntityNotFoundException.class,
                () -> inv.recordSale("PRD-999", 1, refDate));

        // 5. Demand calculation with zero-sales days included in 30-day denominator
        DemandReport r1 = demand.calculateForProduct(inv.getProductById("PRD-001"), inv.getAllSales(), refDate, 30);
        assertTrue("Avg daily demand is 0.5", Math.abs(r1.getAverageDailyDemand() - 0.5) < 0.0001);
        assertTrue("Est days remaining is 30.0", r1.getEstimatedDaysRemaining() != null
                && Math.abs(r1.getEstimatedDaysRemaining() - 30.0) < 0.0001);
        assertTrue("Urgency is LOW", r1.getUrgencyLevel() == UrgencyLevel.LOW);

        // 6. No-sales edge case
        Product p2 = inv.addProduct("", "Olive Oil", "Oils", 20, 5, new BigDecimal("799.00"), "Med Imports");
        DemandReport r2 = demand.calculateForProduct(p2, inv.getAllSales(), refDate, 30);
        assertTrue("Zero sales gives null days remaining", r2.getEstimatedDaysRemaining() == null);
        assertTrue("Zero sales urgency is NO_RECENT_SALES", r2.getUrgencyLevel() == UrgencyLevel.NO_RECENT_SALES);

        // 7. Out-of-stock ranking & Stream-based category/low-stock reports
        Product p3 = inv.addProduct("", "AA Batteries", "Electronics", 0, 10, new BigDecimal("60.00"), "PowerCell");
        List<DemandReport> ranked = demand.getUrgencyRanking(inv.getAllProducts(), inv.getAllSales(), refDate);
        assertTrue("Out-of-stock product ranked #1", ranked.get(0).getProduct().getProductId().equals(p3.getProductId()));

        List<Product> lowStock = demand.getLowStockProducts(inv.getAllProducts());
        assertTrue("Low-stock Stream filter finds PRD-003", lowStock.size() == 1 && "PRD-003".equals(lowStock.get(0).getProductId()));

        List<CategorySummary> summaries = demand.getCategorySummaries(inv.getAllProducts(), inv.getAllSales(), refDate);
        assertTrue("Category summary groups 3 distinct categories", summaries.size() == 3);

        // 8. CSV Export & Import validation
        Path tempDir = Files.createTempDirectory("smart-inventory-ca4-test-");
        Path exportFile = tempDir.resolve("report.csv");
        demand.exportReportToCsv(ranked, exportFile);
        assertTrue("Exported report CSV exists", Files.exists(exportFile));

        Path badImport = tempDir.resolve("import_test.csv");
        String csvContent = ProductFileRepository.CSV_HEADER + "\n"
                + "PRD-010,Notebook,Stationery,25,5,55.00,PaperCraft\n"
                + "PRD-011,BadRow,Stationery,-5,5,20.00,PaperCraft\n"
                + "PRD-001,DupRow,Grains,5,2,10.00,Test\n";
        Files.writeString(badImport, csvContent, StandardCharsets.UTF_8);
        InventoryService.ImportSummary summary = inv.importProductsFromCsv(badImport);
        assertTrue("Import added exactly 1 valid row", summary.getImportedCount() == 1);
        assertTrue("Import skipped 1 duplicate", summary.getDuplicateSkippedCount() == 1);

        System.out.println("\nOffline Self-Test Summary: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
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
                        + " but got " + t.getClass().getSimpleName() + ")");
            }
        }
    }

    /** Lightweight in-memory ProductRepository stub for offline unit testing. */
    static class InMemoryProductRepo implements ProductRepository {
        final Map<String, Product> store = new LinkedHashMap<>();

        @Override
        public List<Product> findAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public Optional<Product> findById(String id) {
            return Optional.ofNullable(store.get(id.toUpperCase()));
        }

        @Override
        public void saveAll(List<Product> items) {
            for (Product p : items) store.put(p.getProductId().toUpperCase(), p.copy());
        }

        @Override
        public void insert(Product product) {
            if (store.containsKey(product.getProductId().toUpperCase())) {
                throw new DuplicateEntityException("Duplicate ID: " + product.getProductId());
            }
            store.put(product.getProductId().toUpperCase(), product.copy());
        }

        @Override
        public boolean update(Product product) {
            if (!store.containsKey(product.getProductId().toUpperCase())) return false;
            store.put(product.getProductId().toUpperCase(), product.copy());
            return true;
        }

        @Override
        public boolean deleteById(String productId) {
            return store.remove(productId.toUpperCase()) != null;
        }

        @Override
        public List<Product> search(String keyword) {
            String q = keyword.toLowerCase();
            return store.values().stream()
                    .filter(p -> p.getProductId().toLowerCase().contains(q)
                            || p.getName().toLowerCase().contains(q)
                            || p.getCategory().toLowerCase().contains(q))
                    .collect(Collectors.toList());
        }

        @Override
        public boolean existsById(String productId) {
            return store.containsKey(productId.toUpperCase());
        }

        @Override
        public int findMaxNumericId(String prefix) {
            int max = 0;
            for (String id : store.keySet()) {
                if (id.startsWith(prefix.toUpperCase())) {
                    try {
                        max = Math.max(max, Integer.parseInt(id.substring(prefix.length())));
                    } catch (NumberFormatException ignored) {}
                }
            }
            return max;
        }
    }

    /** Lightweight in-memory SaleRepository stub for offline unit testing. */
    static class InMemorySaleRepo implements SaleRepository {
        private final InMemoryProductRepo prodRepo;
        private final List<Sale> sales = new ArrayList<>();

        InMemorySaleRepo(InMemoryProductRepo prodRepo) {
            this.prodRepo = prodRepo;
        }

        @Override
        public Sale recordSaleTransaction(String saleId, String productId, int quantitySold, LocalDate saleDate) {
            Product p = prodRepo.store.get(productId.toUpperCase());
            if (p == null) throw new EntityNotFoundException("Unknown product: " + productId);
            if (quantitySold > p.getCurrentStock()) throw new InsufficientStockException("Insufficient stock");
            p.setCurrentStock(p.getCurrentStock() - quantitySold);
            Sale sale = new Sale(saleId, productId.toUpperCase(), quantitySold, saleDate);
            sales.add(sale);
            return sale;
        }

        @Override
        public void insertHistoricalSale(Sale sale) {
            sales.add(sale);
        }

        @Override
        public boolean existsById(String saleId) {
            return sales.stream().anyMatch(s -> s.getSaleId().equalsIgnoreCase(saleId));
        }

        @Override
        public List<Sale> findPage(int pageNumber, int pageSize) {
            long skip = (long) (Math.max(1, pageNumber) - 1) * Math.max(1, pageSize);
            return findAll().stream().skip(skip).limit(pageSize).collect(Collectors.toList());
        }

        @Override
        public int countAll() {
            return sales.size();
        }

        @Override
        public int findMaxNumericId(String prefix) {
            int max = 0;
            for (Sale s : sales) {
                String id = s.getSaleId().toUpperCase();
                if (id.startsWith(prefix.toUpperCase())) {
                    try {
                        max = Math.max(max, Integer.parseInt(id.substring(prefix.length())));
                    } catch (NumberFormatException ignored) {}
                }
            }
            return max;
        }

        @Override
        public List<Sale> findAll() {
            return sales.stream()
                    .sorted(Comparator.comparing(Sale::getSaleDate).reversed()
                            .thenComparing(Sale::getSaleId, Comparator.reverseOrder()))
                    .collect(Collectors.toList());
        }

        @Override
        public Optional<Sale> findById(String id) {
            return sales.stream().filter(s -> s.getSaleId().equalsIgnoreCase(id)).findFirst();
        }

        @Override
        public void saveAll(List<Sale> items) {
            sales.addAll(items);
        }
    }
}
