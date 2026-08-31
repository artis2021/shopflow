-- Seed a small catalog so the API is useful immediately after startup.
-- Prices are in cents: 129900 = 1299.00 units of currency.

INSERT INTO products (sku, name, price_cents, stock, version) VALUES
    ('SKU-LAPTOP-13',  '13-inch Laptop',       129900, 25, 0),
    ('SKU-HEADPHONES', 'Noise-Cancel Headphones', 24900, 100, 0),
    ('SKU-KEYBOARD',   'Mechanical Keyboard',    8900, 50, 0),
    ('SKU-MOUSE',      'Wireless Mouse',         3900, 200, 0),
    ('SKU-MONITOR-27', '27-inch 4K Monitor',    39900, 15, 0);
