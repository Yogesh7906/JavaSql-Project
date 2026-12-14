package com.orderflow.cli;

import com.orderflow.exception.InsufficientStockException;
import com.orderflow.model.AboveAverageProduct;
import com.orderflow.model.CategoryPerformance;
import com.orderflow.model.Customer;
import com.orderflow.model.CustomerLifetimeValue;
import com.orderflow.model.CustomerTier;
import com.orderflow.model.LowStockAlert;
import com.orderflow.model.MonthlyRevenue;
import com.orderflow.model.Order;
import com.orderflow.model.OrderItem;
import com.orderflow.model.OrderItemRequest;
import com.orderflow.model.OrderSummary;
import com.orderflow.model.Product;
import com.orderflow.service.InventoryService;
import com.orderflow.service.OrderService;
import com.orderflow.service.ReportService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * Interactive Console UI and automated end-to-end demonstration runner for OrderFlow.
 */
public class ConsoleApp {
    private final InventoryService inventoryService;
    private final OrderService orderService;
    private final ReportService reportService;

    public ConsoleApp(InventoryService inventoryService, OrderService orderService, ReportService reportService) {
        this.inventoryService = inventoryService;
        this.orderService = orderService;
        this.reportService = reportService;
    }

    /**
     * Runs an automated end-to-end walkthrough of SQL analytics, ACID orders, rollback, and cancellation.
     */
    public void runDemo() {
        printBanner("ORDERFLOW - JAVA + SQL ENTERPRISE ORDER & ANALYTICS DEMO");

        printCatalogAndValuation();
        printAllAnalytics();

        printSection("TRANSACTION DEMO 1: Atomic Multi-Item Order Placement");
        Product laptopBefore = inventoryService.getBySku("EL-101");
        Product headsetBefore = inventoryService.getBySku("EL-104");
        System.out.printf("Stock before order -> EL-101: %d | EL-104: %d%n",
                laptopBefore.stockQty(), headsetBefore.stockQty());

        Order placedOrder = orderService.placeOrder(7, List.of(
                new OrderItemRequest("EL-101", 1),
                new OrderItemRequest("EL-104", 2)
        ));
        System.out.printf("Placed Order #%d for %s | Status: %s | Total: $%.2f%n",
                placedOrder.orderId(), placedOrder.customerName(), placedOrder.status(), placedOrder.totalAmount());
        for (OrderItem item : placedOrder.items()) {
            System.out.printf("  - %s (%s) x%d @ $%.2f = $%.2f%n",
                    item.productName(), item.productSku(), item.quantity(), item.unitPrice(), item.lineTotal());
        }

        Product laptopAfterOrder = inventoryService.getBySku("EL-101");
        Product headsetAfterOrder = inventoryService.getBySku("EL-104");
        System.out.printf("Stock after order  -> EL-101: %d | EL-104: %d%n",
                laptopAfterOrder.stockQty(), headsetAfterOrder.stockQty());

        printSection("TRANSACTION DEMO 2: ACID Rollback on Insufficient Stock");
        try {
            // First item (EL-104) is in stock, second item (NW-302) has 0 stock -> entire transaction rolls back!
            orderService.placeOrder(5, List.of(
                    new OrderItemRequest("EL-104", 3),
                    new OrderItemRequest("NW-302", 1)
            ));
        } catch (InsufficientStockException ex) {
            System.out.println("Expected rollback triggered: " + ex.getMessage());
        }
        Product headsetAfterRollback = inventoryService.getBySku("EL-104");
        System.out.printf("Stock after rollback -> EL-104 remains %d (unchanged!)%n",
                headsetAfterRollback.stockQty());

        printSection("TRANSACTION DEMO 3: Order Cancellation & Inventory Restoration");
        Order cancelled = orderService.cancelOrder(placedOrder.orderId());
        Product laptopRestored = inventoryService.getBySku("EL-101");
        Product headsetRestored = inventoryService.getBySku("EL-104");
        System.out.printf("Cancelled Order #%d -> Status: %s%n", cancelled.orderId(), cancelled.status());
        System.out.printf("Stock restored -> EL-101: %d | EL-104: %d%n",
                laptopRestored.stockQty(), headsetRestored.stockQty());

        printBanner("DEMO COMPLETE");
    }

