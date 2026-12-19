# Data Model: Staff Admin: Orders and Menu Items (F5)

**Date**: 2026-12-18 | **Plan**: [plan.md](plan.md) | **Builds on**:
[001 data model](../001-menu-and-cart/data-model.md),
[002 data model](../002-checkout-and-payment/data-model.md)

F5 adds **no new table**. It reads and changes `customer_order` and `menu_item`, which earlier
features created. It also adds one index, one in-memory account and two session values.

## Staff account (in memory, not in the database)

| Field | Value | Rule |
|---|---|---|
| username | `admin` | fixed (Clarifications); matched without regard to case (research R2) |
| password hash | bcrypt, cost 12, of `FRESHBITE_ADMIN_PASSWORD` | the plain value is never stored, shown or logged (FR-002); if the variable is empty in `staging`/`prod`, the site does not start (FR-003); locally, a random password is printed once (FR-004) |
| role | `ADMIN` | the only account with it; no customer can get it (FR-008) |

## Staff login guard (in memory, `StaffLoginGuard`)

| Field | Type | Rule |
|---|---|---|
| `failures` | int, 0-5 | +1 on every wrong login (wrong username or wrong password); set to 0 by a correct login or when a lock ends |
| `lockedUntil` | `Instant` or none | set to now + 15 minutes on the 5th wrong login in a row; while now < `lockedUntil`, every login is refused with "Too many attempts. Try again in 15 minutes." (FR-006) |

A restart clears both values (accepted assumption). There is one guard for the whole site,
because there is one staff account.

```text
          wrong login (failures < 4)          correct login
 OPEN ───────────────────────────────▶ OPEN ───────────────▶ OPEN (failures = 0)
   │  5th wrong login in a row
   ▼
 LOCKED (15 min) ── any login ──▶ "Too many attempts. Try again in 15 minutes."
   │  15 minutes passed
   ▼
 OPEN (failures = 0)
```

## Session values (staff)

| Attribute | Type | Set by | Use |
|---|---|---|---|
| Spring Security context | `Authentication` | login | ADMIN role check on every `/admin` request |
| `staffLastActive` | `Instant` | `StaffActivityFilter`, on every `/admin` request **except** `GET /admin/orders/check` | more than 30 minutes ago → session ended (FR-009, FR-012c, research R4) |

The session id changes at login (session fixation protection). The cart is never read on staff
pages.

## Entity: CustomerOrder (`customer_order`, from 002): what F5 reads and changes

**Staff list membership** (FR-010): `payment_method = 'CASH' OR paid = TRUE`.

| Order | In the staff list? |
|---|---|
| cash, any status | yes |
| card, AWAITING_PAYMENT | no |
| card, paid (NEW … DELIVERED) | yes |
| card, CANCELLED, never paid (failed, Back, 30 minutes) | no |
| card, CANCELLED **and** paid (paid after cancel, 002 FR-031) | yes, so staff see that a refund by hand is due |

An order that is in the list never leaves it, so the number of listed orders only grows. The
new-orders check relies on this (research R5).

**Sorting**: `created_at DESC, id DESC`, 20 per page.

**Changed by F5**: `status` only. Names, mobile, address, lines, prices and total never change
(R-5).

**New index**: `ix_order_created (created_at, id)`, declared on the entity and added to the
MySQL schema.

### Enum: OrderStatus: the full transition table (R-3, R-6)

`canMoveTo(next)` after F5. ✔ = allowed, `·` = refused.

| from \ to | AWAITING_PAYMENT | NEW | PREPARING | OUT_FOR_DELIVERY | DELIVERED | CANCELLED |
|---|---|---|---|---|---|---|
| AWAITING_PAYMENT | · | ✔ (payment, F4) | · | · | · | ✔ (payment, F4) |
| NEW | · | · | ✔ staff | · | · | ✔ staff |
| PREPARING | · | · | · | ✔ staff | · | ✔ staff |
| OUT_FOR_DELIVERY | · | · | · | · | ✔ staff | ✔ staff |
| DELIVERED | · | · | · | · | · | · |
| CANCELLED | · | · | · | · | · | · |

**Staff may make** only the 6 cells marked "staff" (3 steps forward and 3 cancels). The 2
AWAITING_PAYMENT cells belong to the payment flow (F4) and are refused when staff send them.
Every other one of the 36 pairs is refused with "This status change is not allowed." and
nothing changes (FR-018, SC-004).

| Status | Next step staff are offered | Button text | Cancel offered |
|---|---|---|---|
| NEW | PREPARING | Preparing | yes |
| PREPARING | OUT_FOR_DELIVERY | Out for delivery | yes |
| OUT_FOR_DELIVERY | DELIVERED | Delivered | yes |
| DELIVERED | none | none | no |
| CANCELLED | none | none | no |
| AWAITING_PAYMENT | (never in the staff list) | none | no |

