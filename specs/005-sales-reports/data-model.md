# Data Model: Sales Reports for Staff (F8)

**Date**: 2026-12-20 | **Plan**: [plan.md](plan.md) | **Research**: [research.md](research.md)

F8 adds **no table, column or index**. It only reads existing order data and builds short-lived
value objects for one request. Nothing about a report is stored.

## What F8 reads

### `customer_order` (from 002)

| Field | Used for | Notes |
|---|---|---|
| `id` | counting distinct orders per day and per method | never shown or exported |
| `created_at` | the Dubai day of the order (FR-005), the range filter | stored in UTC; index `ix_order_created (created_at, id)` |
| `status` | counted only if NEW, PREPARING, OUT_FOR_DELIVERY or DELIVERED (FR-010) | CANCELLED and AWAITING_PAYMENT are excluded |
| `payment_method` | cash vs card (FR-021); counted if CASH | |
| `paid` | a CARD order counts only if `paid = true` (FR-010) | a CANCELLED paid order is still excluded |

**Not read**: `customer_name`, `mobile`, `address`, `customer_id`, `public_id`, `order_number`,
`stripe_session_id`, `total`. Revenue comes from the lines ([research R2](research.md#r2-one-read-only-query-totals-in-memory)).

### `order_line` (from 002)

| Field | Used for |
|---|---|
| `order_id` | join to the order |
| `menu_item_id` | grouping one dish across renames and price changes (FR-019) |
| `item_name` | the name shown: the one in the dish's most recent counted line in the range |
| `unit_price` | revenue = `unit_price × quantity`, the copied price (R-5, FR-011) |
| `quantity` | quantity sold, and revenue |

### Counted order: the rule in one line

```text
created_at in [From 00:00 Dubai, (To + 1 day) 00:00 Dubai)
and status in (NEW, PREPARING, OUT_FOR_DELIVERY, DELIVERED)
and (payment_method = CASH or paid = true)
```

| Example | Counted? |
|---|---|
| Cash, NEW / PREPARING / OUT_FOR_DELIVERY / DELIVERED (not marked paid) | yes |
| Card, paid, NEW / PREPARING / OUT_FOR_DELIVERY / DELIVERED | yes |
| Card, AWAITING_PAYMENT (not paid) | no |
| Cash, CANCELLED | no |
| Card, CANCELLED, not paid (failed, cancelled on Stripe, timed out) | no |
| Card, CANCELLED, paid (paid after cancel; refund by hand) | no |

## Repository addition (`CustomerOrderRepository`)

| Method | Returns | Notes |
|---|---|---|
| `reportLines(Instant start, Instant end)` | `List<ReportLine>` | JPQL projection, the "counted order" rule above. Read-only transaction |

`ReportLine` (interface projection): `getOrderId()`, `getCreatedAt()`, `getPaymentMethod()`,
`getMenuItemId()`, `getItemName()`, `getUnitPrice()`, `getQuantity()`.

## Value objects (in memory, one request)

### `ReportRange` (record)

| Field | Type | Rule |
|---|---|---|
| `from` | `LocalDate` | a Dubai calendar day |
| `to` | `LocalDate` | `from <= to`; `days() = DAYS.between(from, to) + 1 <= 366` |

Methods: `days()`, `startInstant()` = `from` at 00:00 Dubai, `endInstant()` = `to + 1` at 00:00
Dubai (exclusive), `dates()` = every day from `from` to `to`.
`ReportRange.lastSevenDays(today)` = `today − 6 .. today`.

### `ReportRequest` (record): the result of reading `from` / `to`

| Field | Type | Meaning |
|---|---|---|
| `range` | `ReportRange` or `null` | the range to report on; `null` when figures must not be shown |
| `fromText`, `toText` | `String` | the values to put back in the date fields |
| `message` | `String` or `null` | an F8 message to show under the fields |

| Input | `range` | fields show | `message` |
|---|---|---|---|
| both parameters absent | last 7 days | last 7 days | none |
| only one sent, either empty, too long or not a real `yyyy-MM-dd` date | last 7 days | last 7 days | "Enter a valid date." |
| From after To | `null` | what was typed | "The start date must be before the end date." |
| more than 366 days | `null` | what was typed | "Choose a range of up to 366 days." |
| valid (future days allowed) | From..To | From..To | none |

The checks run in the order of this table ([research R3](research.md#r3-reading-and-checking-the-range)).

### `SalesReport` (record)

| Field | Type | Notes |
|---|---|---|
| `range` | `ReportRange` | |
| `days` | `List<DailySalesRow>` | exactly `range.days()` rows, oldest first (FR-013, FR-014) |
| `total` | `DailySalesRow` | Total row: all orders, all revenue, average over the range (FR-016); `date` is null |
| `topDishes` | `List<TopDishRow>` | 0 to 10 rows (FR-017 to FR-020) |
| `byMethod` | `List<PaymentMethodRow>` | always 2 rows: Cash, then Card (FR-021) |
| `empty()` | `boolean` | `total.orders() == 0`: show "No sales in this period." (FR-023) |

### `DailySalesRow` (record)

| Field | Type | Rule |
|---|---|---|
| `date` | `LocalDate` | null for the Total row |
| `orders` | `long` | distinct counted orders placed that Dubai day |
| `revenue` | `BigDecimal` scale 2 | sum of `unit_price × quantity` of their lines |
| `average` | `BigDecimal` scale 2 | `revenue / orders`, half up; `0.00` when `orders = 0` |

### `TopDishRow` (record)

| Field | Type | Rule |
|---|---|---|
| `rank` | `int` | 1 to 10 |
| `dishId` | `long` | `menu_item_id`, used for grouping; not shown and not exported |
| `name` | `String` | `item_name` of the dish's most recent counted line in the range (latest `created_at`, then highest order id) |
| `quantity` | `long` | sum of quantities |
| `revenue` | `BigDecimal` scale 2 | sum of `unit_price × quantity` |

Order: quantity descending, then revenue descending, then name A to Z (case-insensitive, then
exact). Cut after 10 (FR-018, Clarifications Q5).

### `PaymentMethodRow` (record)

| Field | Type | Rule |
|---|---|---|
| `method` | `PaymentMethod` | CASH or CARD; shown as "Cash" / "Card" |
| `orders` | `long` | distinct counted orders with this method |
| `revenue` | `BigDecimal` scale 2 | their line revenue |

Cash + Card = `total` for orders and revenue (FR-022).

## Exact messages used by this feature

Word for word from `docs/REQUIREMENTS.md` F8 (added to `UserMessages`):

| Constant | Text | When |
|---|---|---|
| `REPORT_FROM_AFTER_TO` | The start date must be before the end date. | From after To (FR-006) |
| `REPORT_RANGE_TOO_LONG` | Choose a range of up to 366 days. | more than 366 days (FR-007) |
| `REPORT_NO_SALES` | No sales in this period. | no counted orders in the range (FR-023) |
| `REPORT_INVALID_DATE` | Enter a valid date. | From or To empty or not a real date (FR-008a; added to F8 on 2026-12-20) |

Other screen text (headings, labels, column names, CSV headers) is listed in
[contracts/report-routes.md](contracts/report-routes.md#screen-text-not-in-requirements).

## MySQL schema additions

None. `ix_order_created (created_at, id)` (F5) and the `fk_line_order` index on
`order_line.order_id` already exist in `src/main/resources/db/mysql/schema.sql`.

## Sample data

Approved 2026-12-20 (plan item 2): 28 fake orders in `data.sql` over the last 10 days,
relative to the current time and stored in UTC, for local H2 runs only. No order is left
awaiting payment. They cover every row of the "Counted
order" table above, with lines copied from the sample dishes, including Hawawshi (sold out now)
and Fatta (hidden now), plus one older Koshari line at `60.00` (R-5). Stock is unchanged. Tests
and the `mysql` profile never load `data.sql`. See [research R8](research.md#r8-sample-orders-for-local-runs).
