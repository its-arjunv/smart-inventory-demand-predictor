package com.smartinventory.ui;

import com.smartinventory.exception.DuplicateEntityException;
import com.smartinventory.exception.EntityNotFoundException;
import com.smartinventory.exception.InsufficientStockException;
import com.smartinventory.exception.StorageException;
import com.smartinventory.exception.ValidationException;
import com.smartinventory.extension.StockAlertDemo;
import com.smartinventory.migration.CsvToMySqlMigrator;
import com.smartinventory.model.CategorySummary;
import com.smartinventory.model.DemandReport;
import com.smartinventory.model.Product;
import com.smartinventory.model.Sale;
import com.smartinventory.service.DemandAnalysisService;
import com.smartinventory.service.InventoryService;
import com.smartinventory.util.ValidationUtils;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Scanner;

/**
 * 100% terminal-based console UI for Smart Inventory Demand Predictor (CA-4).
 * Uses Scanner and terminal output only; all SQL queries live inside JDBC repositories.
 */
public class ConsoleApp {

    private static final int SALES_PAGE_SIZE = 10;
    private static final Path DEFAULT_PRODUCTS_CSV = Paths.get("data", "products.csv");
    private static final Path DEFAULT_SALES_CSV = Paths.get("data", "sales.csv");
    private static final Path EXPORTS_DIR = Paths.get("exports");
    private static final Path BACKUPS_DIR = Paths.get("backups");
    private static final Path SNAPSHOTS_DIR = Paths.get("data");

    private final InventoryService inventoryService;
    private final DemandAnalysisService demandService;
    private final Scanner scanner;

    public ConsoleApp(InventoryService inventoryService, DemandAnalysisService demandService) {
        this.inventoryService = inventoryService;
        this.demandService = demandService;
        this.scanner = new Scanner(System.in);
    }

    public void run() {
        printBanner();
        verifyInitialConnection();

        boolean running = true;
        while (running) {
            printMenu();
            String choice = promptLine("Enter choice: ");
            try {
                switch (choice) {
                    case "1":
                        handleAddProduct();
                        break;
                    case "2":
                        handleViewAllProducts();
                        break;
                    case "3":
                        handleSearchProducts();
                        break;
                    case "4":
                        handleUpdateProduct();
                        break;
                    case "5":
                        handleDeleteProduct();
                        break;
                    case "6":
                        handleRecordSale();
                        break;
                    case "7":
                        handleViewSalesHistory();
                        break;
                    case "8":
                        handleCalculateDemand();
                        break;
                    case "9":
                        handleViewReorderSuggestions();
                        break;
                    case "10":
                        handleViewUrgencyRanking();
                        break;
                    case "11":
                        handleCategoryAndLowStockSummary();
                        break;
                    case "12":
                        handleExportReport();
                        break;
                    case "13":
                        handleImportProducts();
                        break;
                    case "14":
                        handleMigrateCsvToMySql();
                        break;
                    case "15":
                        handleTestDatabaseConnection();
                        break;
                    case "16":
                        handleCreateBackup();
                        break;
                    case "17":
                        handleRunAlertDemo();
                        break;
                    case "0":
                        running = false;
                        System.out.println("Exiting Smart Inventory Demand Predictor. Goodbye!");
                        break;
                    default:
                        System.out.println("Invalid option. Please choose a number from the menu.");
                }
            } catch (ValidationException | DuplicateEntityException | EntityNotFoundException
                     | InsufficientStockException | StorageException ex) {
                System.out.println("[ERROR] " + ex.getMessage());
            } catch (Exception ex) {
                System.out.println("[UNEXPECTED ERROR] " + ex.getMessage());
            }
        }
    }

    private void printBanner() {
        System.out.println("=========================================================================");
        System.out.println("       SMART INVENTORY DEMAND PREDICTOR (CA-4 Terminal + MySQL 8)        ");
        System.out.println("   Primary Storage: MySQL via JDBC  |  CSV Import, Export & Migration    ");
        System.out.println("=========================================================================");
    }

    private void verifyInitialConnection() {
        try {
            String status = inventoryService.testDatabaseConnection();
            System.out.println("[DB OK] " + status);
        } catch (StorageException ex) {
            System.out.println("[DB WARNING] " + ex.getMessage());
            System.out.println("You can fix your MySQL connection/config and test again via Option 15.");
        }
    }

