-- =============================================================================
-- OrderFlow - Analytical & Operational SQL Views
-- File: sql/03_views.sql
-- =============================================================================

-- 1. Consolidated Order Summary View (Multi-table JOIN + Aggregation)
CREATE OR REPLACE VIEW v_order_summary AS
SELECT
    o.order_id,
    c.customer_id,
    c.full_name              AS customer_name,
    c.city                   AS customer_city,
    c.tier                   AS customer_tier,
    o.order_status,
    COUNT(oi.order_item_id)  AS distinct_items,
    COALESCE(SUM(oi.quantity), 0) AS total_units,
    o.total_amount,
    o.ordered_at
FROM orders o
INNER JOIN customers c ON o.customer_id = c.customer_id
LEFT JOIN order_items oi ON o.order_id = oi.order_id
GROUP BY
    o.order_id,
    c.customer_id,
    c.full_name,
    c.city,
    c.tier,
    o.order_status,
    o.total_amount,
    o.ordered_at;

-- 2. Low-Stock & Out-of-Stock Inventory Alert View
CREATE OR REPLACE VIEW v_low_stock_alerts AS
SELECT
    p.product_id,
    p.sku,
    p.name AS product_name,
    cat.name AS category_name,
    p.stock_qty,
    p.reorder_level,
    CASE
        WHEN p.stock_qty = 0 THEN 'OUT_OF_STOCK'
        ELSE 'LOW_STOCK'
    END AS alert_status,
    GREATEST((p.reorder_level * 2) - p.stock_qty, 0) AS recommended_restock_qty
FROM products p
INNER JOIN categories cat ON p.category_id = cat.category_id
WHERE p.is_active = TRUE
  AND p.stock_qty <= p.reorder_level;

-- 3. Customer Lifetime Value & Ranking View (LEFT JOIN + Window Function)
CREATE OR REPLACE VIEW v_customer_lifetime_value AS
SELECT
    c.customer_id,
    c.full_name,
    c.email,
    c.city,
    c.tier,
    COUNT(o.order_id) AS completed_or_active_orders,
    COALESCE(SUM(o.total_amount), 0.00) AS lifetime_spend,
    COALESCE(ROUND(AVG(o.total_amount), 2), 0.00) AS avg_order_value,
    DENSE_RANK() OVER (ORDER BY COALESCE(SUM(o.total_amount), 0.00) DESC) AS spend_rank
FROM customers c
LEFT JOIN orders o
    ON c.customer_id = o.customer_id
   AND o.order_status <> 'CANCELLED'
GROUP BY
    c.customer_id,
    c.full_name,
    c.email,
    c.city,
    c.tier;
