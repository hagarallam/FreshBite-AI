-- FreshBite sample dishes: FAKE data for local runs on the embedded H2 database only.
-- Not loaded in the "mysql" profile or in tests. Includes one hidden dish (Fatta) and one
-- sold-out dish (Hawawshi): 28 dishes, 27 visible. Each has a photo in static/images/dishes/.
-- See specs/006-menu-search-and-login-checkout/data-model.md "Sample dishes".
INSERT INTO menu_item (name, description, category, price, stock, active, portion) VALUES
('Koshari', 'Rice, lentils and pasta with spicy tomato sauce and crispy onions.', 'MAINS', 65.00, 30, TRUE, 'PLATE'),
('Molokhia with Rice', 'Green jute-leaf stew with garlic and coriander, served with rice.', 'MAINS', 55.00, 12, TRUE, 'PLATE'),
('Fatta', 'Rice and toasted bread with garlic vinegar sauce and beef.', 'MAINS', 70.00, 8, FALSE, 'PLATE'),
('Mahshi', 'Vine leaves, peppers and courgettes stuffed with herbed rice.', 'MAINS', 60.00, 15, TRUE, 'PLATE'),
('Macarona Bechamel', 'Baked pasta with spiced minced beef and creamy bechamel.', 'MAINS', 55.00, 18, TRUE, 'PLATE'),
('Kofta with Rice', 'Grilled minced-beef kofta with rice, tahini and salad.', 'MAINS', 70.00, 14, TRUE, 'PLATE'),
('Chicken Shawarma Plate', 'Sliced chicken shawarma with rice, garlic sauce and pickles.', 'MAINS', 65.00, 20, TRUE, 'PLATE'),
('Hawawshi', 'Baked bread stuffed with spiced minced beef.', 'SANDWICHES', 35.00, 0, TRUE, 'SANDWICH'),
('Taameya Sandwich', 'Fava-bean falafel in bread with salad and tahini.', 'SANDWICHES', 15.00, 40, TRUE, 'SANDWICH'),
('Ful Medames Sandwich', 'Slow-cooked fava beans with olive oil, cumin and lemon in baladi bread.', 'SANDWICHES', 12.00, 40, TRUE, 'SANDWICH'),
('Kebda Eskandarani', 'Alexandria-style liver with garlic, chilli and green pepper.', 'SANDWICHES', 20.00, 25, TRUE, 'SANDWICH'),
('Shawarma Sandwich', 'Chicken shawarma with garlic sauce and pickles, rolled in bread.', 'SANDWICHES', 25.00, 30, TRUE, 'SANDWICH'),
('Sogo'' Sandwich', 'Spiced beef sausage with peppers and tomato.', 'SANDWICHES', 20.00, 25, TRUE, 'SANDWICH'),
('Basterma with Egg Sandwich', 'Cured spiced beef fried with egg, in soft bread.', 'SANDWICHES', 22.00, 20, TRUE, 'SANDWICH'),
('Basbousa', 'Semolina cake soaked in syrup.', 'DESSERTS', 30.00, 20, TRUE, 'PIECE'),
('Om Ali', 'Warm bread pudding with milk, nuts and raisins.', 'DESSERTS', 35.00, 5, TRUE, 'BOWL'),
('Roz bel Laban', 'Creamy rice pudding with a touch of cinnamon.', 'DESSERTS', 20.00, 25, TRUE, 'BOWL'),
('Konafa', 'Crisp shredded pastry with cream filling and syrup.', 'DESSERTS', 35.00, 15, TRUE, 'PIECE'),
('Qatayef', 'Folded pancakes filled with nuts, fried and dipped in syrup.', 'DESSERTS', 30.00, 15, TRUE, 'PLATE'),
('Zalabya', 'Small golden dough balls with syrup.', 'DESSERTS', 25.00, 20, TRUE, 'PLATE'),
('Mahalabiya', 'Chilled milk pudding with rose water and pistachios.', 'DESSERTS', 20.00, 20, TRUE, 'BOWL'),
('Karkadeh', 'Chilled hibiscus drink.', 'DRINKS', 12.00, 50, TRUE, 'GLASS'),
('Sugarcane Juice', 'Freshly pressed sugarcane juice.', 'DRINKS', 15.00, 25, TRUE, 'GLASS'),
('Tamr Hindi', 'Sweet and sour tamarind drink, served cold.', 'DRINKS', 12.00, 40, TRUE, 'GLASS'),
('Lemon Mint Juice', 'Fresh lemon juice blended with mint and ice.', 'DRINKS', 15.00, 30, TRUE, 'GLASS'),
('Mango Juice', 'Thick fresh mango juice.', 'DRINKS', 18.00, 30, TRUE, 'GLASS'),
('Mint Tea', 'Hot black tea with fresh mint.', 'DRINKS', 10.00, 50, TRUE, 'GLASS'),
('Sahlab', 'Warm milk drink with coconut, nuts and cinnamon.', 'DRINKS', 18.00, 20, TRUE, 'GLASS');

