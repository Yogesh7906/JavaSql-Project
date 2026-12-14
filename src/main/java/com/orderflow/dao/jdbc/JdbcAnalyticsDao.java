package com.orderflow.dao.jdbc;

import com.orderflow.config.DatabaseConfig;
import com.orderflow.dao.AnalyticsDao;
import com.orderflow.exception.DataAccessException;
import com.orderflow.model.AboveAverageProduct;
import com.orderflow.model.CategoryPerformance;
import com.orderflow.model.Customer;
import com.orderflow.model.CustomerLifetimeValue;
import com.orderflow.model.CustomerTier;
import com.orderflow.model.LowStockAlert;
import com.orderflow.model.MonthlyRevenue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Executes analytical SQL reports using CTEs, window functions, views, and correlated subqueries.
 */
public class JdbcAnalyticsDao implements AnalyticsDao {
    private final DatabaseConfig dbConfig;

    public JdbcAnalyticsDao(DatabaseConfig dbConfig) {
        this.dbConfig = dbConfig;
    }

    @Override
    public List<CategoryPerformance> getCategoryPerformance() {
        String sql = """
                WITH active_order_lines AS (
                    SELECT
                        oi.order_id,
                        oi.product_id,
                        oi.quantity,
                        oi.line_total
                    FROM order_items oi
                    INNER JOIN orders o ON oi.order_id = o.order_id
                    WHERE o.order_status <> 'CANCELLED'
                ),
                category_sales AS (
                    SELECT
                        cat.category_id,
                        cat.name AS category_name,
                        COUNT(DISTINCT aol.order_id) AS order_count,
                        COALESCE(SUM(aol.quantity), 0) AS units_sold,
                        COALESCE(SUM(aol.line_total), 0.00) AS gross_revenue
                    FROM categories cat
                    LEFT JOIN products p ON cat.category_id = p.category_id
                    LEFT JOIN active_order_lines aol ON p.product_id = aol.product_id
                    GROUP BY cat.category_id, cat.name
                )
                SELECT
                    category_name,
                    order_count,
                    units_sold,
                    gross_revenue,
                    ROUND(
                        gross_revenue * 100.0 / NULLIF(SUM(gross_revenue) OVER (), 0),
                        2
                    ) AS revenue_share_pct
                FROM category_sales
                ORDER BY gross_revenue DESC
                """;
        List<CategoryPerformance> results = new ArrayList<>();
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                results.add(new CategoryPerformance(
                        rs.getString("category_name"),
                        rs.getInt("order_count"),
                        rs.getInt("units_sold"),
                        rs.getBigDecimal("gross_revenue"),
                        rs.getBigDecimal("revenue_share_pct")
                ));
            }
            return results;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to fetch category performance analytics", e);
        }
    }

    @Override
    public List<CustomerLifetimeValue> getCustomerLifetimeValues() {
        String sql = "SELECT * FROM v_customer_lifetime_value ORDER BY spend_rank, customer_id";
        List<CustomerLifetimeValue> results = new ArrayList<>();
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                results.add(new CustomerLifetimeValue(
                        rs.getInt("customer_id"),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getString("city"),
                        CustomerTier.valueOf(rs.getString("tier")),
                        rs.getInt("completed_or_active_orders"),
                        rs.getBigDecimal("lifetime_spend"),
                        rs.getBigDecimal("avg_order_value"),
                        rs.getInt("spend_rank")
                ));
            }
            return results;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to fetch customer lifetime value view", e);
        }
    }

    @Override
    public List<LowStockAlert> getLowStockAlerts() {
        String sql = "SELECT * FROM v_low_stock_alerts ORDER BY stock_qty ASC, sku ASC";
        List<LowStockAlert> results = new ArrayList<>();
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                results.add(new LowStockAlert(
                        rs.getInt("product_id"),
                        rs.getString("sku"),
                        rs.getString("product_name"),
                        rs.getString("category_name"),
                        rs.getInt("stock_qty"),
                        rs.getInt("reorder_level"),
                        rs.getString("alert_status"),
                        rs.getInt("recommended_restock_qty")
                ));
            }
            return results;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to fetch low stock alerts view", e);
        }
    }

    @Override
    public List<MonthlyRevenue> getMonthlyRevenueTrend() {
        String sql = """
                WITH monthly_revenue AS (
                    SELECT
                        SUBSTRING(CAST(ordered_at AS VARCHAR(30)), 1, 7) AS order_month,
                        COUNT(*) AS order_count,
                        SUM(total_amount) AS monthly_total
                    FROM orders
                    WHERE order_status <> 'CANCELLED'
                    GROUP BY SUBSTRING(CAST(ordered_at AS VARCHAR(30)), 1, 7)
                )
                SELECT
                    order_month,
                    order_count,
                    monthly_total,
                    SUM(monthly_total) OVER (ORDER BY order_month) AS cumulative_revenue
                FROM monthly_revenue
                ORDER BY order_month
                """;
        List<MonthlyRevenue> results = new ArrayList<>();
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                results.add(new MonthlyRevenue(
                        rs.getString("order_month"),
                        rs.getInt("order_count"),
                        rs.getBigDecimal("monthly_total"),
                        rs.getBigDecimal("cumulative_revenue")
                ));
            }
            return results;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to fetch monthly revenue trend", e);
        }
    }

    @Override
    public List<AboveAverageProduct> getProductsAboveCategoryAverage() {
        String sql = """
                SELECT
                    p.sku,
                    p.name AS product_name,
                    cat.name AS category_name,
                    p.unit_price,
                    (
                        SELECT ROUND(AVG(p2.unit_price), 2)
                        FROM products p2
                        WHERE p2.category_id = p.category_id
                    ) AS category_avg_price
                FROM products p
                INNER JOIN categories cat ON p.category_id = cat.category_id
                WHERE p.unit_price > (
                    SELECT AVG(p3.unit_price)
                    FROM products p3
                    WHERE p3.category_id = p.category_id
                )
                ORDER BY p.unit_price DESC
                """;
        List<AboveAverageProduct> results = new ArrayList<>();
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                results.add(new AboveAverageProduct(
                        rs.getString("sku"),
                        rs.getString("product_name"),
                        rs.getString("category_name"),
                        rs.getBigDecimal("unit_price"),
                        rs.getBigDecimal("category_avg_price")
                ));
            }
            return results;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to query above-average products", e);
        }
    }

    @Override
    public List<Customer> getInactiveCustomers() {
        String sql = """
                SELECT c.customer_id, c.full_name, c.email, c.city, c.tier, c.created_at
                FROM customers c
                LEFT JOIN orders o
                    ON c.customer_id = o.customer_id
                   AND o.order_status <> 'CANCELLED'
                WHERE o.order_id IS NULL
                ORDER BY c.customer_id
                """;
        List<Customer> results = new ArrayList<>();
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                results.add(JdbcCustomerDao.mapCustomer(rs));
            }
            return results;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to query inactive customers", e);
        }
    }
}