    public void runInteractive() {
        Scanner scanner = new Scanner(System.in);
        printBanner("ORDERFLOW - JAVA + SQL INTERACTIVE CONSOLE");
        boolean running = true;
        while (running) {
            System.out.println("""
                    
                    [1] View Product Catalog & Inventory Valuation
                    [2] View Customers
                    [3] View Orders (v_order_summary)
                    [4] Place New Order (ACID Transaction)
                    [5] Cancel an Order (Restore Stock)
                    [6] Restock Product by SKU
                    [7] Register New Customer
                    [8] Run Full SQL Analytics Dashboard
                    [0] Exit
                    """);
            System.out.print("Select option: ");
            String choice = scanner.nextLine().trim();
            try {
                switch (choice) {
                    case "1" -> printCatalogAndValuation();
                    case "2" -> printCustomers();
                    case "3" -> printOrderSummaries();
                    case "4" -> handlePlaceOrder(scanner);
                    case "5" -> handleCancelOrder(scanner);
                    case "6" -> handleRestock(scanner);
                    case "7" -> handleAddCustomer(scanner);
                    case "8" -> printAllAnalytics();
                    case "0" -> running = false;
                    default -> System.out.println("Invalid option. Choose 0-8.");
                }
            } catch (Exception ex) {
                System.out.println("Error: " + ex.getMessage());
            }
        }
        System.out.println("Goodbye!");
    }

    private void handlePlaceOrder(Scanner scanner) {
        printCustomers();
        System.out.print("Enter Customer ID: ");
        int customerId = Integer.parseInt(scanner.nextLine().trim());

        printCatalogAndValuation();
        List<OrderItemRequest> items = new ArrayList<>();
        while (true) {
            System.out.print("Enter SKU (or DONE to submit): ");
            String sku = scanner.nextLine().trim();
            if ("DONE".equalsIgnoreCase(sku)) {
                break;
            }
            System.out.print("Enter quantity: ");
            int qty = Integer.parseInt(scanner.nextLine().trim());
            items.add(new OrderItemRequest(sku, qty));
        }

        Order order = orderService.placeOrder(customerId, items);
        System.out.printf("Created Order #%d | Total: $%.2f | Status: %s%n",
                order.orderId(), order.totalAmount(), order.status());
    }

    private void handleCancelOrder(Scanner scanner) {
        printOrderSummaries();
        System.out.print("Enter Order ID to cancel: ");
        int orderId = Integer.parseInt(scanner.nextLine().trim());
        Order cancelled = orderService.cancelOrder(orderId);
        System.out.printf("Order #%d status updated to %s and stock restored.%n",
                cancelled.orderId(), cancelled.status());
    }

    private void handleRestock(Scanner scanner) {
        System.out.print("Enter Product SKU: ");
        String sku = scanner.nextLine().trim();
        System.out.print("Enter units to add: ");
        int qty = Integer.parseInt(scanner.nextLine().trim());
        Product updated = inventoryService.restockProduct(sku, qty);
        System.out.printf("Updated %s (%s) stock to %d units.%n",
                updated.sku(), updated.name(), updated.stockQty());
    }

    private void handleAddCustomer(Scanner scanner) {
        System.out.print("Full name: ");
        String name = scanner.nextLine();
        System.out.print("Email: ");
        String email = scanner.nextLine();
        System.out.print("City: ");
        String city = scanner.nextLine();
        System.out.print("Tier (STANDARD / SILVER / GOLD): ");
        CustomerTier tier = CustomerTier.valueOf(scanner.nextLine().trim().toUpperCase());
        Customer created = orderService.registerCustomer(name, email, city, tier);
        System.out.printf("Registered Customer #%d: %s (%s)%n",
                created.customerId(), created.fullName(), created.email());
    }

    private void printCatalogAndValuation() {
        printSection("PRODUCT CATALOG & STREAM VALUATION");
        System.out.printf("%-8s %-34s %-18s %10s %7s %8s%n",
                "SKU", "Product Name", "Category", "Price($)", "Stock", "Reorder");
        System.out.println("-".repeat(90));
        for (Product p : inventoryService.listActiveCatalog()) {
            System.out.printf("%-8s %-34s %-18s %10.2f %7d %8d%n",
                    p.sku(), truncate(p.name(), 34), truncate(p.categoryName(), 18),
                    p.unitPrice(), p.stockQty(), p.reorderLevel());
        }
        System.out.printf("%nTotal Active Inventory Valuation: $%,.2f%n",
                inventoryService.calculateTotalInventoryValuation());
        Map<String, BigDecimal> byCat = inventoryService.calculateInventoryValueByCategory();
        byCat.forEach((cat, val) -> System.out.printf("  - %-20s: $%,.2f%n", cat, val));
    }

    private void printCustomers() {
        printSection("CUSTOMERS");
        System.out.printf("%-4s %-20s %-28s %-14s %-10s%n",
                "ID", "Name", "Email", "City", "Tier");
        System.out.println("-".repeat(80));
        for (Customer c : orderService.listCustomers()) {
            System.out.printf("%-4d %-20s %-28s %-14s %-10s%n",
                    c.customerId(), c.fullName(), c.email(), c.city(), c.tier());
        }
    }

