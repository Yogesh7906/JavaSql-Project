# OrderFlow — Enterprise Order, Inventory & Revenue Analytics System (Java + SQL)

A unified **Core Java + Relational SQL** application demonstrating production-style layered architecture, **JDBC (`java.sql.*`)** persistence, **ACID transaction management**, **Java Streams**, and **advanced analytical SQL** (CTEs, window functions, correlated subqueries, views, and anti-joins).

---

## Key Capabilities

### Core Java & JDBC
- **Layered Architecture:** Clean separation across `config`, `model`, `dao` (`dao.jdbc`), `service`, `exception`, and `cli`.
- **Modern Java (Java 17+):** Immutable `record` domain models & DTOs, strongly typed `enum` states (`OrderStatus`, `CustomerTier`), `Optional`, Streams & `Collectors`, and `BigDecimal` for exact monetary calculations.
- **Standard JDBC (`java.sql.*`):** Parameterized `PreparedStatement` queries (SQL-injection safe), `Statement.RETURN_GENERATED_KEYS`, `addBatch()`/`executeBatch()`, and `try-with-resources` resource management.
- **ACID Transaction Control:** `JdbcOrderDao` disables auto-commit (`conn.setAutoCommit(false)`), validates and deducts stock atomically (`WHERE stock_qty >= ?`), creates orders + line items, and calls `conn.rollback()` if any line item fails — ensuring zero partial updates.
- **Automated Test Suite:** Self-contained Java test suite (`OrderFlowTestSuite`) verifying schema idempotency, Streams valuation, order placement, duplicate-SKU merging, ACID rollback, order cancellation stock restoration, SQL analytics accuracy, and SQL constraints.

### Relational SQL
- **3NF Schema (`sql/01_schema.sql`):** 5 normalized tables (`categories`, `products`, `customers`, `orders`, `order_items`) with Primary Keys, Foreign Keys (`ON DELETE RESTRICT` / `CASCADE`), `UNIQUE` constraints, `CHECK` constraints, and targeted B-tree indexes.
- **Seed Dataset (`sql/02_seed_data.sql`):** Multi-month order timeline with varied statuses (`PLACED`, `CONFIRMED`, `SHIPPED`, `DELIVERED`, `CANCELLED`), low/out-of-stock SKUs, and an inactive customer.
- **Analytical Views (`sql/03_views.sql`):**
  - `v_order_summary` — Consolidated order metrics via multi-table `INNER`/`LEFT JOIN`.
  - `v_low_stock_alerts` — Automated replenishment recommendations (`OUT_OF_STOCK` vs `LOW_STOCK`).
  - `v_customer_lifetime_value` — Spend totals, averages, and `DENSE_RANK()` rankings across all customers.
- **Analytics Showcase (`sql/04_analytics_queries.sql`):**
  - CTEs (`WITH`) + Window functions (`SUM(...) OVER ()`, `SUM(...) OVER (ORDER BY ...)`, `DENSE_RANK() OVER (PARTITION BY ...)`)
  - Correlated subqueries (products priced above their category average)
  - `GROUP BY` + `HAVING` aggregations
  - `LEFT JOIN` anti-join pattern (detecting customers without active orders)

---

## Entity Relationship Diagram

```mermaid
erDiagram
    categories ||--o{ products : contains
    customers ||--o{ orders : places
    orders ||--|{ order_items : includes
    products ||--o{ order_items : referenced_by

    categories {
        int category_id PK
        varchar name UK
        varchar description
    }
    products {
        int product_id PK
        varchar sku UK
        varchar name
        int category_id FK
        decimal unit_price
        int stock_qty
        int reorder_level
        boolean is_active
    }
    customers {
        int customer_id PK
        varchar full_name
        varchar email UK
        varchar city
        varchar tier
        timestamp created_at
    }
    orders {
        int order_id PK
        int customer_id FK
        varchar order_status
        decimal total_amount
        timestamp ordered_at
    }
    order_items {
        int order_item_id PK
        int order_id FK
        int product_id FK
        int quantity
        decimal unit_price
        decimal line_total
    }
```

---

## Project Structure

```text
cogni/
├── pom.xml
├── build_and_test.ps1
├── run.bat
├── lib/
│   └── h2-2.3.232.jar              # Embedded ANSI/PostgreSQL-compatible SQL engine
├── sql/
│   ├── 01_schema.sql               # DDL: Tables, Constraints, Foreign Keys, Indexes
│   ├── 02_seed_data.sql            # Initial realistic dataset
│   ├── 03_views.sql                # Reusable SQL analytical & operational views
│   └── 04_analytics_queries.sql    # Standalone CTE, Window Function, Subquery showcase
├── src/
│   ├── main/
│   │   ├── java/com/orderflow/
│   │   │   ├── Main.java
│   │   │   ├── cli/ConsoleApp.java
│   │   │   ├── config/{DatabaseConfig,SchemaRunner}.java
│   │   │   ├── dao/{AnalyticsDao,CustomerDao,OrderDao,ProductDao}.java
│   │   │   ├── dao/jdbc/{JdbcAnalyticsDao,JdbcCustomerDao,JdbcOrderDao,JdbcProductDao}.java
│   │   │   ├── exception/{DataAccessException,EntityNotFoundException,InsufficientStockException}.java
│   │   │   ├── model/...
│   │   │   └── service/{InventoryService,OrderService,ReportService}.java
│   │   └── resources/db.properties
│   └── test/java/com/orderflow/
│       └── OrderFlowTestSuite.java
└── docs/
    └── OrderFlow_Java_SQL_Project_Report.pdf
```

---

## How to Build, Test, and Run

### Prerequisites
- Java 17+ (verified with **JDK 25.0.1 LTS**)
- No external database server required (uses embedded H2 out of the box; configurable for PostgreSQL via `src/main/resources/db.properties` or `ORDERFLOW_DB_URL` / `ORDERFLOW_DB_USER` / `ORDERFLOW_DB_PASSWORD`).

### Run Automated Tests + End-to-End Demo (PowerShell)
```powershell
.\build_and_test.ps1 -RunDemo
```

### Run Interactive Console Application
```bat
run.bat
```
Or pass `--demo` to run the non-interactive showcase:
```bat
run.bat --demo
```

---

## Verified Sample Output

Running `.\build_and_test.ps1 -RunDemo` executes all 9 automated tests followed by the live SQL + Transaction demo:
- **Test Suite:** `9 passed, 0 failed` (Schema idempotency, Streams valuation `$57,483.00`, Order placement, Duplicate-SKU merge, ACID rollback when second item lacks stock, Cancellation stock restoration, SQL analytics accuracy, SQL `CHECK`/`UNIQUE` enforcement, Missing-entity handling).
- **SQL Analytics:** Category revenue & share (`Electronics: 43.91%`, `Office Furniture: 34.12%`, `Software & Cloud: 12.39%`, `Networking: 9.57%`), cumulative monthly revenue (`$5,204.50`), customer lifetime value rankings (`DENSE_RANK`), low-stock alerts, correlated subqueries, and `LEFT JOIN` inactive customer detection.
- **ACID Transactions:** Demonstrates stock deduction on multi-item order placement, full rollback of earlier line-item stock when a subsequent item is out of stock, and atomic inventory restoration upon order cancellation.
