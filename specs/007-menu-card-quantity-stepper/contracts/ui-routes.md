# UI and Route Contract: Quantity Buttons on the Dish Card after Add

**Feature**: [../spec.md](../spec.md) | **Data model**: [../data-model.md](../data-model.md)

This contract lists only what changes. Every other route, parameter, status and message stays as in
`specs/001-menu-and-cart` and `specs/006-menu-search-and-login-checkout`.

## GET / (menu): the dish card's bottom row

The card keeps its price block. For a dish that is **not sold out**, the bottom row holds both
controls; the one that does not apply has `hidden`.

```html
<!-- 1. Add (unchanged, except that it is hidden when the dish is in the cart) -->
<form method="post" action="/cart/add" class="add-form" data-cart-form="add" [hidden]>
  _csrf, dishId, q, category
  <button type="submit" class="btn btn--primary btn--add" aria-label="Add Koshari">… Add</button>
</form>

<!-- 2. Quantity control (new; hidden when the dish is not in the cart) -->
<div class="card-stepper" data-card-stepper data-dish-id="7" data-dish-name="Koshari"
     data-quantity="2" data-max="20" [hidden]>
  <form method="post" action="/cart/update | /cart/remove" data-cart-form="card-step" data-step="-1">
    _csrf, dishId, quantity (n − 1; absent for /cart/remove), q, category, returnTo=menu
    <button type="submit" class="card-stepper__btn" aria-label="Decrease quantity of Koshari">−</button>
  </form>
  <span class="card-stepper__count" data-card-count>
    <span class="visually-hidden">Koshari in cart: </span>2
  </span>
  <form method="post" action="/cart/update" data-cart-form="card-step" data-step="1">
    _csrf, dishId, quantity (n + 1), q, category, returnTo=menu
    <button type="submit" class="card-stepper__btn" aria-label="Increase quantity of Koshari"
            [disabled when n >= max]>+</button>
  </form>
</div>
```

Rules:
- **Which action `−` posts to**: `/cart/remove` when n is 1; otherwise `/cart/update` with
  `quantity = n − 1`.
- **`−` and `+` signs**: they are `aria-hidden` text, so the button's name is only the
  `aria-label`.
- **`data-quantity` and `data-max`**: the server's values (`cartQuantity`, `maxQuantity`); the
  script reads them on load.
- **Tab order** inside the card: "+ Add" when it is shown; otherwise `−`, then `+`.
- **Sold-out card**: "Sold out", no Add form and no `card-stepper` (FR-013).
- **No `#anchor`** anywhere, and no inline `style`.

## POST /cart/update and POST /cart/remove (plain form, no JavaScript)

New optional parameter: `returnTo`.

| `returnTo` | Redirect after the change (or after a refusal) |
|---|---|
| absent, or any other value | `303 /cart`, as today |
| `menu` | `303 /` with the same checked `q` and `category` as `/cart/add` uses (`menuAddress`), never an `#anchor` |

- A refusal is flashed as today (`cartError`, `cartErrorDishId`). The menu shows it under that
  card, in the danger colour (FR-007).
- `quantity` is checked exactly as today: a whole number from 1 to 20, not above the stock left,
  and only a visible dish with stock. Messages are word for word from F2: "Choose 1 to 20.",
  "Sorry, only N left.", "Sorry, [item] is not available right now."
- `/cart/update` for a dish that is not in the cart changes nothing (unchanged `nothingToChange`).
  The visitor lands back on the menu, where the card shows "+ Add".
- No CSRF token → 403, as today.

## POST /cart/add, /cart/update, /cart/remove (background, `X-Requested-With: fetch`)

Same routes, statuses (200 or 422) and fields. One new field in `line`:

```json
{
  "ok": true,
  "message": null,
  "confirmation": "Koshari added to your cart.",
  "dishId": 7,
  "summary": { "itemCount": 1, "itemsText": "1 item", "totalText": "65.00 AED", "label": "…" },
  "line": { "quantity": 1, "lineTotalText": "65.00 AED", "message": null, "counted": true,
            "maxQuantity": 20 },
  "empty": false
}
```

- `line` is `null` when the dish is not in the cart after the request. The card then shows
  "+ Add".
- `confirmation` is set only by `/cart/add`, so only the first Add shows the toast. `+` and `−`
  show none.
- `returnTo` is ignored by the background routes.

## Layout: one announcement region

`layout.html` gets, next to the toast region, on customer pages only (not staff pages, like
`cart.js`):

```html
<p th:unless="${staffPage}" class="visually-hidden" aria-live="polite" data-cart-announce></p>
```

After each saved `+` or `−`, the script writes "[item] in cart: [n]" into it, once, with
`textContent`. After `−` at 1 it writes "[item] in cart: 0". The first Add is announced by the
toast, as today.

## cart.js behaviour (summary)

- `data-cart-form="add"`: on success there is no "Added ✓". The Add form gets `hidden`, the card
  stepper is shown with 1, and focus goes to its `+` (`preventScroll`). The header pulse and the
  toast stay. On a refusal, nothing changes from today.
- `data-cart-form="card-step"`: the tap is queued as +1 or −1 and the number on the card changes
  at once. Requests go one at a time with the **whole** quantity: update `confirmed ± 1`, remove
  at 0, add when `confirmed` is 0. Each answer sets `confirmed`, `max`, the header (with its pulse)
  and the announcement.
  - **Refusal (422)**: the F2 message is shown on the card (`showInlineAlert`), the waiting taps are
    dropped, and the card shows `confirmed`.
  - **Network error, or an answer that is not JSON** (for example a 403 when the session ran out):
    the waiting taps are dropped, the card shows `confirmed` again, and the existing error toast
    appears, as for a failed Add today.
- `+` at or above `max` is ignored and shown greyed (`aria-disabled="true"`). Focus stays on the
  pressed button, unless that button is hidden; then it goes to the control that took its place.
- The page never scrolls: no `scrollIntoView`, and every `focus()` uses `{ preventScroll: true }`.
  Text is written only with `textContent`.
