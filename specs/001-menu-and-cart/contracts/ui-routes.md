# UI Contract: Menu and Cart routes (F1, F2)

**Date**: 2026-12-16 | **Plan**: [../plan.md](../plan.md)

FreshBite exposes HTML pages and HTML form posts only (no JSON API). Every POST needs a valid
CSRF token (Thymeleaf adds it to each form). Prices, names and totals in a request are **ignored**
whatever their parameter names; only the parameters listed here are read.

## Routes

| Method | Path | Access | Parameters | Result |
|---|---|---|---|---|
| GET | `/` | everyone | none | 200, menu page |
| GET | `/cart` | everyone | none | 200, cart page |
| POST | `/cart/add` | everyone + CSRF | `dishId` | 302 → `/`; with `X-Requested-With: fetch`: JSON, 200 or 422 |
| POST | `/cart/update` | everyone + CSRF | `dishId`, `quantity` | 302 → `/cart`; with `X-Requested-With: fetch`: JSON, 200 or 422 |
| POST | `/cart/remove` | everyone + CSRF | `dishId` | 302 → `/cart`; with `X-Requested-With: fetch`: JSON, 200 |
| GET | `/css/**`, `/js/**`, `/fonts/**`, `/images/**`, `/favicon.ico` | everyone | | static files (all saved in the project; nothing from a CDN) |
| any | anything else | denied | | 403 (deny by default) |

## `GET /` menu page

- One section per category, in the order Mains, Sandwiches, Desserts, Drinks, leaving out
  categories with no visible dish. Dishes are listed by name A to Z.
- Each dish is an element with `id="dish-{id}"` and shows the name, description and price text
  (`65.00 AED`).
- Sold-out dish: the text `Sold out` and **no** add form.
- Available dish: a form `POST /cart/add` with hidden `dishId` and a button labelled `Add` plus the
  dish name for screen readers (for example `aria-label="Add Koshari"`).
- No visible dish: the text `Our menu is being updated. Please check back soon.` and no sections.
- Flash `cartError` (text) + `cartErrorDishId`: shown inside that dish's element with
  `role="alert"`.

## `GET /cart` cart page

- Empty: `Your cart is empty.` and a link to `/`.
- Otherwise one row per line (`id="line-{dishId}"`) with the name, unit price text, a quantity form
  (`POST /cart/update`: hidden `dishId`, input `quantity` with a visible `<label for>`,
  `inputmode="numeric"`, `min="1"` `max="20"` as hints only), a line total text, and a remove form
  (`POST /cart/remove`).
- A marked line (FR-023) shows its message (`Sorry, [item] is not available right now.` or
  `Sorry, only N left.`) and no line total counted in the cart total.
- The cart total text, e.g. `160.00 AED`.
- Flash `cartError` + `cartErrorDishId`: shown on that line with `role="alert"`.

## Header (every page)

- A link to `/cart` showing the item count and total, e.g. `Cart: 3 items · 160.00 AED`
  (`1 item` for one; empty cart `Cart: 0 items · 0.00 AED`). Both are calculated as on the cart
  page (marked lines are not counted).

## `POST /cart/add`

| Case | Cart | Redirect | Flash message |
|---|---|---|---|
| Dish visible, stock > 0, new quantity ≤ 20 and ≤ stock | +1 on that line | `/` | none |
| Dish hidden or stock 0 | unchanged | `/` | `Sorry, {name} is not available right now.` |
| New quantity would be 21 | unchanged | `/` | `Choose 1 to 20.` |
| New quantity would be above stock | unchanged | `/` | `Sorry, only {stock} left.` |
| `dishId` missing, not a number or unknown | unchanged | none: **404** page | none |
| CSRF token missing or wrong | unchanged | none: **403** page | none |

Any `quantity`, `price` or `total` parameter sent to `/cart/add` is ignored.

## `POST /cart/update`

`quantity` is trimmed, then checked in the order of FR-013.

| Case | Cart | Redirect | Flash message |
|---|---|---|---|
| Dish not in the cart | unchanged | `/cart` | none |
| Dish hidden or stock 0 | unchanged | `/cart` | `Sorry, {name} is not available right now.` |
| `quantity` not a whole number, or outside 1-20 (`0`, `21`, `-1`, `999`, `2.5`, `1e2`, `abc`, empty) | unchanged | `/cart` | `Choose 1 to 20.` |
| `quantity` above stock | unchanged | `/cart` | `Sorry, only {stock} left.` |
| Valid | line set to `quantity` | `/cart` | none |
| `dishId` missing, not a number or unknown | unchanged | none: **404** page | none |

## `POST /cart/remove`

| Case | Cart | Redirect |
|---|---|---|
| Line exists | line removed | `/cart` |
| Line not in the cart | unchanged | `/cart` |
| `dishId` missing, not a number or unknown | unchanged | **404** page |

## Error pages

No page ever shows a stack trace, exception name, SQL or internal message (SEC-7). The requirements
give no wording for these pages; **text confirmed 2026-12-16**:

| Status | Heading | Text | Link |
|---|---|---|---|
| 403 | Sorry, you can't do that | This page may have expired. Please go back to the menu and try again. | Back to the menu |
| 404 | Page not found | We couldn't find that page. | Back to the menu |
| 500 / other | Something went wrong | Please try again in a moment. | Back to the menu |
