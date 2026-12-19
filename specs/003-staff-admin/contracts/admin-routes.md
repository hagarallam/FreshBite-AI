# UI Contract: Staff routes (F5)

**Date**: 2026-12-18 | **Plan**: [../plan.md](../plan.md) | **Builds on**:
[001 ui-routes](../../001-menu-and-cart/contracts/ui-routes.md),
[002 ui-routes](../../002-checkout-and-payment/contracts/ui-routes.md)

## Rules for every staff route

- **CSRF**: every POST needs the token (SEC-3). Thymeleaf adds it to each form, and `admin.js`
  sends it from the `_csrf` meta tags as in `cart.js`. Without it the answer is 403 and nothing
  changes.
- **Parameters**: only the parameters listed here are read.
- **Two ways in**: a background request sends `X-Requested-With: fetch` and gets JSON. Without
  that header, the same address is a plain form post and ends in `303 See Other`
  (Post/Redirect/Get) or a redrawn page. No answer ever redirects to an `#anchor`.
- **Access**: every `/admin` route except `/admin/login` needs the ADMIN role (FR-007):

  | Caller | Page request | Fetch request |
  |---|---|---|
  | Visitor (not logged in) | `302` to `/admin/login`, request saved | `401`, empty body |
  | Logged in without ADMIN (a customer) | `403` friendly page | `403` |
  | Staff, unknown `/admin/...` address | `404` friendly page | `404` |
  | Staff session idle for more than 30 minutes | session ended, `302` to `/admin/login` | `401` |

- **Headers**: every staff page has `Cache-Control: no-store` and `<meta name="robots"
  content="noindex">`.

## Routes

| Method | Path | Parameters | Result |
|---|---|---|---|
| GET | `/admin/login` | none | 200, login page (everyone). Already logged-in staff → `302` to `/admin/orders` |
| POST | `/admin/login` | `username`, `password` | correct → `303` to the saved request or `/admin/orders`; wrong → `303` to `/admin/login` with ✱ `Wrong username or password.`; locked → `303` with ✱ `Too many attempts. Try again in 15 minutes.` |
| POST | `/admin/logout` | none | `303` to `/admin/login?loggedOut` |
| GET | `/admin` | none | `302` to `/admin/orders` |
| GET | `/admin/orders` | `page` (text, optional) | 200, order list, page clamped (research R6) |
| GET | `/admin/orders/check` | `seen` (count) | fetch only: `200 {"newOrders": bool}`; does not count as activity (FR-012c) |
| GET | `/admin/orders/{orderNumber}` | `orderNumber` = `FB-` + 4-9 digits | 200, order details; anything else, or an order not in the staff list → 404 ✱ `Order not found.` |
| POST | `/admin/orders/{orderNumber}/status` | `target`, `from`, `page` | see below |
| GET | `/admin/orders/{orderNumber}/cancel` | `from`, `page` | 200, the question page ✱ `Cancel order FB-0007?` with Yes / No; an order that cannot be cancelled → `303` back with ✱ `This status change is not allowed.` |
| POST | `/admin/orders/{orderNumber}/cancel` | `from`, `page` | see below |
| GET | `/admin/dishes` | none | 200, all dishes by category, hidden ones included |
| POST | `/admin/dishes/{dishId}` | `price`, `stock`, `visible` | see below |

✱ = exact text, asserted by a test.

## Login page (`GET /admin/login`)

- **Card**: the heading "Staff login".
- **Alert**: `role="alert"` above the form for the flash message, if there is one.
- **Form**: `POST /admin/login`:

  | Field | Element | Label | Attributes |
  |---|---|---|---|
  | `username` | `<input type="text" id="username">` | Username | `autocomplete="username"`, `autocapitalize="none"`, the typed value kept after a failure |
  | `password` | `<input type="password" id="password">` | Password | `autocomplete="current-password"`, always empty when drawn |

- **Button**: "Log in", which shows "Logging in…" while busy.
- **After log out**: the line "You are logged out." (new text, see the list at the end).

## Order list (`GET /admin/orders`)

- **`<main>`** has `data-seen-count="N"`: the number of listed orders when the page was built
  (research R5).
- **Heading**: "Orders" and "Page 2 of 3". With more than one page, there are **Previous** and
  **Next** links (pill buttons, at least 44 px).
- **One row per order** (newest first, 20 per page):

  | Column | Content |
  |---|---|
  | Order | the order number, as a link to the detail page |
  | Placed | `18 Dec 2026, 13:30 Dubai time` |
  | Customer | the name, shown as plain text |
  | Mobile | `+971501234567` as a `tel:` link |
  | Total | `160.00 AED` (tabular figures, bold) |
  | Payment | `Cash on delivery` or `Card`, then `Paid` / `Not paid` in text |
  | Status | a pill `.status-pill--new` … whose text is the **code** (`NEW`, `OUT_FOR_DELIVERY`) |
  | Actions | the next-step button (Preparing / Out for delivery / Delivered) and a **Cancel** link; none for DELIVERED or CANCELLED (FR-021) |

