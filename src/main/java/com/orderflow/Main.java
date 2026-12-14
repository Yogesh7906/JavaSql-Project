package com.orderflow;

import com.orderflow.cli.ConsoleApp;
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
import com.orderflow.service.InventoryService;
import com.orderflow.service.OrderService;
import com.orderflow.service.ReportService;

/**
 * Application entry point for OrderFlow.
 * Pass --demo to run the automated showcase, or run without args for the interactive CLI.
 */
public class Main {
    public static void main(String[] args) {
        boolean isDemo = args.length > 0 && "--demo".equalsIgnoreCase(args[0]);
        DatabaseConfig config = isDemo && System.getenv("ORDERFLOW_DB_URL") == null
                ? new DatabaseConfig("jdbc:h2:mem:orderflow_demo;DB_CLOSE_DELAY=-1", "sa", "")
                : DatabaseConfig.loadDefault();
        SchemaRunner schemaRunner = new SchemaRunner(config);
        schemaRunner.initializeDatabase();

        ProductDao productDao = new JdbcProductDao(config);
        CustomerDao customerDao = new JdbcCustomerDao(config);
        OrderDao orderDao = new JdbcOrderDao(config);
        AnalyticsDao analyticsDao = new JdbcAnalyticsDao(config);

        InventoryService inventoryService = new InventoryService(productDao);
        OrderService orderService = new OrderService(orderDao, customerDao);
        ReportService reportService = new ReportService(analyticsDao);

        ConsoleApp app = new ConsoleApp(inventoryService, orderService, reportService);
        if (isDemo) {
            app.runDemo();
        } else {
            app.runInteractive();
        }
    }
}
