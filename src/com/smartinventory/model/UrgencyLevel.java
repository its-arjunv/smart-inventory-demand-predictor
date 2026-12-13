package com.smartinventory.model;

/**
 * Explainable urgency categories for inventory replenishment ranking.
 * Lower priority numbers represent higher urgency.
 */
public enum UrgencyLevel {
    OUT_OF_STOCK(1, "OUT OF STOCK"),
    CRITICAL(2, "CRITICAL"),
    HIGH(3, "HIGH"),
    MEDIUM(4, "MEDIUM"),
    LOW(5, "LOW"),
    NO_RECENT_SALES(6, "NO RECENT SALES");

    private final int priority;
    private final String label;

    UrgencyLevel(int priority, String label) {
        this.priority = priority;
        this.label = label;
    }

    public int getPriority() {
        return priority;
    }

    public String getLabel() {
        return label;
    }
}
