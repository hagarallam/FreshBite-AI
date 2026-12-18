# Data Model: Checkout and Card Payment (F3, F4)

**Date**: 2026-12-18 | **Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md)

This feature adds two tables, `customer_order` and `order_line` (REQUIREMENTS section 7). It also
changes `menu_item.stock` when orders are placed and cancelled. `menu_item` itself does not
change (see `specs/001-menu-and-cart/data-model.md`).

## Entity: CustomerOrder (`customer_order`)

| Field (Java) | Column | Type (MySQL) | Rules |
|---|---|---|---|
| `id` | `id` | `BIGINT AUTO_INCREMENT` PK | database identity |
| `publicId` | `public_id` | `CHAR(36)` NOT NULL, UNIQUE | `UUID.randomUUID()` set before the first save. The only way to open the order (R-8, FR-016). Never changes. |
| `orderNumber` | `order_number` | `VARCHAR(12)`, UNIQUE | `FB-%04d` of `id` (`FB-0007`, `FB-10000`). Set in the same transaction right after the first save (research R6). Never null once committed. |
| `customerId` | `customer_id` | `BIGINT` NULL | Always null in this feature (guest orders). F6 adds the foreign key to `customer`. |
| `customerName` | `customer_name` | `VARCHAR(80)` NOT NULL | Stripped, 2-80 characters, letters of any alphabet plus space `.` `'` `’` `-`, at least 2 letters (FR-005) |
| `mobile` | `mobile` | `VARCHAR(13)` NOT NULL | Always the international form `+9715X` + 7 digits (FR-006). Example: `+971501234567`. |
| `address` | `address` | `VARCHAR(300)` NOT NULL | Stripped, 5-300 characters (FR-007). Never logged (PRI-3). |
| `status` | `status` | `VARCHAR(20)` NOT NULL | `OrderStatus` enum stored as a string (see below) |
| `paymentMethod` | `payment_method` | `VARCHAR(10)` NOT NULL | `CASH` or `CARD` |
| `paid` | `paid` | `BOOLEAN` NOT NULL DEFAULT false | true only after the server confirms with the provider (R-6, FR-024) |
| `stripeSessionId` | `stripe_session_id` | `VARCHAR(255)` NULL, UNIQUE | Card orders only: Stripe `cs_…` id, or `sim_…` for the practice page. Kept after cancellation so staff can refund (FR-031). |
| `total` | `total` | `DECIMAL(9,2)` NOT NULL | Sum of the lines' `unitPrice × quantity`, scale 2, calculated by the server (R-1, FR-013) |
| `createdAt` | `created_at` | `DATETIME(6)` NOT NULL, stored in UTC | An `Instant`, shown in Asia/Dubai (R-7, research R13) |
| `lines` | (from `order_line`) | one-to-many, cascade ALL, ordered by `order_line.id` | at least 1 line |

**Indexes**: unique `public_id`, unique `order_number`, unique `stripe_session_id`, and
`(status, created_at)` for the 30-minute job (research R10).

**Invariants** (checked in `OrderService` and asserted in tests):

- `total == Σ line.unitPrice × line.quantity` (SC-007).
- `paymentMethod = CASH` ⇒ `status` starts at `NEW`, `paid = false`, `stripeSessionId = null`
  (FR-018).
- `paymentMethod = CARD` ⇒ `status` starts at `AWAITING_PAYMENT`, `paid = false`, and
  `stripeSessionId` is set in the same transaction (FR-021).
- `paid = true` ⇒ `paymentMethod = CARD`. A cash order is never marked paid by this feature;
  paying in cash at the door is outside the website.
- `status = CANCELLED` and `paid = true` ⇒ a payment arrived after cancellation and must be
  refunded by hand (FR-031). This is a state for staff to see; it never comes from a direct
  transition.

## Entity: OrderLine (`order_line`)