### Staff cancel: what changes, in one transaction

1. Lock the order row (`SELECT … FOR UPDATE`).
2. Check `staffCanCancel(current status)`. If not allowed: refused, and nothing changes.
3. Lock the order's dish rows in id order (the same order as placing an order and the F4
   cancel).
4. For each line, `stock = min(10000, stock + quantity)`. This includes hidden dishes, and
   visibility does not change (FR-020, spec scenario 9).
5. `status = CANCELLED`. `paid` is unchanged: a paid card order stays paid, so a refund by hand
   is visible.

## Entity: MenuItem (`menu_item`, from 001): what F5 changes

| Field | Staff input | Rule (server side, SEC-6) | Wrong input |
|---|---|---|---|
| `price` | text | stripped; `^[0-9]{1,5}(\.[0-9]{1,2})?$`; 0.01 ≤ value ≤ 10,000.00; stored with scale 2 | "Enter a price from 0.01 to 10,000.00 with up to 2 decimals." |
| `stock` | text | stripped; `^[0-9]{1,5}$`; 0 ≤ value ≤ 10,000; the typed value is final (FR-029) | "Stock must be 0 to 10,000." |
| `active` | `VISIBLE` / `HIDDEN` | only these two values | 400 friendly page (only from an edited request) |

- A save is all or nothing: if any field is wrong, no field changes (FR-027).
- A save locks the dish row like an order does (research R9).
- `name`, `description`, `category` and photos are **not** editable in F5.
- The database checks that already exist (`chk_menu_item_price`, `chk_menu_item_stock`) stay as
  a last line of defence.

**Examples**:

| Input | Result |
|---|---|
| price `65`, `65.5`, `65.50`, ` 65.50 ` | saved as 65.00 / 65.50 / 65.50 / 65.50 |
| price `0.01`, `10000`, `10000.00` | saved |
| price `0`, `0.00`, `-5`, `5.555`, `10000.01`, `10,000.00`, `65,50`, `1e3`, `6 5`, `٦٥`, empty | price message, nothing saved |
| stock `0`, `10000`, ` 12 ` | saved |
| stock `-1`, `20000`, `5.5`, `5.0`, `abc`, `1 2`, empty | stock message, nothing saved |

## Form objects (request only, never stored as is)

| Form | Fields read | Everything else |
|---|---|---|
| Login | `username`, `password`, `_csrf` | ignored |
| Status change | `target` (status code), `from` (`list`/`detail`), `page`, `_csrf` | ignored |
| Cancel | `from`, `page`, `_csrf` | ignored |
| Dish save | `price`, `stock`, `visible`, `_csrf` | ignored, including any `name` or `description` |

## Exact messages used by this feature

| Key (`UserMessages`) | Text | Source |
|---|---|---|
| `STAFF_LOGIN_WRONG` | Wrong username or password. | F5 |
| `STAFF_LOGIN_LOCKED` | Too many attempts. Try again in 15 minutes. | F5 (added 2026-12-18; same wording as F6) |
| `STATUS_CHANGE_NOT_ALLOWED` | This status change is not allowed. | F5 |
| `PRICE_INVALID` | Enter a price from 0.01 to 10,000.00 with up to 2 decimals. | F5 |
| `STOCK_INVALID` | Stock must be 0 to 10,000. | F5 |
| `CANCEL_QUESTION` | Cancel order %s? | F5 (added 2026-12-18; e.g. "Cancel order FB-0007?") |
| `NEW_ORDERS_NOTICE` | New orders: reload to see them | F5 (added 2026-12-18) |
| `NO_ORDERS_YET` | No orders yet. | F5 (added 2026-12-18) |
| `ORDER_NOT_FOUND` | Order not found. | existing (F7/SEC-4), reused for unknown order numbers |

Other screen text (headings, labels, buttons) is listed for approval in
[contracts/admin-routes.md](contracts/admin-routes.md#screen-text-not-in-requirements).

## MySQL schema additions (`src/main/resources/db/mysql/schema.sql`, applied by hand)

```sql
-- F5: newest-first staff order list (research R6).
CREATE INDEX ix_order_created ON customer_order (created_at, id);
```

For a fresh database the index goes into the `CREATE TABLE customer_order` statement. For a
database that was created before F5, run the line above once.

## Sample data

`data.sql` is unchanged. It already has a sold-out dish (Hawawshi, stock 0) and a hidden dish
(Fatta). It has **no orders**, and 001's `SampleDataTest` checks that, so it stays that way. To
see orders on the staff pages locally, place a few cash orders on the site first (quickstart §2).
