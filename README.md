# Smart Inventory Demand Predictor (CA-4: JDBC + MySQL 8 Upgrade)

A **100% terminal-based Java 17** inventory management and demand prediction application upgraded from CA-3 (local CSV storage) to **CA-4 (MySQL 8 relational database persistence via Java JDBC)** while preserving all existing console workflows, CSV import/export, byte-stream backups, Stream-based reporting, and the optional Producer-Consumer concurrency demo.

---

## 1. Prerequisites

- **JDK 17** (or higher) on `PATH` (`java -version`, `javac -version`)
- **MySQL 8.0+** Server running locally on port `3306`
- **Maven 3.8+** *(recommended for automatic MySQL Connector/J download)* — OR download `mysql-connector-j-8.4.0.jar` manually into a `lib/` folder
- **Visual Studio Code** with **Extension Pack for Java** (optional but recommended)

---

## 2. Folder Structure

```text
smart-inventory-demand-predictor/
├── .gitignore
├── pom.xml                           # Manages mysql-connector-j 8.4.0 while keeping src/ layout
├── README.md
├── config/
│   └── db.properties.example         # Copy to config/db.properties (gitignored)
├── sql/
│   ├── schema.sql                    # Idempotent MySQL 8 schema (smart_inventory_db)
│   └── sample_data.sql               # Safe INSERT IGNORE sample records
├── docs/
│   ├── PROBLEM_STATEMENT.md
│   ├── OBJECTIVES_AND_SCOPE.md
│   ├── DESIGN.md
│   ├── TESTING.md
│   ├── COURSE_CONCEPT_MAPPING.md
│   ├── PROGRESS_LOG.md
│   └── VIVA_QUESTIONS.md
├── sample-data/                      # Preserved CA-3 CSV sample files
│   ├── products_sample.csv
│   └── sales_sample.csv
├── data/                             # Existing CA-3 CSV files & live CSV snapshots
├── exports/                          # Exported demand/urgency CSV reports
├── backups/                          # Timestamped byte-stream backups
├── src/
│   └── com/smartinventory/
│       ├── Main.java
│       ├── database/
│       │   ├── DatabaseConfig.java
│       │   └── DatabaseConnection.java
│       ├── model/
│       │   ├── Product.java
│       │   ├── Sale.java
│       │   ├── UrgencyLevel.java
│       │   ├── DemandReport.java
│       │   └── CategorySummary.java
│       ├── exception/
│       │   ├── ValidationException.java
│       │   ├── DuplicateEntityException.java
│       │   ├── EntityNotFoundException.java
│       │   ├── InsufficientStockException.java
│       │   └── StorageException.java
│       ├── util/
│       │   ├── CsvUtils.java
│       │   ├── ValidationUtils.java
│       │   └── FileBackupUtil.java
│       ├── repository/
│       │   ├── Repository.java
│       │   ├── ProductRepository.java
│       │   ├── SaleRepository.java
│       │   ├── JdbcProductRepository.java
│       │   ├── JdbcSaleRepository.java
│       │   ├── CsvLoadResult.java
│       │   ├── ProductFileRepository.java
│       │   └── SaleFileRepository.java
│       ├── migration/
│       │   └── CsvToMySqlMigrator.java
│       ├── service/
│       │   ├── InventoryService.java
│       │   └── DemandAnalysisService.java
│       ├── ui/
│       │   └── ConsoleApp.java
│       └── extension/
│           └── StockAlertDemo.java
└── test/
    └── com/smartinventory/
        ├── InventorySelfTest.java
        └── JdbcIntegrationTest.java
```

---

## 3. Database Setup (MySQL 8)

1. Open **MySQL Workbench** or **MySQL Command Line Client** and run `sql/schema.sql`:
   ```bash
   mysql -u root -p < sql/schema.sql
   ```
   *(Safe to run multiple times — uses `CREATE DATABASE IF NOT EXISTS` and `CREATE TABLE IF NOT EXISTS` so existing data is never destroyed.)*
2. *(Optional)* Load sample demo rows into MySQL:
   ```bash
   mysql -u root -p < sql/sample_data.sql
   ```
3. Configure your database credentials safely (never hardcoded in Java):
   - **Option A (Recommended):** Copy `config/db.properties.example` to `config/db.properties` and enter your MySQL username and password. `config/db.properties` is in `.gitignore` so it will never be pushed to GitHub.
   - **Option B (Environment Variables):**
     ```powershell
     # Windows PowerShell
     $env:SMART_INVENTORY_DB_URL="jdbc:mysql://localhost:3306/smart_inventory_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
     $env:SMART_INVENTORY_DB_USER="root"
     $env:SMART_INVENTORY_DB_PASSWORD="your_password"
     ```