| Field (Java) | Column | Type (MySQL) | Rules |
|---|---|---|---|
| `id` | `id` | `BIGINT AUTO_INCREMENT` PK | |
| `order` | `order_id` | `BIGINT` NOT NULL, FK → `customer_order(id)` | |
| `menuItemId` | `menu_item_id` | `BIGINT` NOT NULL, FK → `menu_item(id)` | the dish it came from (dishes are hidden, never deleted, in v1) |
| `itemName` | `item_name` | `VARCHAR(80)` NOT NULL | **copy** of `menu_item.name` when ordered (R-5, FR-014) |
| `unitPrice` | `unit_price` | `DECIMAL(7,2)` NOT NULL | **copy** of `menu_item.price` when ordered, read from the locked row (R-1, R-5) |
| `quantity` | `quantity` | `INT` NOT NULL, CHECK 1-20 | from the session cart, checked again against the locked stock |
| (derived) `lineTotal()` | n/a | `BigDecimal` | `unitPrice × quantity`, scale 2 |

## Enum: OrderStatus

| Code (stored) | Customer label (FR-019a) | Used in this feature |
|---|---|---|
| `AWAITING_PAYMENT` | Waiting for payment | start of a card order |
| `NEW` | Received | start of a cash order; card order after it is confirmed paid |
| `PREPARING` | Being prepared | label only (F5 moves orders here) |
| `OUT_FOR_DELIVERY` | On the way | label only (F5) |
| `DELIVERED` | Delivered | label only (F5) |
| `CANCELLED` | Cancelled | failed, cancelled or expired card payment |

Customer pages show the label and never the code. Staff pages (F5) show the code in coloured
pills (UI-10).

### State transitions made by this feature

```text
(cash placed) ───────────────────────────────▶ NEW            paid=false
(card placed) ──▶ AWAITING_PAYMENT ──paid───▶ NEW            paid=true   (return or webhook, provider says PAID)
                         │
                         └──failed/cancelled/30 min──▶ CANCELLED  paid=false, stock returned (R-4)

CANCELLED ──provider later says PAID──▶ CANCELLED  paid=true (refund by hand, FR-031; never reopened)
NEW (paid) ──provider says PAID again──▶ NEW (no change, FR-027)
```

Every other change from this feature's code paths is refused. In code, `markPaid` and `cancel`
first check the current status and do nothing when the order is already in the target state.
Staff transitions (NEW → PREPARING …, and cancelling NEW/PREPARING/OUT_FOR_DELIVERY) are F5.

## Enum: PaymentMethod

| Code | Shown as |
|---|---|
| `CASH` | Cash on delivery |
| `CARD` | Card |

## Changes to `menu_item.stock` (from F1)

- **Place order** (cash or card): for each line, `stock -= quantity`, on the row locked with
  `PESSIMISTIC_WRITE` in id order (research R3). It never goes below 0, because the check runs on
  the locked value first.
- **Cancel** (failed, cancelled or expired card order): for each line, `stock += quantity`,
  capped at the 10,000 maximum (R-4). This also runs for a dish that was hidden in the meantime:
  the portions exist even if the dish is not shown.

## Session data (not in the database)

| Session attribute | Owner | Content | Lifetime |
|---|---|---|---|
| `cart` | 001 `Cart` | dish id → quantity | session (30 min idle) |
| `checkoutTokens` | `CheckoutController` | issued one-time tokens → placed order `publicId` (or empty if not used yet); keeps the last 5 | session |
| `pendingCardOrder` | `PaymentController` | `publicId` of this session's card order still waiting for payment | until paid, cancelled or expired |

`Cart` gains no public setters. `CartService` gets two public methods, so the rules stay in a
service:

- `empty(cart)`: called after the commit (research R4).
- `refill(cart, Map<dishId, quantity>)` (FR-030): a returned quantity **replaces** a smaller one
  already in the cart and never adds to it, and it is capped at 20. Lines are then shown with the
  usual 001 FR-023 marks.

## Form object: CheckoutForm (request only, never stored as is)

| Field | Source | Notes |
|---|---|---|
| `name` | text input | kept as typed for redisplay; stored stripped |
| `mobile` | `type="tel"` input | kept as typed; stored as `+9715…` |
| `address` | textarea | kept as typed; stored stripped |
| `paymentMethod` | radio `CASH`/`CARD` | anything else gives a 400 (research R8) |
| `checkoutToken` | hidden | one-time token (research R7) |

