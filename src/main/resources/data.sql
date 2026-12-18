-- FreshBite sample dishes: FAKE data for local runs on the embedded H2 database only.
-- Not loaded in the "mysql" profile or in tests. Includes one hidden dish (Fatta) and one
-- sold-out dish (Hawawshi). See data-model.md "Sample data".
INSERT INTO menu_item (name, description, category, price, stock, active) VALUES
('Koshari', 'Rice, lentils and pasta with spicy tomato sauce and crispy onions.', 'MAINS', 65.00, 30, TRUE),
('Molokhia with Rice', 'Green jute-leaf stew with garlic and coriander, served with rice.', 'MAINS', 55.00, 12, TRUE),
('Fatta', 'Rice and toasted bread with garlic vinegar sauce and beef.', 'MAINS', 70.00, 8, FALSE),
('Hawawshi', 'Baked bread stuffed with spiced minced beef.', 'SANDWICHES', 35.00, 0, TRUE),
('Taameya Sandwich', 'Fava-bean falafel in bread with salad and tahini.', 'SANDWICHES', 15.00, 40, TRUE),
('Basbousa', 'Semolina cake soaked in syrup.', 'DESSERTS', 30.00, 20, TRUE),
('Om Ali', 'Warm bread pudding with milk, nuts and raisins.', 'DESSERTS', 35.00, 5, TRUE),
('Karkadeh', 'Chilled hibiscus drink.', 'DRINKS', 12.00, 50, TRUE),
('Sugarcane Juice', 'Freshly pressed sugarcane juice.', 'DRINKS', 15.00, 25, TRUE);
