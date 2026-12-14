-- =============================================================================
-- OrderFlow - Standalone SQL Analytics Showcase
-- File: sql/04_analytics_queries.sql
-- Demonstrates: CTEs, Window Functions, Subqueries, Multi-Table JOINs,
--               GROUP BY / HAVING, CASE Expressions, and Views
-- =============================================================================

-- Q1. Category Revenue Breakdown & % Share of Total Revenue (CTE + Window Function)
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
ORDER BY gross_revenue DESC;

-- Q2. Top-Selling Products Ranked Within Each Category (CTE + DENSE_RANK OVER PARTITION)
WITH active_order_lines AS (
    SELECT
        oi.product_id,
        oi.quantity,
        oi.line_total
    FROM order_items oi
    INNER JOIN orders o ON oi.order_id = o.order_id
    WHERE o.order_status <> 'CANCELLED'
),
product_sales AS (
    SELECT
        cat.name AS category_name,
        p.sku,
        p.name AS product_name,
        COALESCE(SUM(aol.quantity), 0) AS total_units_sold,
        COALESCE(SUM(aol.line_total), 0.00) AS total_revenue
    FROM products p
    INNER JOIN categories cat ON p.category_id = cat.category_id
    LEFT JOIN active_order_lines aol ON p.product_id = aol.product_id
    GROUP BY cat.name, p.sku, p.name
),
ranked_products AS (
    SELECT
        category_name,
        sku,
        product_name,
        total_units_sold,
        total_revenue,
        DENSE_RANK() OVER (
            PARTITION BY category_name
            ORDER BY total_revenue DESC, total_units_sold DESC
        ) AS category_rank
    FROM product_sales
)
SELECT
    category_name,
    category_rank,
    sku,
    product_name,
    total_units_sold,
    total_revenue
FROM ranked_products
WHERE category_rank <= 2
ORDER BY category_name, category_rank;

-- Q3. Monthly Revenue & Cumulative Running Total (CTE + Window SUM OVER ORDER BY)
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
ORDER BY order_month;

-- Q4. Products Priced Above Their Own Category Average (Correlated Subquery)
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
ORDER BY p.unit_price DESC;

-- Q5. High-Value Cities with Revenue Above 500 (GROUP BY + HAVING)
SELECT
    c.city,
    COUNT(DISTINCT c.customer_id) AS customer_count,
    COUNT(o.order_id) AS active_orders,
    SUM(o.total_amount) AS city_revenue,
    ROUND(AVG(o.total_amount), 2) AS avg_order_value
FROM customers c
INNER JOIN orders o ON c.customer_id = o.customer_id
WHERE o.order_status <> 'CANCELLED'
GROUP BY c.city
HAVING SUM(o.total_amount) >= 500.00
ORDER BY city_revenue DESC;

-- Q6. Inactive Customers With Zero Non-Cancelled Orders (LEFT JOIN Anti-Join Pattern)
SELECT
    c.customer_id,
    c.full_name,
    c.email,
    c.city,
    c.tier
FROM customers c
LEFT JOIN orders o
    ON c.customer_id = o.customer_id
   AND o.order_status <> 'CANCELLED'
WHERE o.order_id IS NULL;

-- Q7. Read Directly From Pre-Built Analytical Views
SELECT * FROM v_customer_lifetime_value ORDER BY spend_rank;
SELECT * FROM v_low_stock_alerts ORDER BY stock_qty ASC;
SELECT * FROM v_order_summary ORDER BY ordered_at DESC;
