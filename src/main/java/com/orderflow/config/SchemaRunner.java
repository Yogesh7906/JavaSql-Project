package com.orderflow.config;

import com.orderflow.exception.DataAccessException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Executes schema, seed, and view SQL scripts using standard JDBC statements.
 */
public class SchemaRunner {
    private final DatabaseConfig config;
    private final Path sqlDir;

    public SchemaRunner(DatabaseConfig config) {
        this(config, Path.of("sql"));
    }

    public SchemaRunner(DatabaseConfig config, Path sqlDir) {
        this.config = config;
        this.sqlDir = sqlDir;
    }

    /**
     * Initializes tables, conditionally seeds initial data if empty, and creates SQL views.
     */
    public void initializeDatabase() {
        try (Connection conn = config.getConnection()) {
            executeScript(conn, sqlDir.resolve("01_schema.sql"));
            if (isCatalogEmpty(conn)) {
                executeScript(conn, sqlDir.resolve("02_seed_data.sql"));
            }
            executeScript(conn, sqlDir.resolve("03_views.sql"));
        } catch (SQLException | IOException e) {
            throw new DataAccessException("Failed to initialize database schema", e);
        }
    }

    private boolean isCatalogEmpty(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM categories")) {
            return rs.next() && rs.getInt(1) == 0;
        }
    }

    public void executeScript(Connection conn, Path scriptPath) throws IOException, SQLException {
        String content = Files.readString(scriptPath, StandardCharsets.UTF_8);
        List<String> statements = parseStatements(content);
        try (Statement stmt = conn.createStatement()) {
            for (String sql : statements) {
                stmt.execute(sql);
            }
        }
    }

    /**
     * Splits SQL text into individual statements while respecting single-quoted strings and '--' comments.
     */
    static List<String> parseStatements(String sqlContent) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        int len = sqlContent.length();

        for (int i = 0; i < len; i++) {
            char c = sqlContent.charAt(i);
            if (!inSingleQuote && c == '-' && i + 1 < len && sqlContent.charAt(i + 1) == '-') {
                while (i < len && sqlContent.charAt(i) != '\n') {
                    i++;
                }
                current.append('\n');
                continue;
            }
            if (c == '\'') {
                if (inSingleQuote && i + 1 < len && sqlContent.charAt(i + 1) == '\'') {
                    current.append("''");
                    i++;
                    continue;
                }
                inSingleQuote = !inSingleQuote;
            }
            if (c == ';' && !inSingleQuote) {
                String trimmed = current.toString().trim();
                if (!trimmed.isEmpty()) {
                    statements.add(trimmed);
                }
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        String tail = current.toString().trim();
        if (!tail.isEmpty()) {
            statements.add(tail);
        }
        return statements;
    }
}