    private void printMenu() {
        System.out.println("\n------------------------------ MAIN MENU --------------------------------");
        System.out.println(" 1. Add product");
        System.out.println(" 2. View all products");
        System.out.println(" 3. Search product by ID or name");
        System.out.println(" 4. Update product");
        System.out.println(" 5. Delete product");
        System.out.println(" 6. Record a sale (MySQL JDBC transaction)");
        System.out.println(" 7. View sales history");
        System.out.println(" 8. Calculate demand and estimated stock-cover days (30-day avg)");
        System.out.println(" 9. View reorder suggestions");
        System.out.println("10. View urgency ranking (with optional Top-N)");
        System.out.println("11. View category-wise summary & low-stock report (Stream API)");
        System.out.println("12. Export inventory report to CSV");
        System.out.println("13. Import products from CSV into MySQL (with validation)");
        System.out.println("14. Migrate existing CA-3 CSV data (data/*.csv) into MySQL");
        System.out.println("15. Test MySQL database connection");
        System.out.println("16. Export CSV snapshot & create binary backup (FileInput/OutputStream)");
        System.out.println("17. [Optional Extension] Run Producer-Consumer stock alert demo");
        System.out.println(" 0. Exit");
        System.out.println("-------------------------------------------------------------------------");
    }

    private void handleAddProduct() {
        System.out.println("\n--- Add New Product ---");
        String customId = promptLine("Product ID (press Enter to auto-generate, e.g., PRD-001): ");
        String name = promptLine("Product Name: ");
        String category = promptLine("Category: ");
        int currentStock = ValidationUtils.parseIntStrict(promptLine("Current Stock (>= 0): "), "Current Stock");
        int minStock = ValidationUtils.parseIntStrict(promptLine("Minimum Stock / Reorder Threshold (>= 0): "), "Minimum Stock");
        BigDecimal unitPrice = ValidationUtils.parseBigDecimalStrict(promptLine("Unit Price (>= 0, e.g., 45.50): "), "Unit Price");
        String supplier = promptLine("Supplier Name: ");

        Product created = inventoryService.addProduct(
                customId, name, category, currentStock, minStock, unitPrice, supplier);
        System.out.println("[SUCCESS] Product saved to MySQL: " + created);
    }

    private void handleViewAllProducts() {
        System.out.println("\n--- All Products (MySQL) ---");
        List<Product> products = inventoryService.getAllProducts();
        if (products.isEmpty()) {
            System.out.println("No products found in MySQL. Add one (Option 1), run sql/sample_data.sql, or migrate CSV (Option 14).");
            return;
        }
        printProductTable(products);
        List<String> categories = inventoryService.getDistinctCategories();
        System.out.println("Total products: " + products.size()
                + " | Distinct categories (" + categories.size() + "): " + String.join(", ", categories));
    }

    private void handleSearchProducts() {
        System.out.println("\n--- Search Products ---");
        String query = promptLine("Enter Product ID, Name, or Category keyword: ");
        List<Product> matches = inventoryService.searchProducts(query);
        if (matches.isEmpty()) {
            System.out.println("No products matched '" + query + "'.");
            return;
        }
        printProductTable(matches);
    }

    private void handleUpdateProduct() {
        System.out.println("\n--- Update Product ---");
        String productId = promptLine("Enter Product ID to update: ");
        Product existing = inventoryService.getProductById(productId);
        System.out.println("Current record: " + existing);
        System.out.println("(Press Enter to keep the existing value shown in brackets.)");

        String name = promptWithDefault("Product Name", existing.getName());
        String category = promptWithDefault("Category", existing.getCategory());
        int currentStock = ValidationUtils.parseIntStrict(
                promptWithDefault("Current Stock", String.valueOf(existing.getCurrentStock())), "Current Stock");
        int minStock = ValidationUtils.parseIntStrict(
                promptWithDefault("Minimum Stock", String.valueOf(existing.getMinStock())), "Minimum Stock");
        BigDecimal unitPrice = ValidationUtils.parseBigDecimalStrict(
                promptWithDefault("Unit Price", existing.getUnitPrice().toPlainString()), "Unit Price");
        String supplier = promptWithDefault("Supplier Name", existing.getSupplierName());

        Product updated = inventoryService.updateProduct(
                existing.getProductId(), name, category, currentStock, minStock, unitPrice, supplier);
        System.out.println("[SUCCESS] Updated product in MySQL: " + updated);
    }

