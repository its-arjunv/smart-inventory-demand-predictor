package com.smartinventory.model;

/**
 * Holds calculated demand metrics, stock-cover estimate, and reorder guidance
 * for a single product over a fixed lookback window.
 */
public class DemandReport {
    private final Product product;
    private final int lookbackDays;
    private final int totalSoldInWindow;
    private final double averageDailyDemand;
    private final Double estimatedDaysRemaining; // null when averageDailyDemand == 0
    private final UrgencyLevel urgencyLevel;
    private final boolean needsReorder;
    private final int suggestedReorderQuantity;
    private final String reason;

    public DemandReport(Product product,
                        int lookbackDays,
                        int totalSoldInWindow,
                        double averageDailyDemand,
                        Double estimatedDaysRemaining,
                        UrgencyLevel urgencyLevel,
                        boolean needsReorder,
                        int suggestedReorderQuantity,
                        String reason) {
        this.product = product;
        this.lookbackDays = lookbackDays;
        this.totalSoldInWindow = totalSoldInWindow;
        this.averageDailyDemand = averageDailyDemand;
        this.estimatedDaysRemaining = estimatedDaysRemaining;
        this.urgencyLevel = urgencyLevel;
        this.needsReorder = needsReorder;
        this.suggestedReorderQuantity = suggestedReorderQuantity;
        this.reason = reason;
    }

    public Product getProduct() {
        return product;
    }

    public int getLookbackDays() {
        return lookbackDays;
    }

    public int getTotalSoldInWindow() {
        return totalSoldInWindow;
    }

    public double getAverageDailyDemand() {
        return averageDailyDemand;
    }

    public Double getEstimatedDaysRemaining() {
        return estimatedDaysRemaining;
    }

    public String getFormattedDaysRemaining() {
        if (estimatedDaysRemaining == null) {
            return "No recent sales / cannot estimate";
        }
        return String.format("%.1f days", estimatedDaysRemaining);
    }

    public UrgencyLevel getUrgencyLevel() {
        return urgencyLevel;
    }

    public boolean isNeedsReorder() {
        return needsReorder;
    }

    public int getSuggestedReorderQuantity() {
        return suggestedReorderQuantity;
    }

    public String getReason() {
        return reason;
    }
}
