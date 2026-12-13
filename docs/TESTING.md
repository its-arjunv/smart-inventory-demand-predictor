# Testing Plan & Test Evidence Template (CA-4)

> **Honest Verification Notice:** This project upgrade was generated in a sandbox without `javac`, `mvn`, or a live MySQL server. Execute both automated test suites and the manual test cases below on your local JDK 17 + MySQL 8 setup, then fill in the **Actual Result** and **Status** columns truthfully before your CA-4 evaluation.

---

## 1. Automated Test Suites

### A. Offline Unit Self-Test (No MySQL Required)
```bash
mvn test-compile
java -cp "target/classes;target/test-classes" com.smartinventory.InventorySelfTest
```
- **Run Date:** _______________  |  **Passed / Failed:** _______________

### B. Live MySQL JDBC & Transaction Rollback Test
*(Run after executing `sql/schema.sql` and configuring `config/db.properties`.)*
```bash
mvn test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass="com.smartinventory.JdbcIntegrationTest"
```
- **Run Date:** _______________  |  **MySQL Version:** _______________  |  **Passed / Failed:** _______________

---

## 2. Manual Test Cases (CA-4 Complete Checklist)

| TC ID | Test Scenario | Steps & Input | Expected Outcome | Actual Result (Fill After Testing) | Status |
| :---: | :--- | :--- | :--- | :--- | :---: |
| TC-01 | Successful DB connection | Configure valid `config/db.properties`, start `Main`, choose Option 15 | `[SUCCESS] Connected successfully to MySQL 8.x...` | | |
| TC-02 | Failed DB connection | Temporarily set wrong password in `config/db.properties` and run Option 15 | Clear friendly `[ERROR] MySQL authentication failed...` (no crash) | | |
| TC-03 | Add valid product | Option 1; leave ID blank; Name: `Basmati Rice, 5kg`; Category: `Grains`; Stock `30`; Min `10`; Price `540.00`; Supplier `Shree Agro` | Saved to MySQL `products` table with `PRD-001`; visible in Option 2 and MySQL Workbench | | |
| TC-04 | Reject duplicate product | Option 1; enter existing ID `PRD-001` | `[ERROR] Product ID 'PRD-001' already exists.` | | |
| TC-05 | Reject invalid input | Option 1 with blank name, negative stock `-5`, or negative price `-10` | Clear `[ERROR]` validation message; nothing inserted | | |
| TC-06 | Search product | Option 3; search `Rice`, then search `UnknownXYZ` | Shows matching row(s) via `PreparedStatement LIKE`; prints no-match message for unknown | | |
| TC-07 | Update product | Option 4; ID `PRD-001`; change price to `555.00` | Updated in MySQL `products` table; persists after app restart | | |
| TC-08 | Delete product (with & without sales) | Delete a product with no sales (succeeds); try deleting a product that has sales | Product without sales deleted; product with sales blocked cleanly by FK constraint message | | |
| TC-09 | Record valid sale & verify stock deduction | Option 6; `PRD-001`, Qty `15`, Date today | Transaction commits: sale inserted in `sales` and `PRD-001` stock drops from `30` to `15` | | |
| TC-10 | Reject sale exceeding stock | Option 6; `PRD-001`, Qty `50` (available `15`) | `[ERROR] Insufficient stock...`; transaction rolled back; stock stays `15`, no sale added | | |
| TC-11 | Reject invalid product ID on sale | Option 6; `PRD-999` | `[ERROR] No product found with ID: PRD-999` | | |
| TC-12 | Verify rollback on forced SQL failure | Run `JdbcIntegrationTest` (tests duplicate `sale_id` inside `recordSaleTransaction`) | `[PASS] Stock remains 12 after forced duplicate-sale rollback` | | |
| TC-13 | View sales history (paginated) | Option 7 after recording multiple sales | Displays newest-first paginated table using SQL `LIMIT`/`OFFSET` | | |
| TC-14 | Demand calculation (30-day avg) | Option 8 for `PRD-001` (15 sold in 30 days, stock 15) | `Avg/Day = 0.50`, `Est. Days Remaining = 30.0 days`, Urgency `LOW` | | |
| TC-15 | Zero-sales edge case | Add product with 0 recent sales; run Option 8 | Shows `0.00` avg/day, `No recent sales / cannot estimate`, `NO RECENT SALES` (no divide-by-zero) | | |
| TC-16 | Reorder suggestions & urgency ranking | Run Options 9 and 10 (including Top-N filter) | Sorted deterministically (`OUT OF STOCK` first); Top-N limits rows accurately | | |
| TC-17 | Category summary & low-stock report | Run Option 11 | Shows Stream-grouped category counts, total stock, low-stock count, 30d sold, and stock value | | |
| TC-18 | CSV export & import | Option 12 (export report), then Option 13 (import CSV with 1 valid, 1 invalid, 1 duplicate row) | Export creates CSV in `exports/`; import inserts only valid new row and reports skipped lines | | |
| TC-19 | CA-3 CSV-to-MySQL migration | Place CA-3 CSVs in `data/`; run Option 14 twice | First run migrates valid products & sales; second run skips duplicates; original CSVs untouched | | |
| TC-20 | Snapshot + binary backup & Alert demo | Run Option 16 and Option 17 | Option 16 creates timestamped files in `backups/`; Option 17 completes Producer-Consumer demo cleanly | | |
