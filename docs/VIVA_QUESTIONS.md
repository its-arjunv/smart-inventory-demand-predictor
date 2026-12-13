# CA-4 Viva Questions & Simple Answers (JDBC, SQL, Streams & Concurrency)

Use these questions to prepare for your final CA-4 evaluation and code walkthrough.

### 1. What changed between your CA-3 version and your CA-4 version?
**Answer:** In CA-3, our primary storage was local CSV files (`data/products.csv` and `data/sales.csv`). In CA-4, we upgraded the primary live storage to **MySQL 8 using Java JDBC** (`JdbcProductRepository` and `JdbcSaleRepository`) with relational constraints and ACID transactions, while keeping the exact same terminal UI and preserving CSV for import, export, backups, and migrating CA-3 data.

### 2. Why did you keep `ProductRepository` and `SaleRepository` as interfaces?
**Answer:** Using interfaces separates our business layer (`InventoryService`) from the database implementation (`JdbcProductRepository`). That also made offline unit testing (`InventorySelfTest`) easy because we could plug in lightweight in-memory repositories without changing any business code.

### 3. Why do you use `PreparedStatement` instead of `Statement`?
**Answer:** `PreparedStatement` binds user inputs safely using `?` placeholders (`ps.setString(...)`, `ps.setInt(...)`, `ps.setBigDecimal(...)`). This prevents **SQL injection** attacks, handles special characters like quotes automatically, and lets MySQL reuse compiled query plans.

### 4. What is the difference between `executeQuery()` and `executeUpdate()`?
**Answer:** `executeQuery()` is used for `SELECT` statements and returns a `ResultSet` containing matching rows (e.g., `JdbcProductRepository.findAll()`). `executeUpdate()` is used for `INSERT`, `UPDATE`, and `DELETE` statements and returns an `int` indicating how many rows were affected.

### 5. How does `ResultSet` map database rows into Java objects?
**Answer:** In `JdbcProductRepository.mapRow(ResultSet rs)` and `JdbcSaleRepository.mapRow(ResultSet rs)`, we loop with `while (rs.next())` and call typed getters (`rs.getString("product_name")`, `rs.getInt("current_stock")`, `rs.getBigDecimal("unit_price")`, `rs.getDate("sale_date").toLocalDate()`) to construct `Product` and `Sale` objects.

### 6. Explain how JDBC transactions work when recording a sale.
**Answer:** Recording a sale does two database writes: inserting a row into `sales` and subtracting quantity from `products.current_stock`. In `JdbcSaleRepository.recordSaleTransaction()`:
1. We call `conn.setAutoCommit(false)` to start a transaction.
2. We lock and check the product row using `SELECT ... FOR UPDATE` so stock is verified accurately.
3. We run the `INSERT INTO sales` and `UPDATE products` statements.
4. If both succeed, we call `conn.commit()`.
5. If either fails (insufficient stock, duplicate ID, or SQL error), we call `conn.rollback()` in the `catch` block so neither table is left half-updated, and restore `conn.setAutoCommit(true)` in `finally`.

### 7. Why did you put `ON DELETE RESTRICT` on the foreign key in `sales`?
**Answer:** Because `sales.product_id` references `products.product_id`. `ON DELETE RESTRICT` protects historical sales integrity—you cannot accidentally delete a product that already has recorded sales. In `JdbcProductRepository.deleteById()`, we catch MySQL error code `1451` and show a clear user message instead of a raw SQL stack trace.

### 8. How do you keep MySQL passwords safe from leaking on GitHub?
**Answer:** We never hardcode passwords in Java source code. `DatabaseConfig` reads credentials from environment variables (`SMART_INVENTORY_DB_*`) or from a local `config/db.properties` file that is listed in `.gitignore`. Only `config/db.properties.example` (with placeholder values) is committed.

### 9. How does your CA-3 CSV-to-MySQL migration utility work?
**Answer:** `CsvToMySqlMigrator` reuses our existing `ProductFileRepository` and `SaleFileRepository` to parse and validate `data/products.csv` and `data/sales.csv`. It inserts products first and sales second (to satisfy the foreign key), skips duplicates so re-running is safe, reports any malformed rows, and never modifies or deletes the original CSV files.

### 10. How is the Stream API used for reporting in CA-4?
**Answer:** In `DemandAnalysisService`:
- `calculateForProduct()` uses `filter()` and `mapToInt().sum()` for 30-day sales totals.
- `getReorderSuggestions()` and `getTopUrgentProducts()` use `filter()`, `sorted()`, and `limit()`.
- `getLowStockProducts()` filters products where `currentStock <= minStock`.
- `getCategorySummaries()` uses `Collectors.groupingBy()` and `reduce()` to calculate per-category stock counts, low-stock counts, 30-day sales, and `BigDecimal` inventory value.

### 11. How does your optional Producer-Consumer demo (`StockAlertDemo`) work?
**Answer:** `AlertBuffer` is a bounded queue (capacity 2) with `synchronized` `put()` and `take()` methods. Both check their condition inside a `while` loop (guarded block), call `wait()` when full or empty, and call `notifyAll()` after updating the queue so Producer and Consumer threads coordinate safely without busy-waiting.

### 12. Why did you keep `try-with-resources` everywhere?
**Answer:** Database connections (`Connection`), `PreparedStatement`, `ResultSet`, and file streams (`FileReader`, `FileWriter`, `FileInputStream`, `FileOutputStream`) hold native OS/network resources. `try-with-resources` guarantees they close automatically even when an exception is thrown, preventing connection leaks.
