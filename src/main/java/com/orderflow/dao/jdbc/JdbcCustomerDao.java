package com.orderflow.dao.jdbc;

import com.orderflow.config.DatabaseConfig;
import com.orderflow.dao.CustomerDao;
import com.orderflow.exception.DataAccessException;
import com.orderflow.model.Customer;
import com.orderflow.model.CustomerTier;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcCustomerDao implements CustomerDao {
    private static final String BASE_SELECT =
            "SELECT customer_id, full_name, email, city, tier, created_at FROM customers";

    private final DatabaseConfig dbConfig;

    public JdbcCustomerDao(DatabaseConfig dbConfig) {
        this.dbConfig = dbConfig;
    }

    @Override
    public List<Customer> findAll() {
        String sql = BASE_SELECT + " ORDER BY customer_id";
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Customer> customers = new ArrayList<>();
            while (rs.next()) {
                customers.add(mapCustomer(rs));
            }
            return customers;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to fetch customers", e);
        }
    }

    @Override
    public Optional<Customer> findById(int customerId) {
        String sql = BASE_SELECT + " WHERE customer_id = ?";
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapCustomer(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to find customer ID: " + customerId, e);
        }
    }

    @Override
    public Optional<Customer> findByEmail(String email) {
        String sql = BASE_SELECT + " WHERE LOWER(email) = LOWER(?)";
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapCustomer(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to find customer email: " + email, e);
        }
    }

    @Override
    public Customer insert(String fullName, String email, String city, CustomerTier tier) {
        String sql = "INSERT INTO customers (full_name, email, city, tier) VALUES (?, ?, ?, ?)";
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, fullName);
            ps.setString(2, email);
            ps.setString(3, city);
            ps.setString(4, tier.name());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    int newId = keys.getInt(1);
                    return findById(newId)
                            .orElseThrow(() -> new DataAccessException("Failed to reload inserted customer " + newId));
                }
                throw new DataAccessException("No generated key returned for customer insert");
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to insert customer: " + email, e);
        }
    }

    static Customer mapCustomer(ResultSet rs) throws SQLException {
        return new Customer(
                rs.getInt("customer_id"),
                rs.getString("full_name"),
                rs.getString("email"),
                rs.getString("city"),
                CustomerTier.valueOf(rs.getString("tier")),
                rs.getTimestamp("created_at")
        );
    }
}
