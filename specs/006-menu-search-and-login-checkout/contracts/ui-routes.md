# UI Routes Contract: changes in feature 006

Only changed or new behaviour is listed. All other routes stay as in
`specs/001-menu-and-cart/contracts/`, `specs/002-checkout-and-payment/contracts/` and
`specs/004-customer-accounts/contracts/`. Every message is word for word from
`docs/REQUIREMENTS.md`.

## `GET /`: menu, with search and category (F1)

**Access**: public (unchanged).

| Parameter | Accepted | Anything else |
|---|---|---|
| `q` | Any text. Trimmed; at most 100 characters after trimming | Longer than 100: message "Use up to 100 characters.", every dish shown |
| `category` | `mains`, `sandwiches`, `desserts`, `drinks` | Treated as "All" (no error) |

**Page states**:

| State | What is shown |
|---|---|
| No visible dish at all | "Our menu is being updated. Please check back soon." (wins over everything below) |
| Dishes match | Banner with the search form (`role="search"`, label "Search dishes", hint "Search koshari, basbousa, karkadeh…", `maxlength="100"`, a "Search" submit button), the reassurance strip, "Our menu" + "1 dish" / "[n] dishes", the chips, then for each category with a match: an `h2` heading and its own grid |
| Nothing matches | `No dishes match "[text]".` and a "Clear search" link to `/` |

**Chips**: each chip is a link (`/`, `/?category=mains`, …) that keeps `q` when set. The chosen
chip has `aria-current="page"`. No `#` links anywhere on the page.

**Cards**: `data-category="mains"`, `data-search="<name> <description>"` (lower case). Cards and
sections that don't match are present but `hidden`, so `menu.js` can show them again without a
request.

**`menu.js`** (JavaScript on):
- Typing filters 150 ms after the last key; a chip click filters at once (`preventDefault` on the
  link).
- Updates `hidden`, the count, the "no match" block and `aria-current`.
- Calls `history.replaceState` with the same `q`/`category` address. It never scrolls, and
  focus stays where it is.
- A polite live region announces the count ("12 dishes").
- Text over 100 characters shows "Use up to 100 characters." and every dish.

## `POST /cart/add` (no-JavaScript path, changed)

| Field | Use |
|---|---|
| `dishId` | Unchanged |
| `q`, `category` | Optional, written by the server into each Add form. Checked by `MenuService.filter(q, category)` |

**Result**: 303 to `/` plus the checked `q`/`category` query (encoded; empty values left out).
Never an `#anchor`. Refusal messages are flashed as today.

The fetch path (`X-Requested-With: fetch`) is unchanged and ignores `q`/`category`.

## `GET /checkout` (changed)

| Who | Result |
|---|---|
| Visitor | 303 → `/login?from=/checkout` |
| Customer | Checkout page (below) |
| Staff session | 403 page |

**Page for a customer**:
- **"Delivering to" card**: name, mobile, link "Change in My account" → `/account`.
- **Delivery address**: textarea, label "Delivery address", filled with the default address.
- **Checkbox** `saveAddress` (label "Save as my default address", checked): only when the account
  has no default address.
- **Payment**: radio CASH/CARD (unchanged).
- **Token**: hidden `checkoutToken`.
- **Removed**: the "Have an account? Log in" line and the name and mobile inputs.

## `POST /checkout` (changed)

**Bound fields**: `address`, `paymentMethod`, `saveAddress`, `checkoutToken` only. A `name` or
`mobile` field in the request is ignored.

| Who / case | Normal post | Background post (`X-Requested-With: fetch`) |
|---|---|---|
| Visitor (or session ended) | 303 → `/login?from=/checkout`; nothing created | 401, empty body; `checkout.js` goes to `/login?from=/checkout` |
| Staff session | 403 page | 403 |
| Customer, address invalid | Page again, "Enter your delivery address (5 to 300 characters)." under the field; nothing saved | 422 JSON, as today |
| Customer, OK | 303 to confirmation (cash) or the payment page (card), as today; default address saved if allowed | 200 JSON `placed`, as today |

Every other existing case (empty cart, sold out, card unavailable, double submit) is unchanged.

## `GET /login` (changed text)

When `from=/checkout`:
- above the form: "Log in to place your order.";
- under the form: "New here? Create an account", linking to `/signup?from=/checkout`.

Other `from` values: the page is unchanged. `from` is still whitelisted by `SafeReturnPath`.

## `GET /cart` (look only)

- Heading "Your cart".
- One card per line: photo, name, "65.00 AED / plate", `−` `[n]` `+` (44 px round buttons, same
  forms as today), line total, and a bin `button` with `aria-label="Remove [item]"` (same remove
  form).
- **"Order summary" card**: number of items, total, a primary "Checkout" link to `/checkout`. No
  delivery line.
- With JavaScript off the same forms post as today.