-- FreshBite sample ORDERS (F8 sales reports): FAKE data for local runs on the embedded H2 database only.
-- 28 orders over the last 10 days, placed relative to the current time (stored in UTC, as the
-- application stores times; built from the epoch so the machine's time zone never shifts it), so the default report
-- (today and the 6 days before) always shows sales. They cover every counted status, a cancelled cash
-- order, a cancelled card order paid after cancelling, a cancelled unpaid card order, the sold-out
-- (Hawawshi) and hidden (Fatta) dishes, and one Koshari line at the older price 60.00 (R-5).
-- No order waits for payment: the every-minute job would cancel it and change stock. Stock is not changed.
-- Fixed, obviously fake order links; real orders always get a random one (R-8).
-- See specs/005-sales-reports/research.md R8.
INSERT INTO customer_order (public_id, customer_name, mobile, address, status, payment_method, paid, stripe_session_id, total, created_at) VALUES
('00000000-0000-4000-8000-000000000001', 'Sample Customer 1', '+971500000001', 'Sample address 1, Dubai', 'OUT_FOR_DELIVERY', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -1, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000002', 'Sample Customer 2', '+971500000002', 'Sample address 2, Dubai', 'NEW', 'CARD', TRUE, 'sim_sample_02', 0.00, DATEADD('HOUR', -2, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000003', 'Sample Customer 3', '+971500000003', 'Sample address 3, Dubai', 'PREPARING', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -3, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000004', 'Sample Customer 4', '+971500000004', 'Sample address 4, Dubai', 'NEW', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -4, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000005', 'Sample Customer 5', '+971500000005', 'Sample address 5, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -20, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000006', 'Sample Customer 6', '+971500000006', 'Sample address 6, Dubai', 'DELIVERED', 'CARD', TRUE, 'sim_sample_06', 0.00, DATEADD('HOUR', -22, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000007', 'Sample Customer 7', '+971500000007', 'Sample address 7, Dubai', 'CANCELLED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -26, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000008', 'Sample Customer 8', '+971500000008', 'Sample address 8, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -30, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000009', 'Sample Customer 9', '+971500000009', 'Sample address 9, Dubai', 'DELIVERED', 'CARD', TRUE, 'sim_sample_09', 0.00, DATEADD('HOUR', -44, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000010', 'Sample Customer 10', '+971500000010', 'Sample address 10, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -50, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000011', 'Sample Customer 11', '+971500000011', 'Sample address 11, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -68, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000012', 'Sample Customer 12', '+971500000012', 'Sample address 12, Dubai', 'CANCELLED', 'CARD', TRUE, 'sim_sample_12', 0.00, DATEADD('HOUR', -70, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000013', 'Sample Customer 13', '+971500000013', 'Sample address 13, Dubai', 'DELIVERED', 'CARD', TRUE, 'sim_sample_13', 0.00, DATEADD('HOUR', -75, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000014', 'Sample Customer 14', '+971500000014', 'Sample address 14, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -92, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000015', 'Sample Customer 15', '+971500000015', 'Sample address 15, Dubai', 'CANCELLED', 'CARD', FALSE, 'sim_sample_15', 0.00, DATEADD('HOUR', -98, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000016', 'Sample Customer 16', '+971500000016', 'Sample address 16, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -116, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000017', 'Sample Customer 17', '+971500000017', 'Sample address 17, Dubai', 'DELIVERED', 'CARD', TRUE, 'sim_sample_17', 0.00, DATEADD('HOUR', -120, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000018', 'Sample Customer 18', '+971500000018', 'Sample address 18, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -140, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000019', 'Sample Customer 19', '+971500000019', 'Sample address 19, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -146, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000020', 'Sample Customer 20', '+971500000020', 'Sample address 20, Dubai', 'DELIVERED', 'CARD', TRUE, 'sim_sample_20', 0.00, DATEADD('HOUR', -164, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000021', 'Sample Customer 21', '+971500000021', 'Sample address 21, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -170, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000022', 'Sample Customer 22', '+971500000022', 'Sample address 22, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -188, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000023', 'Sample Customer 23', '+971500000023', 'Sample address 23, Dubai', 'DELIVERED', 'CARD', TRUE, 'sim_sample_23', 0.00, DATEADD('HOUR', -194, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000024', 'Sample Customer 24', '+971500000024', 'Sample address 24, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -212, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000025', 'Sample Customer 25', '+971500000025', 'Sample address 25, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -218, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000026', 'Sample Customer 26', '+971500000026', 'Sample address 26, Dubai', 'DELIVERED', 'CARD', TRUE, 'sim_sample_26', 0.00, DATEADD('HOUR', -230, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000027', 'Sample Customer 27', '+971500000027', 'Sample address 27, Dubai', 'DELIVERED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -236, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00'))),
('00000000-0000-4000-8000-000000000028', 'Sample Customer 28', '+971500000028', 'Sample address 28, Dubai', 'CANCELLED', 'CASH', FALSE, NULL, 0.00, DATEADD('HOUR', -238, DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00')));

INSERT INTO order_line (order_id, menu_item_id, item_name, unit_price, quantity) VALUES
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000001'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000001'), (SELECT id FROM menu_item WHERE name = 'Karkadeh'), 'Karkadeh', 12.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000002'), (SELECT id FROM menu_item WHERE name = 'Molokhia with Rice'), 'Molokhia with Rice', 55.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000002'), (SELECT id FROM menu_item WHERE name = 'Basbousa'), 'Basbousa', 30.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000003'), (SELECT id FROM menu_item WHERE name = 'Taameya Sandwich'), 'Taameya Sandwich', 15.00, 3),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000003'), (SELECT id FROM menu_item WHERE name = 'Sugarcane Juice'), 'Sugarcane Juice', 15.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000004'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000005'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000005'), (SELECT id FROM menu_item WHERE name = 'Om Ali'), 'Om Ali', 35.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000006'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 3),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000007'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000008'), (SELECT id FROM menu_item WHERE name = 'Hawawshi'), 'Hawawshi', 35.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000008'), (SELECT id FROM menu_item WHERE name = 'Karkadeh'), 'Karkadeh', 12.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000009'), (SELECT id FROM menu_item WHERE name = 'Fatta'), 'Fatta', 70.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000009'), (SELECT id FROM menu_item WHERE name = 'Basbousa'), 'Basbousa', 30.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000010'), (SELECT id FROM menu_item WHERE name = 'Taameya Sandwich'), 'Taameya Sandwich', 15.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000010'), (SELECT id FROM menu_item WHERE name = 'Karkadeh'), 'Karkadeh', 12.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000011'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000011'), (SELECT id FROM menu_item WHERE name = 'Sugarcane Juice'), 'Sugarcane Juice', 15.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000012'), (SELECT id FROM menu_item WHERE name = 'Molokhia with Rice'), 'Molokhia with Rice', 55.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000013'), (SELECT id FROM menu_item WHERE name = 'Om Ali'), 'Om Ali', 35.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000014'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000014'), (SELECT id FROM menu_item WHERE name = 'Basbousa'), 'Basbousa', 30.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000015'), (SELECT id FROM menu_item WHERE name = 'Fatta'), 'Fatta', 70.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000016'), (SELECT id FROM menu_item WHERE name = 'Hawawshi'), 'Hawawshi', 35.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000016'), (SELECT id FROM menu_item WHERE name = 'Taameya Sandwich'), 'Taameya Sandwich', 15.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000017'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000017'), (SELECT id FROM menu_item WHERE name = 'Karkadeh'), 'Karkadeh', 12.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000018'), (SELECT id FROM menu_item WHERE name = 'Molokhia with Rice'), 'Molokhia with Rice', 55.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000018'), (SELECT id FROM menu_item WHERE name = 'Sugarcane Juice'), 'Sugarcane Juice', 15.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000019'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 60.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000020'), (SELECT id FROM menu_item WHERE name = 'Basbousa'), 'Basbousa', 30.00, 3),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000021'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000021'), (SELECT id FROM menu_item WHERE name = 'Om Ali'), 'Om Ali', 35.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000022'), (SELECT id FROM menu_item WHERE name = 'Taameya Sandwich'), 'Taameya Sandwich', 15.00, 4),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000023'), (SELECT id FROM menu_item WHERE name = 'Fatta'), 'Fatta', 70.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000024'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000024'), (SELECT id FROM menu_item WHERE name = 'Karkadeh'), 'Karkadeh', 12.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000025'), (SELECT id FROM menu_item WHERE name = 'Hawawshi'), 'Hawawshi', 35.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000025'), (SELECT id FROM menu_item WHERE name = 'Sugarcane Juice'), 'Sugarcane Juice', 15.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000026'), (SELECT id FROM menu_item WHERE name = 'Molokhia with Rice'), 'Molokhia with Rice', 55.00, 2),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000026'), (SELECT id FROM menu_item WHERE name = 'Basbousa'), 'Basbousa', 30.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000027'), (SELECT id FROM menu_item WHERE name = 'Koshari'), 'Koshari', 65.00, 1),
((SELECT id FROM customer_order WHERE public_id = '00000000-0000-4000-8000-000000000028'), (SELECT id FROM menu_item WHERE name = 'Om Ali'), 'Om Ali', 35.00, 1);

-- Totals from the copied lines, and order numbers from the ids, as the application does.
UPDATE customer_order o SET total = (SELECT SUM(l.unit_price * l.quantity) FROM order_line l WHERE l.order_id = o.id) WHERE o.public_id LIKE '00000000-0000-4000-8000-%';
UPDATE customer_order SET order_number = 'FB-' || LPAD(CAST(id AS VARCHAR), 4, '0') WHERE order_number IS NULL;