Any other request parameter (`total`, `price`, `unitPrice`, `quantity`, …) is not bound and is
ignored (FR-013).

## Exact messages used by this feature

From `docs/REQUIREMENTS.md`, word for word. They are added to `common/UserMessages` where they
are not there yet (✚ = new constant).

| Constant | Text | Where |
|---|---|---|
| `CART_EMPTY` | Your cart is empty. | F3: checkout with an empty cart |
| ✚ `NAME_INVALID` | Enter your name (2 to 80 characters). | F3 |
| ✚ `MOBILE_INVALID` | Enter a UAE mobile number, e.g. 0501234567 or +971501234567. | F3 |
| ✚ `ADDRESS_INVALID` | Enter your delivery address (5 to 300 characters). | F3 |
| ✚ `NO_LONGER_AVAILABLE` | %s is no longer available. | F3: hidden or stock 0 at order time (`String.format(Locale.ROOT, …)`) |
| `ONLY_N_LEFT` | Sorry, only %d left. | F2, reused by FR-012a |
| ✚ `PAYMENT_FAILED` | Payment failed. Try another card or choose cash on delivery. | F4 |
| ✚ `PAYMENT_NOT_CONFIRMED` | We could not confirm your payment. | F4 |
| ✚ `CARD_UNAVAILABLE` | Card payment is unavailable right now. Please choose cash on delivery. | F4 |
| ✚ `ORDER_NOT_FOUND` | Order not found. | F7/SEC-4 wording, used for every unknown or malformed order link |

Screen text that is **not** in `docs/REQUIREMENTS.md` (headings, labels, buttons, the
keep-private note, the practice banner) is listed in
[contracts/ui-routes.md](contracts/ui-routes.md#screen-text-not-in-requirements). It needs the
product owner's OK, as in 001.

## MySQL schema additions (`src/main/resources/db/mysql/schema.sql`, applied by hand)

```sql
CREATE TABLE customer_order (
  id                BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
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
  total             DECIMAL(9,2)  NOT NULL,
  created_at        DATETIME(6)   NOT NULL,
  CONSTRAINT uq_order_public_id  UNIQUE (public_id),
  CONSTRAINT uq_order_number     UNIQUE (order_number),
  CONSTRAINT uq_order_session    UNIQUE (stripe_session_id),
  CONSTRAINT ck_order_status     CHECK (status IN ('AWAITING_PAYMENT','NEW','PREPARING',
                                   'OUT_FOR_DELIVERY','DELIVERED','CANCELLED')),
  CONSTRAINT ck_order_payment    CHECK (payment_method IN ('CASH','CARD')),
  CONSTRAINT ck_order_total      CHECK (total >= 0),
  INDEX ix_order_status_created (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE order_line (
  id            BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_id      BIGINT        NOT NULL,
  menu_item_id  BIGINT        NOT NULL,
  item_name     VARCHAR(80)   NOT NULL,
  unit_price    DECIMAL(7,2)  NOT NULL,
  quantity      INT           NOT NULL,
  CONSTRAINT fk_line_order FOREIGN KEY (order_id)     REFERENCES customer_order (id),
  CONSTRAINT fk_line_item  FOREIGN KEY (menu_item_id) REFERENCES menu_item (id),
  CONSTRAINT ck_line_qty   CHECK (quantity BETWEEN 1 AND 20),
  CONSTRAINT ck_line_price CHECK (unit_price > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

The JPA mappings MUST match this schema exactly, because the `mysql` profile runs
`ddl-auto=validate`. On H2 the tables come from `ddl-auto=create-drop`; the entity annotations
carry the same lengths, precision and unique constraints.

## Sample data

`data.sql` is **unchanged**. Its 9 fake dishes already include a sold-out dish (Hawawshi,
stock 0) and a hidden one (Fatta), and stock levels that test the limits (Om Ali 5, Fatta 8).
No sample orders are added: orders are created by using the site. Tests create their own orders.
