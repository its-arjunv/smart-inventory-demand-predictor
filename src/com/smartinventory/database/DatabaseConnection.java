package com.smartinventory.database;

import com.smartinventory.exception.StorageException;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Central JDBC connection manager using DriverManager and DatabaseConfig.
 * Provides clear, beginner-friendly troubleshooting messages when MySQL or the driver is unavailable.
 */
public class DatabaseConnection {

    private static final String MYSQL_DRIVER_CLASS = "com.mysql.cj.jdbc.Driver";

    private final DatabaseConfig config;

    public DatabaseConnection(DatabaseConfig config) {
        this.config = config;
    }

    public DatabaseConfig getConfig() {
        return config;
    }

    /**
     * Opens a new JDBC Connection to MySQL 8. Callers MUST close it via try-with-resources.
     */
    public Connection getConnection() {
        ensureDriverPresent();
        try {
            return DriverManager.getConnection(
                    config.getUrl(),
                    config.getUsername(),
                    config.getPassword()
            );
        } catch (SQLException e) {
            throw new StorageException(buildFriendlyErrorMessage(e), e);
        }
    }

    /**
     * Tests connectivity to MySQL and returns a readable status message with server metadata.
     */
    public String testConnection() {
        try (Connection conn = getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            return String.format("Connected successfully to %s %s (Database URL: %s | Config: %s)",
                    meta.getDatabaseProductName(),
                    meta.getDatabaseProductVersion(),
                    config.getUrl(),
                    config.getConfigSource());
        } catch (SQLException e) {
            throw new StorageException(buildFriendlyErrorMessage(e), e);
        }
    }

    private void ensureDriverPresent() {
        try {
            Class.forName(MYSQL_DRIVER_CLASS);
        } catch (ClassNotFoundException e) {
            throw new StorageException(
                    "MySQL JDBC driver (mysql-connector-j) was not found on the classpath. "
                            + "Run with Maven ('mvn compile exec:java') or add mysql-connector-j-*.jar to lib/ and -cp.",
                    e);
        }
    }

    private String buildFriendlyErrorMessage(SQLException e) {
        String sqlState = e.getSQLState() == null ? "" : e.getSQLState();
        int errorCode = e.getErrorCode();

        if (errorCode == 1045 || "28000".equals(sqlState)) {
            return "MySQL authentication failed for user '" + config.getUsername()
                    + "'. Check db.user and db.password in config/db.properties (or SMART_INVENTORY_DB_* env vars).";
        }
        if (errorCode == 1049 || "42000".equals(sqlState)) {
            return "Database 'smart_inventory_db' does not exist yet. Run sql/schema.sql in MySQL first.";
        }
        if ("08S01".equals(sqlState) || "08001".equals(sqlState)) {
            return "Cannot reach MySQL server at " + config.getUrl()
                    + ". Make sure the MySQL 8 service is running on port 3306.";
        }
        return "Database connection error (SQLState=" + sqlState + ", Code=" + errorCode + "): " + e.getMessage();
    }
}
