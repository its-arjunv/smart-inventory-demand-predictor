package com.smartinventory.service;

import com.smartinventory.exception.StorageException;
import com.smartinventory.model.CategorySummary;
import com.smartinventory.model.DemandReport;
import com.smartinventory.model.Product;
import com.smartinventory.model.Sale;
import com.smartinventory.model.UrgencyLevel;
import com.smartinventory.util.CsvUtils;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Calculates simple historical average daily demand, estimated stock-cover days,
 * reorder suggestions, deterministic urgency rankings, and Stream-based category/low-stock reports.
 *
 * NOTE: Uses a straightforward 30-day historical moving average
 * (including zero-sales days in the denominator), not an advanced statistical/AI forecast.
 */
public class DemandAnalysisService {

    public static final int DEFAULT_LOOKBACK_DAYS = 30;
    public static final double CRITICAL_COVER_DAYS = 3.0;
    public static final double HIGH_COVER_DAYS = 7.0;
    public static final double MEDIUM_COVER_DAYS = 14.0;
    public static final int TARGET_COVER_DAYS = 14;

    /**
     * Deterministic ranking comparator with explicit tie-breaking:
     * 1. UrgencyLevel priority (OUT_OF_STOCK -> CRITICAL -> HIGH -> MEDIUM -> LOW -> NO_RECENT_SALES)
     * 2. Estimated days remaining ascending (null / cannot estimate placed last)
     * 3. Stock margin (currentStock - minStock) ascending (lowest margin first)
     * 4. Product ID lexicographically ascending (guaranteed unique tie-breaker)
     */
    public static final Comparator<DemandReport> URGENCY_COMPARATOR =
            Comparator.comparingInt((DemandReport r) -> r.getUrgencyLevel().getPriority())
                    .thenComparingDouble(r -> r.getEstimatedDaysRemaining() == null
                            ? Double.POSITIVE_INFINITY
                            : r.getEstimatedDaysRemaining())
                    .thenComparingInt(r -> r.getProduct().getCurrentStock() - r.getProduct().getMinStock())
                    .thenComparing(r -> r.getProduct().getProductId());

    public DemandReport calculateForProduct(Product product, List<Sale> allSales,
                                            LocalDate referenceDate, int lookbackDays) {
        int windowDays = Math.max(1, lookbackDays);
        LocalDate windowStart = referenceDate.minusDays(windowDays - 1L);

        int totalSoldInWindow = allSales.stream()
                .filter(s -> s.getProductId().equalsIgnoreCase(product.getProductId()))
                .filter(s -> !s.getSaleDate().isBefore(windowStart) && !s.getSaleDate().isAfter(referenceDate))
                .mapToInt(Sale::getQuantitySold)
                .sum();

        // Zero-sales days are intentionally included in the denominator.
        double averageDailyDemand = (double) totalSoldInWindow / windowDays;

        // Avoid division by zero when there are no recent sales.
        Double estimatedDaysRemaining = (averageDailyDemand > 0.0)
                ? (product.getCurrentStock() / averageDailyDemand)
                : null;

        UrgencyLevel urgency = classifyUrgency(product, estimatedDaysRemaining);
        boolean needsReorder = shouldReorder(product, estimatedDaysRemaining);
        int suggestedQty = calculateSuggestedReorderQuantity(product, averageDailyDemand, needsReorder);
        String reason = buildReason(product, estimatedDaysRemaining, urgency);

        return new DemandReport(
                product,
                windowDays,
                totalSoldInWindow,
                averageDailyDemand,
                estimatedDaysRemaining,
                urgency,
                needsReorder,
                suggestedQty,
                reason
        );
    }

    public List<DemandReport> generateAllReports(List<Product> products, List<Sale> allSales,
                                                 LocalDate referenceDate) {
        return products.stream()
                .map(product -> calculateForProduct(product, allSales, referenceDate, DEFAULT_LOOKBACK_DAYS))
                .collect(Collectors.toList());
    }

