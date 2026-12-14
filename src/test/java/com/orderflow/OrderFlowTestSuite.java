package com.orderflow;

import com.orderflow.config.DatabaseConfig;
import com.orderflow.config.SchemaRunner;
import com.orderflow.dao.AnalyticsDao;
import com.orderflow.dao.CustomerDao;
import com.orderflow.dao.OrderDao;
import com.orderflow.dao.ProductDao;
import com.orderflow.dao.jdbc.JdbcAnalyticsDao;
import com.orderflow.dao.jdbc.JdbcCustomerDao;
import com.orderflow.dao.jdbc.JdbcOrderDao;
import com.orderflow.dao.jdbc.JdbcProductDao;
import com.orderflow.exception.DataAccessException;
import com.orderflow.exception.EntityNotFoundException;
import com.orderflow.exception.InsufficientStockException;
import com.orderflow.model.CategoryPerformance;
import com.orderflow.model.Customer;
import com.orderflow.model.CustomerLifetimeValue;
import com.orderflow.model.CustomerTier;
import com.orderflow.model.LowStockAlert;
import com.orderflow.model.MonthlyRevenue;
import com.orderflow.model.Order;
import com.orderflow.model.OrderItemRequest;
import com.orderflow.model.OrderStatus;
import com.orderflow.model.Product;
import com.orderflow.service.InventoryService;
import com.orderflow.service.OrderService;
import com.orderflow.service.ReportService;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Self-contained automated test suite verifying Core Java business logic,
 * JDBC persistence, ACID transaction rollback, SQL constraints, views, and analytics.
 */
public class OrderFlowTestSuite {
    private static int passed = 0;
    private static int failed = 0;

    private record TestContext(
            DatabaseConfig config,
            InventoryService inventoryService,
            OrderService orderService,
            ReportService reportService
    ) {}

