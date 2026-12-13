package com.smartinventory.model;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Represents a single product sale transaction on a specific calendar date.
 */
public class Sale {
    private final String saleId;
    private final String productId;
    private final int quantitySold;
    private final LocalDate saleDate;

    public Sale(String saleId, String productId, int quantitySold, LocalDate saleDate) {
        this.saleId = saleId;
        this.productId = productId;
        this.quantitySold = quantitySold;
        this.saleDate = saleDate;
    }

    public String getSaleId() {
        return saleId;
    }

    public String getProductId() {
        return productId;
    }

    public int getQuantitySold() {
        return quantitySold;
    }

    public LocalDate getSaleDate() {
        return saleDate;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Sale)) return false;
        Sale sale = (Sale) o;
        return Objects.equals(saleId, sale.saleId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(saleId);
    }

    @Override
    public String toString() {
        return String.format("%s | Product: %s | Qty: %d | Date: %s",
                saleId, productId, quantitySold, saleDate);
    }
}
