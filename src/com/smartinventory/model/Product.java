package com.smartinventory.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Represents a single inventory product tracked by the store.
 */
public class Product {
    private final String productId;
    private String name;
    private String category;
    private int currentStock;
    private int minStock;
    private BigDecimal unitPrice;
    private String supplierName;

    public Product(String productId, String name, String category,
                   int currentStock, int minStock, BigDecimal unitPrice, String supplierName) {
        this.productId = productId;
        this.name = name;
        this.category = category;
        this.currentStock = currentStock;
        this.minStock = minStock;
        this.unitPrice = unitPrice.setScale(2, RoundingMode.HALF_UP);
        this.supplierName = supplierName;
    }

    public String getProductId() {
        return productId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public int getCurrentStock() {
        return currentStock;
    }

    public void setCurrentStock(int currentStock) {
        this.currentStock = currentStock;
    }

    public int getMinStock() {
        return minStock;
    }

    public void setMinStock(int minStock) {
        this.minStock = minStock;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice.setScale(2, RoundingMode.HALF_UP);
    }

    public String getSupplierName() {
        return supplierName;
    }

    public void setSupplierName(String supplierName) {
        this.supplierName = supplierName;
    }

    /**
     * Returns a shallow copy so callers cannot accidentally mutate repository state.
     */
    public Product copy() {
        return new Product(productId, name, category, currentStock, minStock, unitPrice, supplierName);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Product)) return false;
        Product product = (Product) o;
        return Objects.equals(productId, product.productId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(productId);
    }

    @Override
    public String toString() {
        return String.format("%s | %s (%s) | Stock: %d (Min: %d) | Price: %s | Supplier: %s",
                productId, name, category, currentStock, minStock, unitPrice.toPlainString(), supplierName);
    }
}
