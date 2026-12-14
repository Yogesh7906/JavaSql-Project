package com.orderflow.dao.jdbc;

import com.orderflow.config.DatabaseConfig;
import com.orderflow.dao.OrderDao;
import com.orderflow.exception.DataAccessException;
import com.orderflow.exception.EntityNotFoundException;
import com.orderflow.exception.InsufficientStockException;
import com.orderflow.model.CustomerTier;
import com.orderflow.model.Order;
import com.orderflow.model.OrderItem;
import com.orderflow.model.OrderItemRequest;
import com.orderflow.model.OrderStatus;
import com.orderflow.model.OrderSummary;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcOrderDao implements OrderDao {
    private final DatabaseConfig dbConfig;

    public JdbcOrderDao(DatabaseConfig dbConfig) {
        this.dbConfig = dbConfig;
    }

    private record LineSpec(int productId, String sku, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {}

    /**
     * Atomically validates customer & inventory, deducts stock, and creates the order + line items.
     * Rolls back the entire transaction if any product is missing or lacks stock.
     */
    @Override
    public Order placeOrder(int customerId, List<OrderItemRequest> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one item");
        }

        int createdOrderId;
        try (Connection conn = dbConfig.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                verifyCustomerExists(conn, customerId);
                List<LineSpec> lineSpecs = prepareAndDeductInventory(conn, items);

                BigDecimal totalAmount = lineSpecs.stream()
                        .map(LineSpec::lineTotal)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                createdOrderId = insertOrderHeader(conn, customerId, totalAmount);
                insertOrderItems(conn, createdOrderId, lineSpecs);

                conn.commit();
            } catch (RuntimeException | SQLException ex) {
                rollbackQuietly(conn, ex);
                if (ex instanceof RuntimeException re) {
                    throw re;
                }
                throw new DataAccessException("Order placement transaction failed", ex);
            } finally {
                restoreAutoCommitQuietly(conn, originalAutoCommit);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Database connection error during order placement", e);
        }

        return findById(createdOrderId)
                .orElseThrow(() -> new DataAccessException("Created order not found: " + createdOrderId));
    }

    /**
     * Atomically cancels an active order and restores all line-item quantities back to product stock.
     */
    @Override
    public Order cancelOrder(int orderId) {
        try (Connection conn = dbConfig.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                OrderStatus currentStatus = fetchOrderStatus(conn, orderId)
                        .orElseThrow(() -> new EntityNotFoundException("Order not found: " + orderId));

                if (!currentStatus.canCancel()) {
                    throw new IllegalStateException(
                            "Order #" + orderId + " cannot be cancelled from status " + currentStatus);
                }

                updateStatusInTx(conn, orderId, OrderStatus.CANCELLED);
                restoreOrderStock(conn, orderId);
                conn.commit();
            } catch (RuntimeException | SQLException ex) {
                rollbackQuietly(conn, ex);
                if (ex instanceof RuntimeException re) {
                    throw re;
                }
                throw new DataAccessException("Order cancellation transaction failed", ex);
            } finally {
                restoreAutoCommitQuietly(conn, originalAutoCommit);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Database connection error during order cancellation", e);
        }

        return findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("Order not found: " + orderId));
    }

    @Override
    public Order updateStatus(int orderId, OrderStatus newStatus) {
        if (newStatus == OrderStatus.CANCELLED) {
            return cancelOrder(orderId);
        }
        String sql = "UPDATE orders SET order_status = ? WHERE order_id = ?";
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus.name());
            ps.setInt(2, orderId);
            if (ps.executeUpdate() == 0) {
                throw new EntityNotFoundException("Order not found: " + orderId);
            }
            return findById(orderId)
                    .orElseThrow(() -> new EntityNotFoundException("Order not found: " + orderId));
        } catch (SQLException e) {
            throw new DataAccessException("Failed to update status for order #" + orderId, e);
        }
    }

    @Override
    public Optional<Order> findById(int orderId) {
        String headerSql = """
                SELECT o.order_id, o.customer_id, c.full_name AS customer_name,
                       o.order_status, o.total_amount, o.ordered_at
                FROM orders o
                INNER JOIN customers c ON o.customer_id = c.customer_id
                WHERE o.order_id = ?
                """;
        String itemsSql = """
                SELECT oi.order_item_id, oi.order_id, oi.product_id, p.sku, p.name AS product_name,
                       oi.quantity, oi.unit_price, oi.line_total
                FROM order_items oi
                INNER JOIN products p ON oi.product_id = p.product_id
                WHERE oi.order_id = ?
                ORDER BY oi.order_item_id
                """;
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement headerPs = conn.prepareStatement(headerSql)) {
            headerPs.setInt(1, orderId);
            try (ResultSet rs = headerPs.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                List<OrderItem> items = new ArrayList<>();
                try (PreparedStatement itemsPs = conn.prepareStatement(itemsSql)) {
                    itemsPs.setInt(1, orderId);
                    try (ResultSet irs = itemsPs.executeQuery()) {
                        while (irs.next()) {
                            items.add(new OrderItem(
                                    irs.getInt("order_item_id"),
                                    irs.getInt("order_id"),
                                    irs.getInt("product_id"),
                                    irs.getString("sku"),
                                    irs.getString("product_name"),
                                    irs.getInt("quantity"),
                                    irs.getBigDecimal("unit_price"),
                                    irs.getBigDecimal("line_total")
                            ));
                        }
                    }
                }
                return Optional.of(new Order(
                        rs.getInt("order_id"),
                        rs.getInt("customer_id"),
                        rs.getString("customer_name"),
                        OrderStatus.valueOf(rs.getString("order_status")),
                        rs.getBigDecimal("total_amount"),
                        rs.getTimestamp("ordered_at"),
                        List.copyOf(items)
                ));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to load order #" + orderId, e);
        }
    }

    @Override
    public List<OrderSummary> findAllSummaries() {
        String sql = "SELECT * FROM v_order_summary ORDER BY ordered_at DESC, order_id DESC";
        List<OrderSummary> summaries = new ArrayList<>();
        try (Connection conn = dbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                summaries.add(new OrderSummary(
                        rs.getInt("order_id"),
                        rs.getInt("customer_id"),
                        rs.getString("customer_name"),
                        rs.getString("customer_city"),
                        CustomerTier.valueOf(rs.getString("customer_tier")),
                        OrderStatus.valueOf(rs.getString("order_status")),
                        rs.getInt("distinct_items"),
                        rs.getInt("total_units"),
                        rs.getBigDecimal("total_amount"),
                        rs.getTimestamp("ordered_at")
                ));
            }
            return summaries;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to query v_order_summary", e);
        }
    }

    private void verifyCustomerExists(Connection conn, int customerId) throws SQLException {
        String sql = "SELECT 1 FROM customers WHERE customer_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new EntityNotFoundException("Customer not found: ID " + customerId);
                }
            }
        }
    }

    private List<LineSpec> prepareAndDeductInventory(Connection conn, List<OrderItemRequest> items)
            throws SQLException {
        String lookupSql = """
                SELECT product_id, sku, unit_price, stock_qty, is_active
                FROM products
                WHERE UPPER(sku) = UPPER(?)
                """;
        String deductSql = """
                UPDATE products
                SET stock_qty = stock_qty - ?
                WHERE product_id = ? AND stock_qty >= ? AND is_active = TRUE
                """;

        List<LineSpec> lineSpecs = new ArrayList<>();
        try (PreparedStatement lookupPs = conn.prepareStatement(lookupSql);
             PreparedStatement deductPs = conn.prepareStatement(deductSql)) {
            for (OrderItemRequest req : items) {
                if (req.quantity() <= 0) {
                    throw new IllegalArgumentException("Quantity must be positive for SKU: " + req.sku());
                }

                lookupPs.setString(1, req.sku());
                int productId;
                String canonicalSku;
                BigDecimal unitPrice;
                int availableQty;
                boolean active;

                try (ResultSet rs = lookupPs.executeQuery()) {
                    if (!rs.next()) {
                        throw new EntityNotFoundException("Product SKU not found: " + req.sku());
                    }
                    productId = rs.getInt("product_id");
                    canonicalSku = rs.getString("sku");
                    unitPrice = rs.getBigDecimal("unit_price");
                    availableQty = rs.getInt("stock_qty");
                    active = rs.getBoolean("is_active");
                }

                if (!active) {
                    throw new IllegalStateException("Product is inactive: " + canonicalSku);
                }

                deductPs.setInt(1, req.quantity());
                deductPs.setInt(2, productId);
                deductPs.setInt(3, req.quantity());
                int updated = deductPs.executeUpdate();
                if (updated == 0) {
                    throw new InsufficientStockException(canonicalSku, req.quantity(), availableQty);
                }

                BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(req.quantity()));
                lineSpecs.add(new LineSpec(productId, canonicalSku, req.quantity(), unitPrice, lineTotal));
            }
        }
        return lineSpecs;
    }

    private int insertOrderHeader(Connection conn, int customerId, BigDecimal totalAmount) throws SQLException {
        String sql = "INSERT INTO orders (customer_id, order_status, total_amount) VALUES (?, 'PLACED', ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, customerId);
            ps.setBigDecimal(2, totalAmount);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new DataAccessException("Failed to retrieve generated order_id");
            }
        }
    }

    private void insertOrderItems(Connection conn, int orderId, List<LineSpec> lineSpecs) throws SQLException {
        String sql = """
                INSERT INTO order_items (order_id, product_id, quantity, unit_price, line_total)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (LineSpec spec : lineSpecs) {
                ps.setInt(1, orderId);
                ps.setInt(2, spec.productId());
                ps.setInt(3, spec.quantity());
                ps.setBigDecimal(4, spec.unitPrice());
                ps.setBigDecimal(5, spec.lineTotal());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private Optional<OrderStatus> fetchOrderStatus(Connection conn, int orderId) throws SQLException {
        String sql = "SELECT order_status FROM orders WHERE order_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next()
                        ? Optional.of(OrderStatus.valueOf(rs.getString("order_status")))
                        : Optional.empty();
            }
        }
    }

    private void updateStatusInTx(Connection conn, int orderId, OrderStatus status) throws SQLException {
        String sql = "UPDATE orders SET order_status = ? WHERE order_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setInt(2, orderId);
            ps.executeUpdate();
        }
    }

    private void restoreOrderStock(Connection conn, int orderId) throws SQLException {
        String selectItems = "SELECT product_id, quantity FROM order_items WHERE order_id = ?";
        String restoreSql = "UPDATE products SET stock_qty = stock_qty + ? WHERE product_id = ?";
        try (PreparedStatement selectPs = conn.prepareStatement(selectItems);
             PreparedStatement restorePs = conn.prepareStatement(restoreSql)) {
            selectPs.setInt(1, orderId);
            try (ResultSet rs = selectPs.executeQuery()) {
                while (rs.next()) {
                    restorePs.setInt(1, rs.getInt("quantity"));
                    restorePs.setInt(2, rs.getInt("product_id"));
                    restorePs.addBatch();
                }
            }
            restorePs.executeBatch();
        }
    }

    private void rollbackQuietly(Connection conn, Exception cause) {
        try {
            conn.rollback();
        } catch (SQLException rollbackEx) {
            cause.addSuppressed(rollbackEx);
        }
    }

    private void restoreAutoCommitQuietly(Connection conn, boolean originalAutoCommit) {
        try {
            conn.setAutoCommit(originalAutoCommit);
        } catch (SQLException ignored) {
            // Connection is closing via try-with-resources
        }
    }
}
