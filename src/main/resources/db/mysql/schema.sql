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

-- Feature 006 (specs/006-menu-search-and-login-checkout/research.md R8): the portion column.
-- Upgrade an existing database (run once, before starting this version):
-- ALTER TABLE menu_item ADD COLUMN portion VARCHAR(10) NOT NULL DEFAULT 'PLATE',
--     ADD CONSTRAINT chk_menu_item_portion CHECK (portion IN ('PLATE', 'SANDWICH', 'PIECE', 'GLASS', 'BOWL'));
-- Roll back (REL-3, only together with the previous release):
-- ALTER TABLE menu_item DROP CHECK chk_menu_item_portion, DROP COLUMN portion;

-- Customer accounts (F6). Matches specs/004-customer-accounts/data-model.md "MySQL schema additions".
-- Created before customer_order, which refers to it.
CREATE TABLE IF NOT EXISTS customer (
    id                        BIGINT        NOT NULL AUTO_INCREMENT,
    name                      VARCHAR(80)   NOT NULL,
    email                     VARCHAR(254)  NOT NULL,
    mobile                    VARCHAR(13)   NOT NULL,
    default_address           VARCHAR(300)  NULL,
    password_hash             VARCHAR(60)   NOT NULL,
    failed_attempts           INT           NOT NULL DEFAULT 0,
    locked_until              DATETIME(6)   NULL,
    must_choose_new_password  BOOLEAN       NOT NULL DEFAULT FALSE,
    temp_password_expires_at  DATETIME(6)   NULL,
    created_at                DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_customer_email UNIQUE (email),
    CONSTRAINT ck_customer_failed CHECK (failed_attempts BETWEEN 0 AND 4)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Orders (F3, F4). Matches specs/002-checkout-and-payment/data-model.md "MySQL schema additions".
-- customer_id is empty for guest orders and links to the customer for orders placed while logged in (F6, F7).
CREATE TABLE IF NOT EXISTS customer_order (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    public_id         CHAR(36)      NOT NULL,
    order_number      VARCHAR(12)   NULL,
    customer_id       BIGINT        NULL,
    customer_name     VARCHAR(80)   NOT NULL,
    mobile            VARCHAR(13)   NOT NULL,
    address           VARCHAR(300)  NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    payment_method    VARCHAR(10)   NOT NULL,
    paid              BOOLEAN       NOT NULL DEFAULT FALSE,
    stripe_session_id VARCHAR(255)  NULL,
    total             DECIMAL(9, 2) NOT NULL,
    created_at        DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_order_public_id UNIQUE (public_id),
    CONSTRAINT uq_order_number UNIQUE (order_number),
    CONSTRAINT uq_order_session UNIQUE (stripe_session_id),
    CONSTRAINT ck_order_status CHECK (status IN ('AWAITING_PAYMENT', 'NEW', 'PREPARING',
                                                 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED')),
    CONSTRAINT ck_order_payment CHECK (payment_method IN ('CASH', 'CARD')),
    CONSTRAINT ck_order_total CHECK (total >= 0),
    INDEX ix_order_status_created (status, created_at),
    -- The customer link and "My orders", newest first (F6, F7). For a database made before F6, see
    -- the one-off statements after this table.
    CONSTRAINT fk_order_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
    INDEX ix_order_customer (customer_id, created_at, id),
    -- The staff order list, newest first (F5). For a database made before F5, run once:
    -- CREATE INDEX ix_order_created ON customer_order (created_at, id);
    INDEX ix_order_created (created_at, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- For a database made before F6, run once (after creating the customer table above):
-- ALTER TABLE customer_order ADD CONSTRAINT fk_order_customer FOREIGN KEY (customer_id) REFERENCES customer (id);
-- CREATE INDEX ix_order_customer ON customer_order (customer_id, created_at, id);

CREATE TABLE IF NOT EXISTS order_line (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    order_id     BIGINT        NOT NULL,
    menu_item_id BIGINT        NOT NULL,
    item_name    VARCHAR(80)   NOT NULL,
    unit_price   DECIMAL(7, 2) NOT NULL,
    quantity     INT           NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_line_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT fk_line_item FOREIGN KEY (menu_item_id) REFERENCES menu_item (id),
    CONSTRAINT ck_line_qty CHECK (quantity BETWEEN 1 AND 20),
    CONSTRAINT ck_line_price CHECK (unit_price > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
