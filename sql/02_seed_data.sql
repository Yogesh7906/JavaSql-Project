-- =============================================================================
-- OrderFlow - Initial Seed Dataset
-- File: sql/02_seed_data.sql
-- =============================================================================

-- 1. Categories
INSERT INTO categories (name, description) VALUES
    ('Electronics', 'Laptops, monitors, audio gear, and developer peripherals'),
    ('Office Furniture', 'Ergonomic chairs, standing desks, and workstation accessories'),
    ('Networking', 'Routers, switches, adapters, and enterprise connectivity'),
    ('Software & Cloud', 'IDE licenses, developer toolkits, and cloud storage packs');

-- 2. Products
INSERT INTO products (sku, name, category_id, unit_price, stock_qty, reorder_level, is_active) VALUES
    ('EL-101', 'ProBook 14 Developer Laptop',
        (SELECT category_id FROM categories WHERE name = 'Electronics'), 1299.00, 18, 5, TRUE),
    ('EL-102', 'UltraWide 34-inch QHD Monitor',
        (SELECT category_id FROM categories WHERE name = 'Electronics'), 549.50, 12, 4, TRUE),
    ('EL-103', 'Mechanical Tactile Keyboard',
        (SELECT category_id FROM categories WHERE name = 'Electronics'), 119.00, 4, 8, TRUE),
    ('EL-104', 'Noise-Cancelling Headset',
        (SELECT category_id FROM categories WHERE name = 'Electronics'), 199.00, 25, 6, TRUE),
    ('OF-201', 'ErgoMesh Lumbar Chair',
        (SELECT category_id FROM categories WHERE name = 'Office Furniture'), 389.00, 9, 4, TRUE),
    ('OF-202', 'Dual-Motor Standing Desk',
        (SELECT category_id FROM categories WHERE name = 'Office Furniture'), 649.00, 3, 5, TRUE),
    ('OF-203', 'Aluminum Monitor Arm',
        (SELECT category_id FROM categories WHERE name = 'Office Furniture'), 89.00, 22, 5, TRUE),
    ('NW-301', 'Wi-Fi 6E Mesh Router',
        (SELECT category_id FROM categories WHERE name = 'Networking'), 249.00, 15, 5, TRUE),
    ('NW-302', '8-Port Gigabit Managed Switch',
        (SELECT category_id FROM categories WHERE name = 'Networking'), 139.00, 0, 4, TRUE),
    ('SW-401', 'Java Enterprise IDE Annual License',
        (SELECT category_id FROM categories WHERE name = 'Software & Cloud'), 149.00, 50, 10, TRUE),
    ('SW-402', 'Database Profiler Pro Suite',
        (SELECT category_id FROM categories WHERE name = 'Software & Cloud'), 99.00, 35, 10, TRUE);

-- 3. Customers
INSERT INTO customers (full_name, email, city, tier) VALUES
    ('Aarav Sharma',    'aarav.sharma@example.com',    'Bengaluru', 'GOLD'),
    ('Priya Nair',      'priya.nair@example.com',      'Chennai',   'GOLD'),
    ('Rohan Verma',     'rohan.verma@example.com',     'Pune',      'SILVER'),
    ('Sneha Kulkarni',  'sneha.kulkarni@example.com',  'Hyderabad', 'SILVER'),
    ('Vikram Patel',    'vikram.patel@example.com',    'Mumbai',    'STANDARD'),
    ('Ananya Iyer',     'ananya.iyer@example.com',     'Chennai',   'STANDARD'),
    ('Karthik Reddy',   'karthik.reddy@example.com',   'Hyderabad', 'STANDARD');

-- 4. Orders (realistic multi-month timeline and mixed statuses)
INSERT INTO orders (customer_id, order_status, total_amount, ordered_at) VALUES
    ((SELECT customer_id FROM customers WHERE email = 'aarav.sharma@example.com'),
     'DELIVERED', 1848.50, TIMESTAMP '2026-09-12 10:15:00'),
    ((SELECT customer_id FROM customers WHERE email = 'priya.nair@example.com'),
     'DELIVERED', 1038.00, TIMESTAMP '2026-09-25 14:40:00'),
    ((SELECT customer_id FROM customers WHERE email = 'rohan.verma@example.com'),
     'DELIVERED', 487.00,  TIMESTAMP '2026-10-08 09:30:00'),
    ((SELECT customer_id FROM customers WHERE email = 'aarav.sharma@example.com'),
     'SHIPPED',   497.00,  TIMESTAMP '2026-10-19 16:20:00'),
    ((SELECT customer_id FROM customers WHERE email = 'sneha.kulkarni@example.com'),
     'CONFIRMED', 738.00,  TIMESTAMP '2026-11-04 11:05:00'),
    ((SELECT customer_id FROM customers WHERE email = 'vikram.patel@example.com'),
     'CANCELLED', 1299.00, TIMESTAMP '2026-11-11 18:10:00'),
    ((SELECT customer_id FROM customers WHERE email = 'priya.nair@example.com'),
     'PLACED',    348.00,  TIMESTAMP '2026-12-01 12:45:00'),
    ((SELECT customer_id FROM customers WHERE email = 'ananya.iyer@example.com'),
     'DELIVERED', 248.00,  TIMESTAMP '2026-12-05 15:50:00');
-- Note: Karthik Reddy intentionally has 0 orders to demonstrate LEFT JOIN behavior.

-- 5. Order Items (Order 1: Aarav)
INSERT INTO order_items (order_id, product_id, quantity, unit_price, line_total) VALUES
    (1, (SELECT product_id FROM products WHERE sku = 'EL-101'), 1, 1299.00, 1299.00),
    (1, (SELECT product_id FROM products WHERE sku = 'EL-102'), 1, 549.50,  549.50),

    -- Order 2: Priya
    (2, (SELECT product_id FROM products WHERE sku = 'OF-201'), 1, 389.00,  389.00),
    (2, (SELECT product_id FROM products WHERE sku = 'OF-202'), 1, 649.00,  649.00),

    -- Order 3: Rohan
    (3, (SELECT product_id FROM products WHERE sku = 'EL-103'), 2, 119.00,  238.00),
    (3, (SELECT product_id FROM products WHERE sku = 'NW-301'), 1, 249.00,  249.00),

    -- Order 4: Aarav
    (4, (SELECT product_id FROM products WHERE sku = 'EL-104'), 1, 199.00,  199.00),
    (4, (SELECT product_id FROM products WHERE sku = 'SW-401'), 2, 149.00,  298.00),

    -- Order 5: Sneha
    (5, (SELECT product_id FROM products WHERE sku = 'OF-202'), 1, 649.00,  649.00),
    (5, (SELECT product_id FROM products WHERE sku = 'OF-203'), 1, 89.00,   89.00),

    -- Order 6: Vikram (Cancelled)
    (6, (SELECT product_id FROM products WHERE sku = 'EL-101'), 1, 1299.00, 1299.00),

    -- Order 7: Priya
    (7, (SELECT product_id FROM products WHERE sku = 'NW-301'), 1, 249.00,  249.00),
    (7, (SELECT product_id FROM products WHERE sku = 'SW-402'), 1, 99.00,   99.00),

    -- Order 8: Ananya
    (8, (SELECT product_id FROM products WHERE sku = 'SW-401'), 1, 149.00,  149.00),
    (8, (SELECT product_id FROM products WHERE sku = 'SW-402'), 1, 99.00,   99.00);