    private void handleDeleteProduct() {
        System.out.println("\n--- Delete Product ---");
        String productId = promptLine("Enter Product ID to delete: ");
        Product existing = inventoryService.getProductById(productId);
        System.out.println("Found: " + existing);
        String confirm = promptLine("Are you sure you want to delete this product? (yes/no): ");
        if (!confirm.equalsIgnoreCase("yes") && !confirm.equalsIgnoreCase("y")) {
            System.out.println("Deletion cancelled.");
            return;
        }
        Product deleted = inventoryService.deleteProduct(existing.getProductId());
        System.out.println("[SUCCESS] Deleted product: " + deleted.getProductId() + " (" + deleted.getName() + ")");
    }

    private void handleRecordSale() {
        System.out.println("\n--- Record a Sale (Transactional) ---");
        String productId = promptLine("Enter Product ID: ");
        Product product = inventoryService.getProductById(productId);
        System.out.println("Selected: " + product.getName() + " | Available Stock: " + product.getCurrentStock());

        int quantity = ValidationUtils.parseIntStrict(promptLine("Quantity Sold (> 0): "), "Quantity Sold");
        String dateInput = promptLine("Sale Date (YYYY-MM-DD, press Enter for today " + LocalDate.now() + "): ");
        LocalDate saleDate = dateInput.isEmpty()
                ? LocalDate.now()
                : ValidationUtils.parseDateStrict(dateInput, "Sale Date");

        Sale sale = inventoryService.recordSale(product.getProductId(), quantity, saleDate);
        Product refreshed = inventoryService.getProductById(product.getProductId());
        System.out.println("[SUCCESS] Sale committed in MySQL: " + sale);
        System.out.println("Updated stock for " + refreshed.getProductId() + ": " + refreshed.getCurrentStock());
    }

    private void handleViewSalesHistory() {
        System.out.println("\n--- Sales History (Newest First) ---");
        int total = inventoryService.getTotalSalesCount();
        if (total == 0) {
            System.out.println("No sales recorded yet.");
            return;
        }
        int totalPages = (int) Math.ceil((double) total / SALES_PAGE_SIZE);
        int page = 1;
        if (totalPages > 1) {
            String input = promptLine("Enter page number (1 to " + totalPages + ", Enter for page 1): ");
            if (!input.isEmpty()) {
                page = ValidationUtils.parseIntStrict(input, "Page Number");
                if (page < 1 || page > totalPages) {
                    throw new ValidationException("Page number must be between 1 and " + totalPages + ".");
                }
            }
        }

        List<Sale> salesPage = inventoryService.getSalesPage(page, SALES_PAGE_SIZE);
        System.out.printf("%-10s %-10s %-10s %-12s%n", "Sale ID", "ProductID", "Qty Sold", "Sale Date");
        System.out.println("----------------------------------------------");
        for (Sale s : salesPage) {
            System.out.printf("%-10s %-10s %-10d %-12s%n",
                    s.getSaleId(), s.getProductId(), s.getQuantitySold(), s.getSaleDate());
        }
        System.out.println("Showing page " + page + " of " + totalPages + " (Total sales records: " + total + ")");
    }

    private void handleCalculateDemand() {
        System.out.println("\n--- Demand & Stock-Cover Analysis (Last "
                + DemandAnalysisService.DEFAULT_LOOKBACK_DAYS + " Calendar Days) ---");
        System.out.println("Method: Simple historical average = Total Sold in 30 days / 30 (includes zero-sales days).");

        List<Product> products = inventoryService.getAllProducts();
        if (products.isEmpty()) {
            System.out.println("No products available to analyze.");
            return;
        }

        List<DemandReport> reports = demandService.generateAllReports(
                products, inventoryService.getAllSales(), LocalDate.now());
        printDemandTable(reports, false);
    }

    private void handleViewReorderSuggestions() {
        System.out.println("\n--- Reorder Suggestions ---");
        List<Product> products = inventoryService.getAllProducts();
        if (products.isEmpty()) {
            System.out.println("No products available.");
            return;
        }

        List<DemandReport> suggestions = demandService.getReorderSuggestions(
                products, inventoryService.getAllSales(), LocalDate.now());
        if (suggestions.isEmpty()) {
            System.out.println("All products currently have sufficient stock above reorder thresholds.");
            return;
        }
        printDemandTable(suggestions, true);
    }

