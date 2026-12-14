package com.orderflow.config;

import com.orderflow.exception.DataAccessException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Manages JDBC connection configuration from properties, environment variables, or test overrides.
 */
public class DatabaseConfig {
    private static final String DEFAULT_URL = "jdbc:h2:file:./data/orderflow_db;DB_CLOSE_DELAY=-1";
    private static final String DEFAULT_USER = "sa";
    private static final String DEFAULT_PASSWORD = "";

    private final String url;
    private final String user;
    private final String password;

    public DatabaseConfig(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password == null ? "" : password;
    }

    /**
     * Loads configuration from environment variables, local config file, or classpath defaults.
     */
    public static DatabaseConfig loadDefault() {
        Properties props = new Properties();
        Path localProps = Path.of("src", "main", "resources", "db.properties");
        if (Files.exists(localProps)) {
            try (InputStream in = Files.newInputStream(localProps)) {
                props.load(in);
            } catch (IOException e) {
                throw new DataAccessException("Failed to read " + localProps, e);
            }
        } else {
            try (InputStream in = DatabaseConfig.class.getResourceAsStream("/db.properties")) {
                if (in != null) {
                    props.load(in);
                }
            } catch (IOException e) {
                throw new DataAccessException("Failed to read classpath db.properties", e);
            }
        }

        String url = envOrProp("ORDERFLOW_DB_URL", props, "db.url", DEFAULT_URL);
        String user = envOrProp("ORDERFLOW_DB_USER", props, "db.user", DEFAULT_USER);
        String password = envOrProp("ORDERFLOW_DB_PASSWORD", props, "db.password", DEFAULT_PASSWORD);
        return new DatabaseConfig(url, user, password);
    }

    private static String envOrProp(String envKey, Properties props, String propKey, String fallback) {
        String envVal = System.getenv(envKey);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        return props.getProperty(propKey, fallback).trim();
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    public String getUrl() {
        return url;
    }
}
