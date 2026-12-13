-- ============================================================================
-- Smart Inventory Demand Predictor (CA-4 JDBC + MySQL 8)
-- Optional sample data script using INSERT IGNORE (safe to re-run).
-- Uses CURDATE() offsets so sample sales always fall inside the 30-day window.
-- ============================================================================

USE smart_inventory_db;

INSERT IGNORE INTO products
    (product_id, product_name, category, current_stock, min_stock, unit_price, supplier_name)
VALUES
    ('PRD-001', 'Basmati Rice, 5kg',              'Grains',      8,  10, 540.00, 'Shree Agro Traders'),
    ('PRD-002', 'Whole Wheat Flour 10kg',         'Grains',      0,   8, 420.00, 'Shree Agro Traders'),
    ('PRD-003', 'Toned Milk 1L',                  'Dairy',      18,  12,  62.00, 'FreshDairy Co'),
    ('PRD-004', 'Sunflower Cooking Oil 1L',       'Oils',       24,  10, 145.50, 'Golden Drop Mills'),
    ('PRD-005', 'Assam Tea Powder 500g',          'Beverages',  45,  10, 230.00, 'Valley Leaf Supply'),
    ('PRD-006', 'Refined Sugar 1kg',              'Staples',    12,  15,  48.00, 'SweetHarvest Dist'),
    ('PRD-007', 'Stainless Steel Thermos',        'Homeware',   14,   5, 650.00, 'Metro Home Goods'),
    ('PRD-008', 'AA Alkaline Batteries (4-Pack)', 'Electronics', 6,   8,  95.00, 'PowerCell Distributors');

INSERT IGNORE INTO sales (sale_id, product_id, quantity_sold, sale_date)
VALUES
    ('SAL-0001', 'PRD-001', 20, DATE_SUB(CURDATE(), INTERVAL 20 DAY)),
    ('SAL-0002', 'PRD-001', 25, DATE_SUB(CURDATE(), INTERVAL 10 DAY)),
    ('SAL-0003', 'PRD-001', 15, DATE_SUB(CURDATE(), INTERVAL 2 DAY)),
    ('SAL-0004', 'PRD-002', 18, DATE_SUB(CURDATE(), INTERVAL 17 DAY)),
    ('SAL-0005', 'PRD-002', 12, DATE_SUB(CURDATE(), INTERVAL 6 DAY)),
    ('SAL-0006', 'PRD-003', 40, DATE_SUB(CURDATE(), INTERVAL 18 DAY)),
    ('SAL-0007', 'PRD-003', 50, DATE_SUB(CURDATE(), INTERVAL 8 DAY)),
    ('SAL-0008', 'PRD-003', 30, DATE_SUB(CURDATE(), INTERVAL 1 DAY)),
    ('SAL-0009', 'PRD-004', 35, DATE_SUB(CURDATE(), INTERVAL 16 DAY)),
    ('SAL-0010', 'PRD-004', 25, DATE_SUB(CURDATE(), INTERVAL 4 DAY)),
    ('SAL-0011', 'PRD-005', 15, DATE_SUB(CURDATE(), INTERVAL 14 DAY)),
    ('SAL-0012', 'PRD-005', 15, DATE_SUB(CURDATE(), INTERVAL 3 DAY)),
    ('SAL-0013', 'PRD-006', 20, DATE_SUB(CURDATE(), INTERVAL 12 DAY)),
    ('SAL-0014', 'PRD-006', 10, DATE_SUB(CURDATE(), INTERVAL 1 DAY)),
    ('SAL-0015', 'PRD-008', 30, DATE_SUB(CURDATE(), INTERVAL 7 DAY));