---

## 4. Compile & Run Instructions

### Method A: Using Maven (Easiest — Automatically Downloads MySQL Connector/J)
Open a terminal in the project root folder:
```bash
mvn compile
mvn exec:java
```

### Method B: Using Plain `javac` & `java` (Without Maven)
1. Download `mysql-connector-j-8.4.0.jar` from MySQL Downloads and place it inside `lib/`.
2. Compile and run:
   - **Windows PowerShell (VS Code Terminal):**
     ```powershell
     New-Item -ItemType Directory -Force -Path out | Out-Null
     $files = Get-ChildItem -Recurse -Filter *.java -Path src | ForEach-Object { $_.FullName }
     javac -encoding UTF-8 -cp "lib\*" -d out $files
     java -cp "out;lib\*" com.smartinventory.Main
     ```
   - **Linux / macOS / Git Bash:**
     ```bash
     mkdir -p out
     javac -encoding UTF-8 -cp "lib/*" -d out $(find src -name "*.java")
     java -cp "out:lib/*" com.smartinventory.Main
     ```

### Running Tests
- **Offline Unit Tests (no MySQL required):**
  ```bash
  mvn test-compile
  java -cp target/classes:target/test-classes com.smartinventory.InventorySelfTest
  ```
  *(On Windows PowerShell/CMD, replace `:` with `;` in `-cp`.)*
- **Live MySQL + Transaction Rollback Integration Tests:**
  ```bash
  java -cp "target/classes;target/test-classes;lib/*" com.smartinventory.JdbcIntegrationTest
  ```
  *(Or with Maven classpath: `mvn test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass="com.smartinventory.JdbcIntegrationTest"`.)*

---

## 5. Migrating Existing CA-3 CSV Data to MySQL

If you already have `data/products.csv` and `data/sales.csv` from CA-3:
- **Inside the app:** Choose **Option 14** (`Migrate existing CA-3 CSV data into MySQL`).
- **Or standalone from terminal:**
  ```bash
  mvn compile exec:java -Dexec.mainClass="com.smartinventory.migration.CsvToMySqlMigrator"
  ```
The migrator validates every row, inserts products first and sales second (preserving foreign keys), skips duplicates, reports invalid rows, and **never modifies or deletes your original CSV files**.

---

## 6. Console Menu Features

| Option | Feature | Storage / Key Mechanism |
| :---: | :--- | :--- |
| 1–5 | Add, View, Search, Update, Delete products | MySQL `products` table via `PreparedStatement` |
| 6 | Record a sale | **JDBC Transaction** (`setAutoCommit(false)`, `FOR UPDATE`, `commit`/`rollback`) |
| 7 | View sales history | Paginated newest-first query (`LIMIT`/`OFFSET`) |
| 8 | Demand & stock-cover days | 30-day moving average (`totalSold / 30.0`), zero-sales guard |
| 9 | View reorder suggestions | Stream `filter()` + `sorted()` |
| 10 | View urgency ranking (with Top-N) | Deterministic 4-level tie-breaking + Stream `limit()` |
| 11 | Category-wise summary & low-stock report | Stream `Collectors.groupingBy()` + low-stock `filter()` |
| 12 | Export inventory report to CSV | UTF-8 `FileWriter` into `exports/` |
| 13 | Import products from CSV into MySQL | Validated CSV parse -> MySQL insert (skips duplicates) |
| 14 | Migrate CA-3 CSV data to MySQL | Non-destructive `CsvToMySqlMigrator` |
| 15 | Test MySQL database connection | `DatabaseConnection.testConnection()` |
| 16 | CSV snapshot & binary backup | Exports live MySQL snapshot + `FileInputStream`/`FileOutputStream` copy |
| 17 | Producer-Consumer stock alert demo | Optional `wait()` / `notifyAll()` concurrency extension |
| 0 | Exit | Clean terminal exit |

---

## 7. Verification Status Note
This upgraded archive was generated in a sandbox environment without `javac`, `mvn`, or a live MySQL server. All Java files and SQL scripts were statically audited for package paths, imports, syntax balance, and schema alignment, **not** compiled or executed against MySQL here. Please compile and run both `InventorySelfTest` and `JdbcIntegrationTest` on your local JDK 17 + MySQL 8 machine and record your actual results in `docs/TESTING.md`.
