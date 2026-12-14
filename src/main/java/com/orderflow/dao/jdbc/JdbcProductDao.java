package com.orderflow.dao.jdbc;

import com.orderflow.config.DatabaseConfig;
import com.orderflow.dao.ProductDao;
import com.orderflow.exception.DataAccessException;
import com.orderflow.exception.EntityNotFoundException;
import com.orderflow.model.Category;
import com.orderflow.model.Product;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcProductDao implements ProductDao {
    private static final String BASE_SELECT = """
            SELECT p.product_id, p.sku, p.name, p.category_id, c.name AS category_name,
                   p.unit_price, p.stock_qty, p.reorder_level, p.is_active
            FROM products p
            INNER JOIN categories c ON p.category_id = c.category_id
            """;

    private final DatabaseConfig dbConfig;

    public JdbcProductDao(DatabaseConfig dbConfig) {
        this.dbConfig = dbConfig;
    }

    @Override
    public List<Product> findAllActive() {
        String sql = BASE_SELECT + " WHERE p.is_active = TRUE ORDER BY p.sku";
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return mapProducts(rs);
        } catch (SQLException e) {
            throw new DataAccessException("Failed to fetch active products", e);
        }
    }

    @Override
    public Optional<Product> findBySku(String sku) {
        String sql = BASE_SELECT + " WHERE UPPER(p.sku) = UPPER(?)";
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sku);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapProduct(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to find product by SKU: " + sku, e);
        }
    }

    @Override
    public List<Product> findByCategory(String categoryName) {
        String sql = BASE_SELECT + " WHERE p.is_active = TRUE AND LOWER(c.name) = LOWER(?) ORDER BY p.name";
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, categoryName);
            try (ResultSet rs = ps.executeQuery()) {
                return mapProducts(rs);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to find products for category: " + categoryName, e);
        }
    }

    @Override
    public List<Category> findAllCategories() {
        String sql = "SELECT category_id, name, description FROM categories ORDER BY category_id";
        List<Category> categories = new ArrayList<>();
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                categories.add(new Category(
                        rs.getInt("category_id"),
                        rs.getString("name"),
                        rs.getString("description")
                ));
            }
            return categories;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to load categories", e);
        }
    }

    @Override
    public Product insert(String sku, String name, int categoryId, BigDecimal unitPrice, int stockQty, int reorderLevel) {
        String sql = """
                INSERT INTO products (sku, name, category_id, unit_price, stock_qty, reorder_level, is_active)
                VALUES (?, ?, ?, ?, ?, ?, TRUE)
                """;
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, sku);
            ps.setString(2, name);
            ps.setInt(3, categoryId);
            ps.setBigDecimal(4, unitPrice);
            ps.setInt(5, stockQty);
            ps.setInt(6, reorderLevel);
            ps.executeUpdate();
            return findBySku(sku)
                    .orElseThrow(() -> new DataAccessException("Inserted product could not be reloaded: " + sku));
        } catch (SQLException e) {
            throw new DataAccessException("Failed to insert product SKU: " + sku, e);
        }
    }

    @Override
    public Product restockBySku(String sku, int addedQuantity) {
        if (addedQuantity <= 0) {
            throw new IllegalArgumentException("Restock quantity must be positive");
        }
        String sql = "UPDATE products SET stock_qty = stock_qty + ? WHERE UPPER(sku) = UPPER(?)";
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, addedQuantity);
            ps.setString(2, sku);
            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new EntityNotFoundException("Product not found for SKU: " + sku);
            }
            return findBySku(sku)
                    .orElseThrow(() -> new EntityNotFoundException("Product not found for SKU: " + sku));
        } catch (SQLException e) {
            throw new DataAccessException("Failed to restock SKU: " + sku, e);
        }
    }

    private List<Product> mapProducts(ResultSet rs) throws SQLException {
        List<Product> list = new ArrayList<>();
        while (rs.next()) {
            list.add(mapProduct(rs));
        }
        return list;
    }

    private Product mapProduct(ResultSet rs) throws SQLException {
        return new Product(
                rs.getInt("product_id"),
                rs.getString("sku"),
                rs.getString("name"),
                rs.getInt("category_id"),
                rs.getString("category_name"),
                rs.getBigDecimal("unit_price"),
                rs.getInt("stock_qty"),
                rs.getInt("reorder_level"),
                rs.getBoolean("is_active")
        );
    }
}