    private void handleViewUrgencyRanking() {
        System.out.println("\n--- Product Urgency Ranking (Most Urgent First) ---");
        List<Product> products = inventoryService.getAllProducts();
        if (products.isEmpty()) {
            System.out.println("No products available.");
            return;
        }

        String limitInput = promptLine("Show top N products (press Enter to show all " + products.size() + "): ");
        List<DemandReport> ranked;
        if (limitInput.isEmpty()) {
            ranked = demandService.getUrgencyRanking(products, inventoryService.getAllSales(), LocalDate.now());
        } else {
            int topN = ValidationUtils.requirePositiveInt(
                    ValidationUtils.parseIntStrict(limitInput, "Top N"), "Top N");
            ranked = demandService.getTopUrgentProducts(products, inventoryService.getAllSales(), LocalDate.now(), topN);
        }
        printDemandTable(ranked, true);
    }

    private void handleCategoryAndLowStockSummary() {
        System.out.println("\n--- Stream-Based Category Summary & Low-Stock Report ---");
        List<Product> products = inventoryService.getAllProducts();
        if (products.isEmpty()) {
            System.out.println("No products available.");
            return;
        }
        List<Sale> sales = inventoryService.getAllSales();
        List<CategorySummary> summaries = demandService.getCategorySummaries(products, sales, LocalDate.now());

        System.out.printf("%-16s %8s %10s %9s %10s %14s%n",
                "Category", "Items", "StockQty", "LowStock", "30dSold", "Stock Value");
        System.out.println("-------------------------------------------------------------------------");
        for (CategorySummary cs : summaries) {
            System.out.printf("%-16s %8d %10d %9d %10d %14s%n",
                    truncate(cs.getCategory(), 16),
                    cs.getProductCount(),
                    cs.getTotalStockUnits(),
                    cs.getLowStockProductCount(),
                    cs.getTotalSoldLast30Days(),
                    cs.getTotalInventoryValue().toPlainString());
        }

        List<Product> lowStock = demandService.getLowStockProducts(products);
        System.out.println("\nLow-Stock Products (currentStock <= minStock): " + lowStock.size());
        if (!lowStock.isEmpty()) {
            printProductTable(lowStock);
        }
    }

    private void handleExportReport() {
        System.out.println("\n--- Export Inventory Report to CSV ---");
        List<Product> products = inventoryService.getAllProducts();
        if (products.isEmpty()) {
            System.out.println("No products to export.");
            return;
        }

        List<DemandReport> ranked = demandService.getUrgencyRanking(
                products, inventoryService.getAllSales(), LocalDate.now());
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        Path defaultPath = EXPORTS_DIR.resolve("inventory_report_" + timestamp + ".csv");
        String customPath = promptLine("Output path (press Enter for " + defaultPath + "): ");
        Path targetPath = customPath.isEmpty() ? defaultPath : Paths.get(customPath);

        Path saved = demandService.exportReportToCsv(ranked, targetPath);
        System.out.println("[SUCCESS] Report exported to: " + saved.toAbsolutePath());
    }

    private void handleImportProducts() {
        System.out.println("\n--- Import Products from CSV into MySQL ---");
        System.out.println("Expected CSV header: productId,name,category,currentStock,minStock,unitPrice,supplierName");
        String pathInput = promptLine("Enter path to CSV file (e.g., sample-data/products_sample.csv): ");
        Path importPath = Paths.get(ValidationUtils.requireNonBlank(pathInput, "CSV file path"));

        InventoryService.ImportSummary summary = inventoryService.importProductsFromCsv(importPath);
        System.out.println("Import completed: " + summary.getImportedCount() + " product(s) inserted into MySQL, "
                + summary.getDuplicateSkippedCount() + " duplicate(s) skipped.");
        if (!summary.getMessages().isEmpty()) {
            System.out.println("Validation / skip details:");
            for (String msg : summary.getMessages()) {
                System.out.println("  - " + msg);
            }
        }
    }

    private void handleMigrateCsvToMySql() {
        System.out.println("\n--- Migrate Existing CA-3 CSV Data to MySQL ---");
        System.out.println("Original CSV files are read-only during migration and will NOT be deleted or overwritten.");
        String prodInput = promptLine("Products CSV path (press Enter for " + DEFAULT_PRODUCTS_CSV + "): ");
        String saleInput = promptLine("Sales CSV path (press Enter for " + DEFAULT_SALES_CSV + "): ");

        Path productsCsv = prodInput.isEmpty() ? DEFAULT_PRODUCTS_CSV : Paths.get(prodInput);
        Path salesCsv = saleInput.isEmpty() ? DEFAULT_SALES_CSV : Paths.get(saleInput);

        CsvToMySqlMigrator.MigrationSummary summary = inventoryService.migrateExistingCsvData(productsCsv, salesCsv);
        System.out.printf("Migration complete -> Products: %d inserted (%d duplicate skipped) | Sales: %d inserted (%d duplicate skipped).%n",
                summary.getProductsInserted(),
                summary.getProductsSkippedDuplicate(),
                summary.getSalesInserted(),
                summary.getSalesSkippedDuplicate());
        if (!summary.getMessages().isEmpty()) {
            System.out.println("Migration log:");
            for (String msg : summary.getMessages()) {
                System.out.println("  - " + msg);
            }
        }
    }