    public List<DemandReport> getUrgencyRanking(List<Product> products, List<Sale> allSales,
                                                LocalDate referenceDate) {
        return generateAllReports(products, allSales, referenceDate).stream()
                .sorted(URGENCY_COMPARATOR)
                .collect(Collectors.toList());
    }

    public List<DemandReport> getReorderSuggestions(List<Product> products, List<Sale> allSales,
                                                    LocalDate referenceDate) {
        return generateAllReports(products, allSales, referenceDate).stream()
                .filter(DemandReport::isNeedsReorder)
                .sorted(URGENCY_COMPARATOR)
                .collect(Collectors.toList());
    }

    public List<DemandReport> getTopUrgentProducts(List<Product> products, List<Sale> allSales,
                                                   LocalDate referenceDate, int limitCount) {
        int safeLimit = Math.max(1, limitCount);
        return getUrgencyRanking(products, allSales, referenceDate).stream()
                .limit(safeLimit)
                .collect(Collectors.toList());
    }

    /**
     * Stream-based report: finds all products currently at or below their minimum stock threshold,
     * sorted by lowest stock margin first.
     */
    public List<Product> getLowStockProducts(List<Product> products) {
        return products.stream()
                .filter(p -> p.getCurrentStock() <= p.getMinStock())
                .sorted(Comparator.comparingInt((Product p) -> p.getCurrentStock() - p.getMinStock())
                        .thenComparing(Product::getProductId))
                .collect(Collectors.toList());
    }

