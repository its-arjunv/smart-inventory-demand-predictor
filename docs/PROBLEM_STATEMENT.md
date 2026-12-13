# Problem Statement (Updated for CA-4)

## 1. Context and Background
Small independent retail stores, campus convenience shops, and neighborhood kirana/stationery stores often track inventory using paper registers or disconnected flat files. As daily sales grow, manual tracking fails to warn shopkeepers before fast-moving items run out, while slow-moving items silently tie up cash.

## 2. Why Upgrade from Flat CSV Files (CA-3) to MySQL + JDBC (CA-4)?
Our initial CA-3 prototype solved basic tracking using local CSV files (`data/products.csv` and `data/sales.csv`). However, flat CSV files have real operational limitations:
1. **No True Cross-File ACID Transactions:** Recording a sale must update stock in one file and insert a sale in another. Without a relational database transaction, a sudden crash between writes can leave stock and sales out of sync.
2. **No Enforced Relational Integrity:** Flat files cannot enforce foreign keys (ensuring every sale belongs to a real product) or database-level `CHECK` constraints (preventing negative stock or non-positive quantities).
3. **Full-File Rewrites:** Updating one product required rewriting the entire CSV file.

## 3. Core Problem & CA-4 Solution
Small shops need a lightweight, reliable terminal tool that combines:
- **Relational Persistence (MySQL 8 via Java JDBC):** Enforces primary keys, foreign keys, `CHECK` constraints, indexed lookups, and atomic transactions (`commit` / `rollback`) when recording sales.
- **Transparent Demand & Reorder Analytics:** Computes 30-day average daily sales (including zero-sales days), estimates remaining stock-cover days, ranks replenishment urgency, and generates Stream-based category/low-stock reports.
- **Preserved CSV Interoperability:** Retains CSV import, CSV report export, byte-stream backups, and a non-destructive CA-3 CSV-to-MySQL migration utility.

## 4. Intended Users & Feasibility
- **Primary User:** Small retail shop owners or store clerks operating a local computer via a clean, numbered console menu.
- **Feasibility:** Built using **Java 17**, **Java JDBC + MySQL Connector/J**, and **MySQL 8**—no heavy web framework or GUI overhead, easy to deploy and explain in CA-4 evaluation and viva.
