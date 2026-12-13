package com.smartinventory.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Aggregated category-level inventory and 30-day sales summary generated via Stream API.
 */
public class CategorySummary {
    private final String category;
    private final int productCount;
    private final int totalStockUnits;
    private final int lowStockProductCount;
    private final int totalSoldLast30Days;
    private final BigDecimal totalInventoryValue;

    public CategorySummary(String category,
                           int productCount,
                           int totalStockUnits,
                           int lowStockProductCount,
                           int totalSoldLast30Days,
                           BigDecimal totalInventoryValue) {
        this.category = category;
        this.productCount = productCount;
        this.totalStockUnits = totalStockUnits;
        this.lowStockProductCount = lowStockProductCount;
        this.totalSoldLast30Days = totalSoldLast30Days;
        this.totalInventoryValue = totalInventoryValue.setScale(2, RoundingMode.HALF_UP);
    }

    public String getCategory() {
        return category;
    }

    public int getProductCount() {
        return productCount;
    }

    public int getTotalStockUnits() {
        return totalStockUnits;
    }

    public int getLowStockProductCount() {
        return lowStockProductCount;
    }

    public int getTotalSoldLast30Days() {
        return totalSoldLast30Days;
    }

    public BigDecimal getTotalInventoryValue() {
        return totalInventoryValue;
    }
}
