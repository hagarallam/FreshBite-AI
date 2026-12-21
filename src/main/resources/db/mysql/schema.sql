-- FreshBite MySQL 8.4 schema for the "mysql" profile. Apply by hand before the first run;
-- the application only validates it (spring.jpa.hibernate.ddl-auto=validate).
-- Matches data-model.md "menu_item".
CREATE TABLE IF NOT EXISTS menu_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    name        VARCHAR(80)   NOT NULL,
    description VARCHAR(300)  NOT NULL,
    category    VARCHAR(20)   NOT NULL,
    price       DECIMAL(7, 2) NOT NULL,
    stock       INT           NOT NULL,
    active      BOOLEAN       NOT NULL,
    portion     VARCHAR(10)   NOT NULL DEFAULT 'PLATE',
    PRIMARY KEY (id),
    INDEX idx_menu_item_active (active),
    CONSTRAINT chk_menu_item_category CHECK (category IN ('MAINS', 'SANDWICHES', 'DESSERTS', 'DRINKS')),
    CONSTRAINT chk_menu_item_price CHECK (price >= 0.01 AND price <= 10000.00),
    CONSTRAINT chk_menu_item_stock CHECK (stock BETWEEN 0 AND 10000),
    CONSTRAINT chk_menu_item_portion CHECK (portion IN ('PLATE', 'SANDWICH', 'PIECE', 'GLASS', 'BOWL'))
);

-- The portion column (shown on the dish card, F1).
-- Upgrade an existing database (run once, before starting this version):
-- ALTER TABLE menu_item ADD COLUMN portion VARCHAR(10) NOT NULL DEFAULT 'PLATE',
--     ADD CONSTRAINT chk_menu_item_portion CHECK (portion IN ('PLATE', 'SANDWICH', 'PIECE', 'GLASS', 'BOWL'));
-- Roll back (REL-3, only together with the previous release):
-- ALTER TABLE menu_item DROP CHECK chk_menu_item_portion, DROP COLUMN portion;