    private void handleTestDatabaseConnection() {
        System.out.println("\n--- Test MySQL Database Connection ---");
        System.out.println("[SUCCESS] " + inventoryService.testDatabaseConnection());
    }

    private void handleCreateBackup() {
        System.out.println("\n--- CSV Snapshot & Binary Backup ---");
        List<Path> backups = inventoryService.createCsvSnapshotAndBinaryBackup(SNAPSHOTS_DIR, BACKUPS_DIR);
        System.out.println("[SUCCESS] Exported live MySQL snapshots and backed up "
                + backups.size() + " file(s) using byte streams:");
        for (Path p : backups) {
            System.out.println("  - " + p.toAbsolutePath());
        }
    }

    private void handleRunAlertDemo() {
        List<DemandReport> suggestions = demandService.getReorderSuggestions(
                inventoryService.getAllProducts(), inventoryService.getAllSales(), LocalDate.now());
        StockAlertDemo demo = new StockAlertDemo();
        demo.runDemo(suggestions);
    }

    private void printProductTable(List<Product> products) {
        System.out.printf("%-9s %-24s %-14s %7s %7s %10s %-18s%n",
                "ID", "Name", "Category", "Stock", "MinStk", "Price", "Supplier");
        System.out.println("-----------------------------------------------------------------------------------------------");
        for (Product p : products) {
            System.out.printf("%-9s %-24s %-14s %7d %7d %10s %-18s%n",
                    p.getProductId(),
                    truncate(p.getName(), 24),
                    truncate(p.getCategory(), 14),
                    p.getCurrentStock(),
                    p.getMinStock(),
                    p.getUnitPrice().toPlainString(),
                    truncate(p.getSupplierName(), 18));
        }
    }

    private void printDemandTable(List<DemandReport> reports, boolean includeRank) {
        if (includeRank) {
            System.out.printf("%-4s %-9s %-20s %6s %6s %7s %8s %-24s %-16s %7s%n",
                    "#", "ID", "Name", "Stock", "Min", "30dSold", "Avg/Day", "Est. Cover", "Urgency", "Order?");
            System.out.println("-------------------------------------------------------------------------------------------------------------------");
        } else {
            System.out.printf("%-9s %-20s %6s %6s %7s %8s %-34s %-16s%n",
                    "ID", "Name", "Stock", "Min", "30dSold", "Avg/Day", "Est. Days Remaining", "Urgency");
            System.out.println("-----------------------------------------------------------------------------------------------------------------");
        }

        int rank = 1;
        for (DemandReport r : reports) {
            Product p = r.getProduct();
            if (includeRank) {
                String orderStr = r.isNeedsReorder() ? ("+" + r.getSuggestedReorderQuantity()) : "-";
                System.out.printf("%-4d %-9s %-20s %6d %6d %7d %8.2f %-24s %-16s %7s%n",
                        rank++,
                        p.getProductId(),
                        truncate(p.getName(), 20),
                        p.getCurrentStock(),
                        p.getMinStock(),
                        r.getTotalSoldInWindow(),
                        r.getAverageDailyDemand(),
                        truncate(r.getFormattedDaysRemaining(), 24),
                        r.getUrgencyLevel().getLabel(),
                        orderStr);
            } else {
                System.out.printf("%-9s %-20s %6d %6d %7d %8.2f %-34s %-16s%n",
                        p.getProductId(),
                        truncate(p.getName(), 20),
                        p.getCurrentStock(),
                        p.getMinStock(),
                        r.getTotalSoldInWindow(),
                        r.getAverageDailyDemand(),
                        r.getFormattedDaysRemaining(),
                        r.getUrgencyLevel().getLabel());
            }
        }
    }

    private String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen - 3) + "...";
    }

    private String promptLine(String message) {
        System.out.print(message);
        if (!scanner.hasNextLine()) {
            return "0";
        }
        return scanner.nextLine().trim();
    }

    private String promptWithDefault(String label, String currentValue) {
        String input = promptLine(label + " [" + currentValue + "]: ");
        return input.isEmpty() ? currentValue : input;
    }
}