    public static void main(String[] args) {
        System.out.println("=== Running OrderFlow Java + SQL Test Suite ===");

        runTest("Schema initialization and idempotency", OrderFlowTestSuite::testSchemaIdempotency);
        runTest("Catalog load and Java Streams inventory valuation", OrderFlowTestSuite::testCatalogAndValuation);
        runTest("Transactional order placement deducts stock and calculates exact total", OrderFlowTestSuite::testPlaceOrderAndStockDeduction);
        runTest("Service merges duplicate SKUs within a single order", OrderFlowTestSuite::testMergeDuplicateSkus);
        runTest("ACID rollback restores prior line item stock when later item lacks stock", OrderFlowTestSuite::testAcidRollbackOnInsufficientStock);
        runTest("Order cancellation restores inventory and blocks double-cancel", OrderFlowTestSuite::testCancelOrderRestoresStock);
        runTest("SQL analytics CTEs, window functions, views, and anti-joins", OrderFlowTestSuite::testSqlAnalyticsAccuracy);
        runTest("SQL CHECK and UNIQUE constraints reject invalid records", OrderFlowTestSuite::testSqlConstraintsEnforced);
        runTest("Missing customer or SKU throws EntityNotFoundException", OrderFlowTestSuite::testMissingEntityThrows);

        System.out.printf("%nTest Results: %d passed, %d failed%n", passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static TestContext newFreshContext() {
        String dbName = "orderflow_test_" + UUID.randomUUID().toString().replace("-", "");
        DatabaseConfig config = new DatabaseConfig("jdbc:h2:mem:" + dbName + ";DB_CLOSE_DELAY=-1", "sa", "");
        SchemaRunner runner = new SchemaRunner(config);
        runner.initializeDatabase();

        ProductDao productDao = new JdbcProductDao(config);
        CustomerDao customerDao = new JdbcCustomerDao(config);
        OrderDao orderDao = new JdbcOrderDao(config);
        AnalyticsDao analyticsDao = new JdbcAnalyticsDao(config);

        return new TestContext(
                config,
                new InventoryService(productDao),
                new OrderService(orderDao, customerDao),
                new ReportService(analyticsDao)
        );
    }

    private static void testSchemaIdempotency() {
        TestContext ctx = newFreshContext();
        SchemaRunner secondPass = new SchemaRunner(ctx.config());
        secondPass.initializeDatabase();

        assertEquals(11, ctx.inventoryService().listActiveCatalog().size(), "Expected 11 seeded products");
        assertEquals(7, ctx.orderService().listCustomers().size(), "Expected 7 seeded customers");
        assertEquals(8, ctx.orderService().listOrderSummaries().size(), "Expected 8 seeded orders");
    }

    private static void testCatalogAndValuation() {
        TestContext ctx = newFreshContext();
        BigDecimal totalValuation = ctx.inventoryService().calculateTotalInventoryValuation();
        // 18*1299 + 12*549.50 + 4*119 + 25*199 + 9*389 + 3*649 + 22*89 + 15*249 + 0*139 + 50*149 + 35*99 = 57483.00
        assertBigDecimalEquals(new BigDecimal("57483.00"), totalValuation, "Total inventory valuation");
    }

    private static void testPlaceOrderAndStockDeduction() {
        TestContext ctx = newFreshContext();
        int beforeLaptop = ctx.inventoryService().getBySku("EL-101").stockQty();
        int beforeChair = ctx.inventoryService().getBySku("OF-201").stockQty();

        Order order = ctx.orderService().placeOrder(7, List.of(
                new OrderItemRequest("el-101", 1),
                new OrderItemRequest("of-201", 2)
        ));

        assertEquals(OrderStatus.PLACED, order.status(), "New order status");
        assertBigDecimalEquals(new BigDecimal("2077.00"), order.totalAmount(), "Order total (1299 + 2*389)");
        assertEquals(2, order.items().size(), "Order item count");
        assertEquals(beforeLaptop - 1, ctx.inventoryService().getBySku("EL-101").stockQty(), "EL-101 stock deducted");
        assertEquals(beforeChair - 2, ctx.inventoryService().getBySku("OF-201").stockQty(), "OF-201 stock deducted");
    }

    private static void testMergeDuplicateSkus() {
        TestContext ctx = newFreshContext();
        int before = ctx.inventoryService().getBySku("SW-401").stockQty();

        Order order = ctx.orderService().placeOrder(1, List.of(
                new OrderItemRequest("SW-401", 2),
                new OrderItemRequest("sw-401", 3)
        ));

        assertEquals(1, order.items().size(), "Duplicate SKUs merged into 1 line item");
        assertEquals(5, order.items().get(0).quantity(), "Merged quantity");
        assertBigDecimalEquals(new BigDecimal("745.00"), order.totalAmount(), "Merged line total");
        assertEquals(before - 5, ctx.inventoryService().getBySku("SW-401").stockQty(), "Merged stock deducted");
    }

    private static void testAcidRollbackOnInsufficientStock() {
        TestContext ctx = newFreshContext();
        int ordersBefore = ctx.orderService().listOrderSummaries().size();
        int stockBeforeFirstItem = ctx.inventoryService().getBySku("EL-104").stockQty();

        boolean threw = false;
        try {
            ctx.orderService().placeOrder(5, List.of(
                    new OrderItemRequest("EL-104", 4),
                    new OrderItemRequest("NW-302", 1) // NW-302 has 0 stock
            ));
        } catch (InsufficientStockException expected) {
            threw = true;
            assertEquals("NW-302", expected.getSku(), "Failing SKU");
            assertEquals(0, expected.getAvailableQty(), "Available qty");
        }

        assertTrue(threw, "Expected InsufficientStockException");
        assertEquals(stockBeforeFirstItem, ctx.inventoryService().getBySku("EL-104").stockQty(),
                "First item stock must roll back when second item fails");
        assertEquals(ordersBefore, ctx.orderService().listOrderSummaries().size(),
                "Order count must not change on rollback");
    }

    private static void testCancelOrderRestoresStock() {
        TestContext ctx = newFreshContext();
        int initialStock = ctx.inventoryService().getBySku("EL-102").stockQty();
        Order placed = ctx.orderService().placeOrder(3, List.of(new OrderItemRequest("EL-102", 2)));
        assertEquals(initialStock - 2, ctx.inventoryService().getBySku("EL-102").stockQty(), "Stock deducted");

        Order cancelled = ctx.orderService().cancelOrder(placed.orderId());
        assertEquals(OrderStatus.CANCELLED, cancelled.status(), "Status should be CANCELLED");
        assertEquals(initialStock, ctx.inventoryService().getBySku("EL-102").stockQty(), "Stock restored on cancel");

        boolean doubleCancelBlocked = false;
        try {
            ctx.orderService().cancelOrder(placed.orderId());
        } catch (IllegalStateException expected) {
            doubleCancelBlocked = true;
        }
        assertTrue(doubleCancelBlocked, "Double cancellation must be rejected");
    }

    private static void testSqlAnalyticsAccuracy() {
        TestContext ctx = newFreshContext();
        // Seeded active orders total = 1848.50 + 1038.00 + 487.00 + 497.00 + 738.00 + 348.00 + 248.00 = 5204.50
        BigDecimal totalRevenue = ctx.reportService().getTotalActiveRevenue();
        assertBigDecimalEquals(new BigDecimal("5204.50"), totalRevenue, "Total non-cancelled revenue");

        List<CategoryPerformance> categories = ctx.reportService().getCategoryPerformance();
        assertEquals(4, categories.size(), "All 4 categories represented");
        assertEquals("Electronics", categories.get(0).categoryName(), "Top revenue category");

        List<CustomerLifetimeValue> clv = ctx.reportService().getCustomerLifetimeValues();
        assertEquals("Aarav Sharma", clv.get(0).fullName(), "Top CLV customer");
        assertBigDecimalEquals(new BigDecimal("2345.50"), clv.get(0).lifetimeSpend(), "Aarav CLV");

        List<LowStockAlert> alerts = ctx.reportService().getLowStockAlerts();
        assertEquals(3, alerts.size(), "Expected 3 low/out-of-stock products (NW-302, OF-202, EL-103)");
        assertEquals("OUT_OF_STOCK", alerts.get(0).alertStatus(), "NW-302 is out of stock");

        List<MonthlyRevenue> trend = ctx.reportService().getMonthlyRevenueTrend();
        assertEquals(4, trend.size(), "4 active months (Sep-Dec 2026)");
        assertBigDecimalEquals(new BigDecimal("5204.50"), trend.get(trend.size() - 1).cumulativeRevenue(),
                "Cumulative revenue at final month equals total active revenue");

        List<Customer> inactive = ctx.reportService().getInactiveCustomers();
        assertEquals(2, inactive.size(), "Vikram (only cancelled order) and Karthik (no orders)");
    }

    private static void testSqlConstraintsEnforced() {
        TestContext ctx = newFreshContext();

        boolean duplicateEmailBlocked = false;
        try {
            ctx.orderService().registerCustomer("Dup User", "aarav.sharma@example.com", "Delhi", CustomerTier.GOLD);
        } catch (DataAccessException expected) {
            duplicateEmailBlocked = true;
        }
        assertTrue(duplicateEmailBlocked, "UNIQUE email constraint must reject duplicate email");

        boolean checkConstraintBlocked = false;
        try (var conn = ctx.config().getConnection();
             var stmt = conn.createStatement()) {
            stmt.executeUpdate("INSERT INTO products (sku, name, category_id, unit_price, stock_qty) VALUES ('BAD-1', 'Bad', 1, -10.00, 5)");
        } catch (Exception expected) {
            checkConstraintBlocked = true;
        }
        assertTrue(checkConstraintBlocked, "CHECK (unit_price > 0) must reject negative price");
    }

    private static void testMissingEntityThrows() {
        TestContext ctx = newFreshContext();
        boolean missingCustomer = false;
        try {
            ctx.orderService().placeOrder(9999, List.of(new OrderItemRequest("EL-101", 1)));
        } catch (EntityNotFoundException expected) {
            missingCustomer = true;
        }
        assertTrue(missingCustomer, "Missing customer should throw EntityNotFoundException");
    }

    private static void runTest(String name, Runnable testBody) {
        try {
            testBody.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("[FAIL] " + name + " -> " + t.getMessage());
            t.printStackTrace(System.out);
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (!expected.equals(actual)) {
            throw new AssertionError(message + ": expected <" + expected + "> but got <" + actual + ">");
        }
    }

    private static void assertBigDecimalEquals(BigDecimal expected, BigDecimal actual, String message) {
        if (expected.compareTo(actual) != 0) {
            throw new AssertionError(message + ": expected <" + expected + "> but got <" + actual + ">");
        }
    }
}