    /**
     * Stream-based report: aggregates inventory counts, low-stock counts, 30-day sales,
     * and inventory value grouped by product category.
     */
    public List<CategorySummary> getCategorySummaries(List<Product> products, List<Sale> allSales,
                                                      LocalDate referenceDate) {
        List<DemandReport> reports = generateAllReports(products, allSales, referenceDate);

        Map<String, List<DemandReport>> byCategory = reports.stream()
                .collect(Collectors.groupingBy(r -> r.getProduct().getCategory()));

        return byCategory.entrySet().stream()
                .map(entry -> {
                    String category = entry.getKey();
                    List<DemandReport> group = entry.getValue();

                    int productCount = group.size();
                    int totalStock = group.stream()
                            .mapToInt(r -> r.getProduct().getCurrentStock())
                            .sum();
                    int lowStockCount = (int) group.stream()
                            .filter(r -> r.getProduct().getCurrentStock() <= r.getProduct().getMinStock())
                            .count();
                    int totalSold30d = group.stream()
                            .mapToInt(DemandReport::getTotalSoldInWindow)
                            .sum();
                    BigDecimal totalValue = group.stream()
                            .map(r -> r.getProduct().getUnitPrice()
                                    .multiply(BigDecimal.valueOf(r.getProduct().getCurrentStock())))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    return new CategorySummary(
                            category, productCount, totalStock, lowStockCount, totalSold30d, totalValue);
                })
                .sorted(Comparator.comparing(CategorySummary::getCategory, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
    }

    private UrgencyLevel classifyUrgency(Product product, Double estimatedDaysRemaining) {
        int stock = product.getCurrentStock();
        int minStock = product.getMinStock();

        if (stock == 0) {
            return UrgencyLevel.OUT_OF_STOCK;
        }
        if (stock <= minStock || (estimatedDaysRemaining != null && estimatedDaysRemaining <= CRITICAL_COVER_DAYS)) {
            return UrgencyLevel.CRITICAL;
        }
        if (estimatedDaysRemaining == null) {
            return UrgencyLevel.NO_RECENT_SALES;
        }
        if (estimatedDaysRemaining <= HIGH_COVER_DAYS) {
            return UrgencyLevel.HIGH;
        }
        if (estimatedDaysRemaining <= MEDIUM_COVER_DAYS) {
            return UrgencyLevel.MEDIUM;
        }
        return UrgencyLevel.LOW;
    }

    private boolean shouldReorder(Product product, Double estimatedDaysRemaining) {
        if (product.getCurrentStock() == 0) {
            return true;
        }
        if (product.getCurrentStock() <= product.getMinStock()) {
            return true;
        }
        return estimatedDaysRemaining != null && estimatedDaysRemaining <= HIGH_COVER_DAYS;
    }

    private int calculateSuggestedReorderQuantity(Product product, double avgDailyDemand, boolean needsReorder) {
        if (!needsReorder) {
            return 0;
        }
        int demandTarget = (int) Math.ceil(avgDailyDemand * TARGET_COVER_DAYS);
        int thresholdTarget = Math.max(product.getMinStock() * 2, product.getMinStock() + 5);
        int targetStock = Math.max(demandTarget, thresholdTarget);
        return Math.max(1, targetStock - product.getCurrentStock());
    }

    private String buildReason(Product product, Double estimatedDaysRemaining, UrgencyLevel urgency) {
        switch (urgency) {
            case OUT_OF_STOCK:
                return "Stock is 0; immediate restock needed";
            case CRITICAL:
                if (product.getCurrentStock() <= product.getMinStock()
                        && estimatedDaysRemaining != null
                        && estimatedDaysRemaining <= CRITICAL_COVER_DAYS) {
                    return "At/below min stock and <= 3 days cover";
                }
                if (product.getCurrentStock() <= product.getMinStock()) {
                    return "Stock at or below min threshold (" + product.getMinStock() + ")";
                }
                return "Estimated cover <= 3.0 days";
            case HIGH:
                return "Estimated cover <= 7.0 days";
            case MEDIUM:
                return "Estimated cover <= 14.0 days";
            case LOW:
                return "Healthy cover (> 14.0 days)";
            case NO_RECENT_SALES:
            default:
                return "No sales in last " + DEFAULT_LOOKBACK_DAYS + " days";
        }
    }

    /**
     * Exports demand and urgency analysis to a UTF-8 CSV report file.
     */
    public Path exportReportToCsv(List<DemandReport> reports, Path exportPath) {
        try {
            if (exportPath.getParent() != null) {
                Files.createDirectories(exportPath.getParent());
            }
            try (BufferedWriter writer = new BufferedWriter(
                    new FileWriter(exportPath.toFile(), StandardCharsets.UTF_8))) {
                writer.write("rank,productId,name,category,currentStock,minStock,unitPrice,supplierName,"
                        + "soldLast30Days,avgDailyDemand,estDaysRemaining,urgencyLevel,needsReorder,suggestedOrderQty,reason");
                writer.newLine();

                int rank = 1;
                for (DemandReport r : reports) {
                    Product p = r.getProduct();
                    String daysText = r.getEstimatedDaysRemaining() == null
                            ? "No recent sales / cannot estimate"
                            : String.format("%.2f", r.getEstimatedDaysRemaining());
                    String row = CsvUtils.toCsvLine(
                            String.valueOf(rank++),
                            p.getProductId(),
                            p.getName(),
                            p.getCategory(),
                            String.valueOf(p.getCurrentStock()),
                            String.valueOf(p.getMinStock()),
                            p.getUnitPrice().toPlainString(),
                            p.getSupplierName(),
                            String.valueOf(r.getTotalSoldInWindow()),
                            String.format("%.2f", r.getAverageDailyDemand()),
                            daysText,
                            r.getUrgencyLevel().getLabel(),
                            r.isNeedsReorder() ? "YES" : "NO",
                            String.valueOf(r.getSuggestedReorderQuantity()),
                            r.getReason()
                    );
                    writer.write(row);
                    writer.newLine();
                }
                writer.flush();
            }
            return exportPath;
        } catch (IOException e) {
            throw new StorageException("Failed to export inventory report to " + exportPath, e);
        }
    }
}