- **Empty list**: ✱ `No orders yet.` in the empty-state style.
- **Flash alert** after a plain-form refusal: ✱ `This status change is not allowed.` in
  `role="alert"`.
- **Notice**: `<div class="staff-notice" role="status" aria-live="polite" hidden>`. When shown
  it holds the link ✱ `New orders: reload to see them` → `/admin/orders`.
- **Below 768 px** every row becomes a card, with no sideways scrolling.

## Order details (`GET /admin/orders/{orderNumber}`)

- **Shows**: the number, time placed, status pill, payment method, paid / not paid, name,
  mobile, the **full delivery address** and one row per line: copied name, quantity, copied
  unit price, line total. Then the total (FR-014).
- **Actions**: the same as in the list, with `from=detail`.
- **Text**: all customer text is escaped (FR-015).

## Status change (`POST /admin/orders/{orderNumber}/status`)

**Checks, in order**:

1. CSRF.
2. The order number's shape, then that the order exists and is in the staff list. Otherwise:
   404 ✱ `Order not found.`.
3. Lock the order row.
4. `target` must be a known status, must not be AWAITING_PAYMENT, and must be the next step
   from the **current** status. Otherwise: refused.

| Path | Success | Refused |
|---|---|---|
| fetch | `200 {"ok":true,"orderNumber":"FB-0007","status":"PREPARING","statusClass":"preparing","next":{"target":"OUT_FOR_DELIVERY","label":"Out for delivery"},"canCancel":true}`; `next` is `null` after DELIVERED | `409 {"ok":false,"message":"This status change is not allowed.","status":"<current>", …}` and the row is drawn from the current status |
| plain | `303` to `/admin/orders?page=N` (`from=list`) or `/admin/orders/FB-0007` (`from=detail`) | the same `303` with the flash ✱ message |

## Cancel (`POST /admin/orders/{orderNumber}/cancel`)

The checks are the same as for a status change. On success the dish rows are locked, stock is
returned (capped at 10,000) and the status becomes CANCELLED, all in one transaction.

| Path | Success | Refused (already DELIVERED or CANCELLED) |
|---|---|---|
| fetch | `200 {"ok":true,"status":"CANCELLED","statusClass":"cancelled","next":null,"canCancel":false}` | `409` with ✱ message, nothing changed, no stock added |
| plain | `303` to the list page or detail page | `303` with the flash ✱ message |

**With JavaScript on**, the Cancel link opens a `<dialog>`: ✱ `Cancel order FB-0007?`, then
**No** (focused first, closes the dialog) and **Yes** (sends the POST by fetch).

## Dishes (`GET /admin/dishes`, `POST /admin/dishes/{dishId}`)

- **Page**: one section per category (Mains, Sandwiches, Desserts, Drinks). Each dish is a
  card with its name, a "Hidden" badge if hidden, a "Sold out" badge if stock is 0, and a form:

  | Field | Element | Label | Attributes |
  |---|---|---|---|
  | `price` | `<input type="text" inputmode="decimal" id="price-{id}">` | Price (AED) | value `65.00`; `aria-describedby` the error when there is one |
  | `stock` | `<input type="text" inputmode="numeric" id="stock-{id}">` | Stock | value `12` |
  | `visible` | `<select id="visible-{id}">` with `VISIBLE` "Visible" and `HIDDEN` "Hidden" | On the menu | |

  The fields are `type="text"` so the server sees exactly what was typed (for example
  `5.555`). The browser does no rounding or clamping.
- **Button**: "Save" (pill), which shows "Saving…" while busy and then "Saved ✓" for 1.5 s.

**Answers**:

| Path | Success | Wrong input |
|---|---|---|
| fetch | `200 {"ok":true,"dishId":4,"priceText":"70.00 AED","price":"70.00","stock":20,"visible":true,"soldOut":false}` | `422 {"ok":false,"dishId":4,"fieldErrors":{"price":"✱ …","stock":"✱ …"}}`; nothing saved |
| plain | `303` to `/admin/dishes` | `200` with the dishes page drawn again: errors under that dish's fields, `aria-invalid`, a red border, the typed values kept, `autofocus` on the first wrong field |

**Other cases**:

- `visible` that is not `VISIBLE`/`HIDDEN` → 400 friendly page / `400` JSON; nothing saved.
- An unknown or non-numeric `dishId` → 404.

## Screen text not in requirements

These texts need the product owner's OK (the messages from F5 and the Clarifications are in
[data-model.md](../data-model.md#exact-messages-used-by-this-feature)).

- **Header**: "FreshBite staff", "Orders", "Dishes", "Log out".
- **Login**: "Staff login", "Username", "Password", "Log in", "Logging in…", "You are logged
  out."
- **Order list and details**: "Orders", "Page N of M", "Previous", "Next", the column names
  above, "Cash on delivery", "Card", "Paid", "Not paid", "Delivery address", "Back to orders".
- **Actions**: "Preparing", "Out for delivery", "Delivered", "Cancel", "Yes", "No",
  "Updating…".
- **Dishes**: "Dishes", "Price (AED)", "Stock", "On the menu", "Visible", "Hidden", "Sold out",
  "Save", "Saving…", "Saved ✓".
