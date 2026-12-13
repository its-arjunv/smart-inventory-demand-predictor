# Project Progress Log (CA-3 to CA-4)

> **Instructions for Student:** Record your real dates, Git commit hashes (`git rev-parse --short HEAD`), and verification notes honestly as you test and refine your CA-4 upgrade.

## Student & Repository Details
- **Team Members:** Arjun Verma, Aditya Gupta, Devansh, Gaurika
- **Faculty Evaluator:** Mr. Rahul Kumar
- **GitHub Repository URL:** ___________________________________
- **JDK & MySQL Versions Used:** _______________________________

---

## CA-4 Upgrade Milestone Tracker

| Date | Milestone / Task | Key Files | Commit Hash | Status / Notes |
| :--- | :--- | :--- | :---: | :--- |
| YYYY-MM-DD | CA-3 baseline completed (terminal app + CSV persistence) | `src/*`, `docs/*` | | |
| YYYY-MM-DD | MySQL 8 database schema & sample data created and tested | `sql/schema.sql`, `sql/sample_data.sql` | | |
| YYYY-MM-DD | JDBC connection & externalized config added | `database/DatabaseConfig.java`, `DatabaseConnection.java`, `pom.xml` | | |
| YYYY-MM-DD | JDBC repositories & ACID sale transaction implemented | `ProductRepository.java`, `SaleRepository.java`, `JdbcProductRepository.java`, `JdbcSaleRepository.java` | | |
| YYYY-MM-DD | CA-3 CSV-to-MySQL migrator & Stream category reports added | `CsvToMySqlMigrator.java`, `CategorySummary.java`, `DemandAnalysisService.java` | | |
| YYYY-MM-DD | Automated tests (`InventorySelfTest`, `JdbcIntegrationTest`) & manual TCs executed | `test/*`, `docs/TESTING.md` | | |
| YYYY-MM-DD | Final code review, refactoring, documentation & viva prep | `README.md`, `docs/*` | | |
