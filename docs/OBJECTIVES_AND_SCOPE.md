# Project Objectives and Scope (Updated for CA-4)

## 1. Measurable Project Objectives
1. **Relational Database Persistence (MySQL 8 + JDBC):** Store all live products and sales in `smart_inventory_db` (`products` and `sales` tables) with primary keys, foreign keys, `NOT NULL`, `CHECK` constraints, and indexes using `PreparedStatement` and `ResultSet`.
2. **Atomic Sales Transactions:** Record sales using `Connection.setAutoCommit(false)`, row locking (`SELECT ... FOR UPDATE`), `commit()`, and `rollback()` so stock deduction and sale insertion succeed or fail together and stock never becomes negative.
3. **Full Product & Sales Workflows:** Support product CRUD, case-insensitive search, dated sales recording (`LocalDate`), exact currency pricing (`BigDecimal`), and paginated sales history directly from the terminal menu.
4. **Transparent Demand & Stream-Based Reporting:** Preserve the 30-day historical moving average (`totalSoldInLast30Days / 30.0`, including zero-sales days), zero-sales guard, deterministic urgency ranking, and add Stream-based low-stock and category-wise summary reports.
5. **CSV Interoperability & CA-3 Migration:** Preserve CSV product import, CSV report export, and byte-stream backups, and provide a non-destructive `CsvToMySqlMigrator` to import existing CA-3 `data/*.csv` files into MySQL safely.
6. **Testing, Refactoring & Viva Readiness:** Provide clean layered abstractions (`ProductRepository`, `SaleRepository`), zero-duplication row mapping, offline unit tests (`InventorySelfTest`), live JDBC integration/rollback tests (`JdbcIntegrationTest`), and complete CA-4 documentation.

## 2. Scope Boundaries (What Remains Out of Scope)
- **Terminal-Only UI:** 100% console-based (`Scanner` + formatted terminal tables). No Swing, JavaFX, HTML/CSS/JS, or web frontend.
- **No Heavy Frameworks:** Pure Java 17 + JDBC (`mysql-connector-j`) only—no Spring Boot or Hibernate/JPA.
- **Simple Historical Average:** Demand estimation uses a transparent 30-day arithmetic mean, not machine learning or seasonal forecasting.
- **Single-Store Local Deployment:** Designed for one shop's local MySQL 8 instance without multi-user login/authentication.
