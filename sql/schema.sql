-- ============================================================================
-- Smart Inventory Demand Predictor (CA-4 JDBC + MySQL 8)
-- Safe, idempotent database schema script.
-- Running this script multiple times will NOT drop or overwrite existing data.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS smart_inventory_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE smart_inventory_db;

-- ----------------------------------------------------------------------------
-- TABLE 1: products
-- Stores the master product catalog, stock levels, reorder thresholds, and pricing.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS products (
    product_id    VARCHAR(32)    NOT NULL,
    product_name  VARCHAR(150)   NOT NULL,
    category      VARCHAR(80)    NOT NULL,
    current_stock INT            NOT NULL DEFAULT 0,
    min_stock     INT            NOT NULL DEFAULT 0,
    unit_price    DECIMAL(10, 2) NOT NULL,
    supplier_name VARCHAR(150)   NOT NULL,
    created_at    TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (product_id),
    CONSTRAINT chk_products_current_stock CHECK (current_stock >= 0),
    CONSTRAINT chk_products_min_stock     CHECK (min_stock >= 0),
    CONSTRAINT chk_products_unit_price    CHECK (unit_price >= 0.00),

    INDEX idx_products_category (category),
    INDEX idx_products_name (product_name)
) ENGINE=InnoDB;

-- ----------------------------------------------------------------------------
-- TABLE 2: sales
-- Stores individual dated sales transactions linked to products via Foreign Key.
-- Relationship: One product (1) can have many sales transactions (N).
-- ON DELETE RESTRICT prevents deleting a product that has recorded sales history.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sales (
    sale_id       VARCHAR(32) NOT NULL,
    product_id    VARCHAR(32) NOT NULL,
    quantity_sold INT         NOT NULL,
    sale_date     DATE        NOT NULL,
    recorded_at   TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (sale_id),
    CONSTRAINT chk_sales_quantity CHECK (quantity_sold > 0),
    CONSTRAINT fk_sales_product
        FOREIGN KEY (product_id) REFERENCES products (product_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,

    INDEX idx_sales_product_date (product_id, sale_date),
    INDEX idx_sales_date (sale_date)
) ENGINE=InnoDB;
