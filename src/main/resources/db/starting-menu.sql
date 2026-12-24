-- FreshBite starting menu for the "prod" profile (staging and live): the menu dishes only, no orders
-- and no customers. StartingMenu runs this once, and only when the menu_item table is empty, so a
-- new database shows the same menu as a local run. After that, staff change prices, stock and
-- visibility on /admin/dishes; a restart never adds the dishes again. Same rows as the dish insert
-- in data.sql (StartingMenuTest keeps the two the same). Plain SQL that runs on MySQL 8.4 and H2.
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