    private void printOrderSummaries() {
        printSection("ORDER SUMMARIES (SQL View: v_order_summary)");
        System.out.printf("%-4s %-18s %-12s %-11s %6s %6s %11s%n",
                "ID", "Customer", "City", "Status", "Items", "Units", "Total($)");
        System.out.println("-".repeat(76));
        for (OrderSummary s : orderService.listOrderSummaries()) {
            System.out.printf("%-4d %-18s %-12s %-11s %6d %6d %11.2f%n",
                    s.orderId(), truncate(s.customerName(), 18), truncate(s.customerCity(), 12),
                    s.status(), s.distinctItems(), s.totalUnits(), s.totalAmount());
        }
    }

    private void printAllAnalytics() {
        printSection("SQL REPORT 1: Category Revenue & Share (CTE + Window Function)");
        System.out.printf("%-20s %7s %7s %13s %10s%n",
                "Category", "Orders", "Units", "Revenue($)", "Share(%)");
        System.out.println("-".repeat(62));
        for (CategoryPerformance cp : reportService.getCategoryPerformance()) {
            System.out.printf("%-20s %7d %7d %13.2f %9.2f%%%n",
                    cp.categoryName(), cp.orderCount(), cp.unitsSold(),
                    cp.grossRevenue(), cp.revenueSharePct());
        }
        System.out.printf("Total Non-Cancelled Revenue: $%,.2f%n", reportService.getTotalActiveRevenue());

        printSection("SQL REPORT 2: Monthly Revenue & Running Total (Window SUM OVER)");
        System.out.printf("%-10s %8s %14s %18s%n",
                "Month", "Orders", "Monthly($)", "Cumulative($)");
        System.out.println("-".repeat(54));
        for (MonthlyRevenue mr : reportService.getMonthlyRevenueTrend()) {
            System.out.printf("%-10s %8d %14.2f %18.2f%n",
                    mr.orderMonth(), mr.orderCount(), mr.monthlyTotal(), mr.cumulativeRevenue());
        }

        printSection("SQL REPORT 3: Customer Lifetime Value (View + DENSE_RANK)");
        System.out.printf("%-5s %-18s %-12s %-9s %7s %12s %10s%n",
                "Rank", "Customer", "City", "Tier", "Orders", "Spend($)", "Avg($)");
        System.out.println("-".repeat(79));
        for (CustomerLifetimeValue clv : reportService.getCustomerLifetimeValues()) {
            System.out.printf("#%-4d %-18s %-12s %-9s %7d %12.2f %10.2f%n",
                    clv.spendRank(), clv.fullName(), clv.city(), clv.tier(),
                    clv.activeOrders(), clv.lifetimeSpend(), clv.avgOrderValue());
        }

        printSection("SQL REPORT 4: Low Stock Alerts (SQL View: v_low_stock_alerts)");
        System.out.printf("%-8s %-30s %6s %8s %-14s %10s%n",
                "SKU", "Product", "Stock", "Reorder", "Alert", "RestockQty");
        System.out.println("-".repeat(82));
        for (LowStockAlert alert : reportService.getLowStockAlerts()) {
            System.out.printf("%-8s %-30s %6d %8d %-14s %10d%n",
                    alert.sku(), truncate(alert.productName(), 30), alert.stockQty(),
                    alert.reorderLevel(), alert.alertStatus(), alert.recommendedRestockQty());
        }

        printSection("SQL REPORT 5: Products Priced Above Category Average (Correlated Subquery)");
        for (AboveAverageProduct aap : reportService.getProductsAboveCategoryAverage()) {
            System.out.printf("  - %s %-30s | Price: $%8.2f vs Category Avg: $%8.2f (%s)%n",
                    aap.sku(), aap.productName(), aap.unitPrice(), aap.categoryAvgPrice(), aap.categoryName());
        }

        printSection("SQL REPORT 6: Inactive Customers (LEFT JOIN Anti-Join)");
        for (Customer c : reportService.getInactiveCustomers()) {
            System.out.printf("  - #%d %s (%s, %s)%n",
                    c.customerId(), c.fullName(), c.city(), c.email());
        }
    }

    private void printBanner(String title) {
        System.out.println("=".repeat(90));
        System.out.println("  " + title);
        System.out.println("=".repeat(90));
    }

    private void printSection(String title) {
        System.out.println();
        System.out.println("--- " + title + " ---");
    }

    private String truncate(String text, int maxLen) {
        return text.length() <= maxLen ? text : text.substring(0, maxLen - 3) + "...";
    }
}
