# Data Model: Menu and Cart (F1, F2)

**Date**: 2026-12-16 | **Plan**: [plan.md](plan.md)

## Stored in the database

### `menu_item` (entity `MenuItem`)

Matches section 7 of `docs/REQUIREMENTS.md`. This feature only **reads** it; staff edit price,
stock and visibility in F5.

| Field | Column | Type | Rules |
|---|---|---|---|
| id | `id` | BIGINT, generated (identity) | primary key |
| name | `name` | VARCHAR(80), not null | shown on menu and cart |
| description | `description` | VARCHAR(300), not null | short text on the menu |
| category | `category` | VARCHAR(20), not null, enum name | one of `MAINS`, `SANDWICHES`, `DESSERTS`, `DRINKS` |
| price | `price` | DECIMAL(7,2), not null | 0.01-10,000.00 AED, held as `BigDecimal` scale 2 (R-1) |
| stock | `stock` | INT, not null | 0-10,000 whole number |
| active | `active` | BOOLEAN, not null | `true` = visible, `false` = hidden |

- Index on `active` (the menu query filters on it).
- Database checks (`CHECK price >= 0.01 AND price <= 10000.00`, `CHECK stock BETWEEN 0 AND
  10000`) are in the MySQL schema file as a safety net. The F5 service enforces the rule with the
  exact messages.
- The table is never deleted from in v1 (F5 hides, it does not delete), so a dish id in a cart
  always points to an existing row.

### `Category` (Java enum, stored by name)

| Value | Display name | Menu order |
|---|---|---|
| `MAINS` | Mains | 1 |
| `SANDWICHES` | Sandwiches | 2 |
| `DESSERTS` | Desserts | 3 |
| `DRINKS` | Drinks | 4 |

## Stored in the visitor's session (not in the database)

### `Cart` (session attribute `cart`)

| Field | Type | Rules |
|---|---|---|
| lines | ordered map dish id (Long) → quantity (int) | only ids and quantities (FR-010); insertion order is the display order |

- Created empty the first time a visitor needs it. Gone when the session ends (30 minutes without
  activity, or the browser session ends; FR-008).
- A quantity in the map is always 1-20. It may be above the current stock only if the stock
  dropped after it was added; FR-023 then marks the line.
- Changed **only** by `CartService`. A refused request leaves the map exactly as it was (FR-014).

## Built for each page (view objects, never stored)

### `MenuView`

| Field | Meaning |
|---|---|
| sections | ordered list of `MenuSection` (category display name + dishes); empty categories left out |
| empty | `true` when there is no visible dish at all → "Our menu is being updated. Please check back soon." |

### `MenuDishView`

| Field | Meaning |
|---|---|
| id, name, description | from `MenuItem` |
| priceText | e.g. `65.00 AED` (`AedFormat`) |
| soldOut | `stock == 0` → "Sold out", no Add button |

### `CartView` and `CartLineView`

| Field | Meaning |
|---|---|
| lines | one `CartLineView` per cart entry, in cart order |
| itemCount | sum of quantities of lines with status `OK` (FR-012) |
| total / totalText | sum of line totals of lines with status `OK`, e.g. `160.00 AED` |
| empty | no lines → "Your cart is empty." |

`CartLineView`: dishId, name, quantity, unitPriceText, lineTotalText, status, message.

### Line status (decided again each time the cart is shown; FR-023)

| Status | When | Message on the line | Counted in total and header? |
|---|---|---|---|
| `OK` | dish visible, stock > 0, quantity ≤ stock | none | yes |
| `UNAVAILABLE` | dish hidden **or** stock = 0 | "Sorry, [item] is not available right now." | no |
| `NOT_ENOUGH_STOCK` | dish visible, 0 < stock < quantity | "Sorry, only N left." (N = stock) | no |

A line moves back to `OK` as soon as the dish data or the visitor's change makes it pass; nothing
is stored for the status.

## Results of cart actions

`CartResult`: either **ok**, or **refused** with the exact message text and the dish id it belongs
to. An unknown or non-numeric dish id is not a `CartResult`: it throws `DishNotFoundException`
(HTTP 404).

## Exact messages used by this feature

| Constant | Text (word for word from `docs/REQUIREMENTS.md`) |
|---|---|
| `MENU_EMPTY` | Our menu is being updated. Please check back soon. |
| `SOLD_OUT` | Sold out |
| `CHOOSE_1_TO_20` | Choose 1 to 20. |
| `ONLY_N_LEFT` | Sorry, only %d left. |
| `NOT_AVAILABLE` | Sorry, %s is not available right now. |
| `CART_EMPTY` | Your cart is empty. (F3 wording) |

## Sample data (`data.sql`, local H2 runs only; all fake)

| Name | Category | Price | Stock | Visible | Purpose |
|---|---|---|---|---|---|
| Koshari | Mains | 65.00 | 30 | yes | F1/F2 examples |
| Molokhia with Rice | Mains | 55.00 | 12 | yes | |
| Fatta | Mains | 70.00 | 8 | **no** | **hidden** dish |
| Hawawshi | Sandwiches | 35.00 | **0** | yes | **sold-out** dish (F1 example) |
| Taameya Sandwich | Sandwiches | 15.00 | 40 | yes | |
| Basbousa | Desserts | 30.00 | 20 | yes | F2 example (160.00 total) |
| Om Ali | Desserts | 35.00 | 5 | yes | low stock ("Sorry, only 5 left.") |
| Karkadeh | Drinks | 12.00 | 50 | yes | |
| Sugarcane Juice | Drinks | 15.00 | 25 | yes | |
