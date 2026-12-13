# System & Database Design Document (CA-4)

## 1. Layered Architecture & Data Flow

The CA-4 upgrade keeps the exact CA-3 layered architecture and swaps in MySQL JDBC repositories cleanly behind interfaces—`ConsoleApp.java` contains **zero** SQL queries:

```text
User (Terminal Input via Scanner)
        │
        ▼
[ ui.ConsoleApp ]  (Numbered menu, input parsing, formatted tables)
        │
        ▼
[ service.InventoryService ] & [ service.DemandAnalysisService ]
  (Validation, ID generation, 30-day demand math, Stream-based reporting)
        │
        ▼
[ repository.ProductRepository ] & [ repository.SaleRepository ]
  ├── Primary (Live): JdbcProductRepository & JdbcSaleRepository  ──► [ database.DatabaseConnection ] ──► MySQL 8 (smart_inventory_db)
  └── Auxiliary (CSV): ProductFileRepository & SaleFileRepository ──► CSV Import, Export, Snapshots & CA-3 Migration
```

---

## 2. Relational Database Design (`smart_inventory_db`)

### Entity-Relationship (ER) Diagram

```text
+-----------------------------------+          +-------------------------------+
|             products              |          |             sales             |
+-----------------------------------+          +-------------------------------+
| PK  product_id     VARCHAR(32)    | 1      N | PK  sale_id       VARCHAR(32) |
|     product_name   VARCHAR(150)   +----------+ FK  product_id    VARCHAR(32) |
|     category       VARCHAR(80)    |          |     quantity_sold INT         |
|     current_stock  INT (>= 0)     |          |     sale_date     DATE        |
|     min_stock      INT (>= 0)     |          |     recorded_at   TIMESTAMP   |
|     unit_price     DECIMAL(10,2)  |          +-------------------------------+
|     supplier_name  VARCHAR(150)   |
|     created_at     TIMESTAMP      |
|     updated_at     TIMESTAMP      |
+-----------------------------------+
```

### Relationship Explanation
- **One-to-Many (`1 : N`):** One product in `products` can appear in zero, one, or many rows in `sales`.
- **Foreign Key (`fk_sales_product`):** `sales.product_id` references `products.product_id` with `ON UPDATE CASCADE` and `ON DELETE RESTRICT`. This guarantees that no sale can reference a non-existent product and prevents accidentally deleting a product that already has recorded sales history.
- **Indexes:**
  - `idx_products_category` and `idx_products_name` speed up category filtering and search queries.
  - `idx_sales_product_date (product_id, sale_date)` and `idx_sales_date` speed up 30-day demand lookups and newest-first sales history pagination.

---

## 3. JDBC Architecture (`com.smartinventory.database`)

1. **`DatabaseConfig.java`**: Loads credentials safely outside source code:
   - First checks environment variables (`SMART_INVENTORY_DB_URL`, `SMART_INVENTORY_DB_USER`, `SMART_INVENTORY_DB_PASSWORD`).
   - Otherwise reads `config/db.properties` (excluded from Git via `.gitignore`).
2. **`DatabaseConnection.java`**:
   - Verifies `com.mysql.cj.jdbc.Driver` is on the classpath.
   - Opens connections via `DriverManager.getConnection(...)`.
   - Translates common MySQL error codes (`1045` bad password, `1049` missing database, `08S01` server stopped) into clear messages.
3. **PreparedStatement & Resource Management:**
   - Every SQL query uses `?` placeholders (`PreparedStatement`) to prevent SQL injection.
   - All `Connection`, `PreparedStatement`, and `ResultSet` objects are opened inside `try-with-resources` so they always close cleanly.

---

## 4. JDBC Transaction Handling (`JdbcSaleRepository.recordSaleTransaction`)

Recording a sale modifies **two tables** (`sales` and `products`). To guarantee consistency:
1. Disable auto-commit: `conn.setAutoCommit(false)`.
2. Lock and read the product row: `SELECT product_name, current_stock FROM products WHERE product_id = ? FOR UPDATE`.
3. Verify the product exists (else throw `EntityNotFoundException`) and `quantitySold <= availableStock` (else throw `InsufficientStockException`).
4. Insert into `sales` using `PreparedStatement.executeUpdate()`.
5. Deduct stock in `products` (`UPDATE products SET current_stock = current_stock - ? WHERE product_id = ? AND current_stock >= ?`).
6. If both succeed, call `conn.commit()`.
7. If **any** step fails, the `catch` block calls `conn.rollback()` so neither table is left half-updated, and `finally` restores `conn.setAutoCommit(true)`.

---

## 5. Demand Prediction & Stream-Based Reporting (`DemandAnalysisService`)

- **30-Day Moving Average:** `averageDailyDemand = totalSoldInLast30Days / 30.0` (includes zero-sales days in the denominator; not an advanced AI/statistical forecast).
- **Zero-Sales Guard:** When `averageDailyDemand == 0`, `estimatedDaysRemaining = null` and displays `"No recent sales / cannot estimate"`.
- **Urgency Ranking (`URGENCY_COMPARATOR`):** Deterministic 4-level sort (`UrgencyLevel` priority → lowest cover days → lowest stock margin → `productId`).
- **New CA-4 Stream Reports:**
  - `getLowStockProducts()`: `filter(p -> p.getCurrentStock() <= p.getMinStock())` + `sorted()`.
  - `getCategorySummaries()`: `Collectors.groupingBy()` aggregating item count, stock units, low-stock count, 30-day sales, and `BigDecimal` stock value per category.
