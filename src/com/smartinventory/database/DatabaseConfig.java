package com.smartinventory.database;

import com.smartinventory.exception.StorageException;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Loads MySQL JDBC connection settings safely from outside source code.
 *
 * Precedence order:
 * 1. Environment variables: SMART_INVENTORY_DB_URL, SMART_INVENTORY_DB_USER, SMART_INVENTORY_DB_PASSWORD
 * 2. Local config file: config/db.properties (excluded from Git via .gitignore)
 * 3. Safe local defaults for URL and username (empty password)
 */
public class DatabaseConfig {

    public static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/smart_inventory_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    public static final String DEFAULT_USER = "root";
    public static final Path DEFAULT_CONFIG_PATH = Paths.get("config", "db.properties");

    private final String url;
    private final String username;
    private final String password;
    private final String configSource;

    public DatabaseConfig(String url, String username, String password, String configSource) {
        this.url = url;
        this.username = username;
        this.password = password;
        this.configSource = configSource;
    }

    public static DatabaseConfig loadDefault() {
        return load(DEFAULT_CONFIG_PATH);
    }

    public static DatabaseConfig load(Path propertiesPath) {
        Properties props = new Properties();
        boolean loadedFromFile = false;

        if (propertiesPath != null && Files.exists(propertiesPath)) {
            try (FileInputStream fis = new FileInputStream(propertiesPath.toFile())) {
                props.load(fis);
                loadedFromFile = true;
            } catch (IOException e) {
                throw new StorageException("Failed to read database configuration file: " + propertiesPath, e);
            }
        }

        String envUrl = System.getenv("SMART_INVENTORY_DB_URL");
        String envUser = System.getenv("SMART_INVENTORY_DB_USER");
        String envPass = System.getenv("SMART_INVENTORY_DB_PASSWORD");

        String finalUrl = firstNonBlank(envUrl, props.getProperty("db.url"), DEFAULT_URL);
        String finalUser = firstNonBlank(envUser, props.getProperty("db.user"), DEFAULT_USER);
        String finalPass = envPass != null ? envPass : props.getProperty("db.password", "");

        String source;
        if (envUrl != null || envUser != null || envPass != null) {
            source = "Environment Variables" + (loadedFromFile ? " + " + propertiesPath : "");
        } else if (loadedFromFile) {
            source = propertiesPath.toString();
        } else {
            source = "Built-in localhost defaults (create config/db.properties or set env vars)";
        }

        return new DatabaseConfig(finalUrl, finalUser, finalPass, source);
    }

    private static String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.trim().isEmpty()) {
                return c.trim();
            }
        }
        return "";
    }

    public String getUrl() {
        return url;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getConfigSource() {
        return configSource;
    }
}
