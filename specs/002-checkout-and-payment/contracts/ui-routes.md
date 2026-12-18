# UI Contract: Checkout, order and payment routes (F3, F4)

**Date**: 2026-12-18 | **Plan**: [../plan.md](../plan.md) | **Builds on**:
[001 ui-routes](../../001-menu-and-cart/contracts/ui-routes.md)

Every POST except the provider webhook needs a valid CSRF token (Thymeleaf adds it to each form;
`checkout.js` sends it from the `_csrf` meta tags as in `cart.js`). Only the parameters listed
here are read. Prices, totals and quantities in a request are **ignored** whatever their names
(FR-013). Every route not listed here or in 001 stays **denied** (403).

## Routes

| Method | Path | Access | Parameters | Result |
|---|---|---|---|---|
| GET | `/checkout` | everyone | none | 200, checkout page (see below) |
| POST | `/checkout` | everyone + CSRF | `name`, `mobile`, `address`, `paymentMethod`, `checkoutToken` | plain: `303` to the order or payment page, or 200 with the page and errors; fetch: JSON 200 / 422 / 503 |
| GET | `/orders/{publicId}` | everyone with the link | `publicId` = canonical UUID | 200, confirmation page; anything else gives 404 "Order not found." |
| GET | `/payment/return` | everyone | `session_id` | `303` to `/orders/{publicId}`, or 200 "payment not confirmed" page |
| GET | `/payment/cancel` | everyone | `order` = publicId | `303` to `/checkout` with "Payment failed…" |
| POST | `/payment/webhook` | provider only, signature checked, **no CSRF** | raw JSON body + `Stripe-Signature` header | 200 handled or ignored; 400 bad signature; 404 when no webhook secret is set |
| GET | `/payment/simulated/{sessionId}` | everyone; **only when the simulated gateway is active** | | 200, practice payment page |
| POST | `/payment/simulated/{sessionId}/pay` | same + CSRF | none | `303` to `/payment/return?session_id={sessionId}` |
| POST | `/payment/simulated/{sessionId}/cancel` | same + CSRF | none | `303` to `/payment/cancel?order={publicId}` |

No route redirects to an `#anchor` (UI-9, CLAUDE.md). Every successful POST ends with
`303 See Other` (Post/Redirect/Get), so a reload never posts again (FR-017).

## `GET /checkout`

- **Pending card order first**: if this session has a `pendingCardOrder` that is still
  AWAITING_PAYMENT, it is treated as abandoned (the browser Back from the provider page), as
  `/payment/cancel` does it. The page then shows "Payment failed. Try another card or choose
  cash on delivery." (research R9). If the provider says it is paid: `303` to
  `/orders/{publicId}`. If the provider cannot be reached: the page as usual; the order keeps
  waiting and the 30-minute job settles it.
- **Empty cart**: the page shows `Your cart is empty.` with a "Browse the menu" button to `/`.
  No form is shown.
- **Otherwise**:
  - **Order summary card**: one row per cart line, with name, quantity, unit price
    (`65.00 AED`) and line total, and then the total. Values come from current database prices.
    A line with an 001 FR-023 mark shows that mark (`Sorry, [item] is not available right now.`
    or `Sorry, only N left.`) and is left out of the total. A link back to `/cart` lets the
    visitor change quantities.
  - **Form** `POST /checkout` (`novalidate` is **not** set; the browser hints are fine, the
    server is the judge):

    | Field | Element | Label (above the field) | Attributes |
    |---|---|---|---|
    | `name` | `<input type="text" id="name">` | Name | `autocomplete="name"`, `maxlength="80"` (hint) |
    | `mobile` | `<input type="tel" id="mobile">` | Mobile number | `autocomplete="tel"`, `inputmode="tel"`, `aria-describedby="mobile-hint"`; hint text under the label: `e.g. 0501234567` |
    | `address` | `<textarea id="address" rows="3">` | Delivery address | `autocomplete="street-address"`, `maxlength="300"` (hint) |
    | `paymentMethod` | `<fieldset>` with `<legend>Payment</legend>` and two radios | Cash on delivery / Card | Cash is `checked` by default; each option is a card at least 48 px tall |
    | `checkoutToken` | hidden | | one-time token (research R7) |
    | `_csrf` | hidden | | Thymeleaf |

  - **Button** "Place order" (`type="submit"`, pill, primary, full width on phones).
  - There is **no** input for card number, expiry or security code anywhere (FR-003, SEC-5).
    A test asserts that there is no input named or with `autocomplete` `cc-*`, `card*` or `cvc`.
- **After a failed payment**, the flash attribute `paymentMessage` is shown in a `role="alert"`
  box above the form. Name, mobile and address are filled in from this session's cancelled
  order.
- **Placing the order on refused or empty lines** (FR-012a): "Place order" is still shown. The
  server refuses, and the page marks the lines. This keeps one rule path and lets the visitor
  see the exact message.

## `POST /checkout`

Order of checks:

1. CSRF. Missing or wrong: 403 friendly page and nothing created (SEC-3).
2. `paymentMethod` not `CASH`/`CARD`: 400 friendly page and nothing created (research R8).
3. Empty cart: `Your cart is empty.`
4. Field errors: all of them, in the order name, mobile, address.
5. Line refusals on the **locked** rows, in cart order: `[item] is no longer available.` (hidden
   or stock 0) and `Sorry, only N left.` (FR-012, FR-012a).
6. CARD only: provider session. Unreachable: `Card payment is unavailable right now. Please
   choose cash on delivery.` with nothing created and the cart kept (FR-029).

Steps 4 and 5 are reported together when both fail. The field errors come first; the line
marks are shown on the summary card.

### Plain form (no `X-Requested-With: fetch` header)

| Outcome | Response |
|---|---|
| Cash order placed | `303` to `/orders/{publicId}` |
| Card order placed | `303` to the provider URL (Stripe `https://checkout.stripe.com/…` or `/payment/simulated/{sessionId}`) |
| Same token posted again | `303` to the same target as the first post; no new order |
| Unknown or missing token | 200, checkout page again with the cart as it is now; nothing created |
| Refused (steps 3-6) | 200, checkout page again: the typed values kept, each field error in `<p id="{field}-error" class="field__error" role="alert">` under its field, the input with `aria-invalid="true"` and `aria-describedby="{field}-error"`, the first wrong field with `autofocus`; line marks on the summary; the step 3 or 6 message in a `role="alert"` box above the form |

### Background request (`X-Requested-With: fetch`, `Accept: application/json`)

```json
// 200 OK: placed (or the same token again)
{ "ok": true, "redirect": "/orders/2f1c…" }

// 422 Unprocessable Content: refused, nothing created
{ "ok": false,
  "message": "Enter your name (2 to 80 characters).",
  "fieldErrors": { "name": "Enter your name (2 to 80 characters).",
                   "mobile": "Enter a UAE mobile number, e.g. 0501234567 or +971501234567." },
  "lineErrors": [ { "dishId": 7, "message": "Sorry, only 3 left." } ],
  "cartEmpty": false,
  "cart": { "totalText": "30.00 AED", "itemCount": 1, "itemsText": "1 item",
            "label": "Cart: 1 item · 30.00 AED" } }

// 422 Unprocessable Content: unknown or already-expired one-time token, nothing created
{ "ok": false, "redirect": "/checkout" }

// 503 Service Unavailable: card provider unreachable, nothing created
{ "ok": false, "message": "Card payment is unavailable right now. Please choose cash on delivery." }
```

- `message` is the first problem in the check order above. For an empty cart it is
  `Your cart is empty.` and `cartEmpty` is `true`.
- `cart` (added during implementation, 2026-12-18) carries the total and the header summary
  without the refused lines, so the page shows the same numbers as the plain path's reloaded page.
- `checkout.js`:
  - on 200, or on 422 with a `redirect` (old token), `location.assign(redirect)`;
  - on 422 or 503, shows the errors the same way as the plain path, moves focus to the first
    wrong field, and keeps the typed values (it never clears the form);
  - on a non-JSON answer, falls back to `form.submit()`;
  - on a network error, shows the 001 offline toast.
- While waiting, the button shows `Placing order…` with `aria-busy="true"` and is disabled. A
  second press does nothing (FR-038).

## `GET /orders/{publicId}`: confirmation page

- `publicId` must be a canonical UUID (`[0-9a-f]{8}-[0-9a-f]{4}-…`, 36 characters) of an
  existing order. Otherwise there is **one** answer: **404** with the friendly page and the text
  `Order not found.` This covers `/orders/12`, `/orders/FB-0012`, a changed character, an
  upper-case or unknown UUID, and a well-formed but missing one. Nothing in the answer shows
  whether an order exists (FR-016, SEC-4).
- The page shows:
  - the heading `Order FB-0007`;
  - the status as a pill with the **customer label** only (`Received`, `Waiting for payment`,
    `Being prepared`, `On the way`, `Delivered`, `Cancelled`; FR-019a);
  - the payment method (`Cash on delivery` / `Card`) and whether it is paid (`Paid` /
    `Not paid`);
  - the time placed (`18 Dec 2026, 14:05 Dubai time`);
  - the lines (name, quantity, unit price, line total, all from the order's **copied** values)
    and the total;
  - the name, mobile (`+971501234567`) and delivery address, escaped as text.
- A `notice--private` box says to keep the link private and safe (FR-020; wording below).
- The flash `paymentMessage` (`We could not confirm your payment.`) is shown in a `role="alert"`
  box when it is set.
- `<meta name="robots" content="noindex">`. The response header `Referrer-Policy: same-origin`
  is set on all pages (research R12).

## `GET /payment/return?session_id=…`

- Unknown `session_id` (for example `cs_test_fake`): 200, "payment not confirmed" page with
  `We could not confirm your payment.` and a "Back to the menu" button. No order changes
  (FR-025).
- Known order: the gateway is asked directly.
  - `PAID`: the order becomes NEW and paid (idempotent), then `303` to `/orders/{publicId}`
    (FR-024, FR-027).
  - Not paid, and this browser session placed the order (`pendingCardOrder`): `303` to
    `/orders/{publicId}` with the flash `We could not confirm your payment.` The order is
    unchanged.
  - Not paid, and another session (or none): 200 "payment not confirmed" page, with no redirect
    and no order data.
  - `PAID` always redirects to the order, so a customer whose session timed out while paying
    still reaches it.
  - Provider unreachable: the same as not paid. The order stays AWAITING_PAYMENT; the webhook
    or the 30-minute job settles it later.

## `GET /payment/cancel?order={publicId}`

- Unknown or malformed `order`: 404 `Order not found.`
- The order is not AWAITING_PAYMENT (already paid or cancelled): `303` to `/orders/{publicId}`
  with no change.
- The gateway says `PAID`: the order is marked paid, then `303` to `/orders/{publicId}`.
- The provider cannot be reached: `303` to `/orders/{publicId}` with no change; the 30-minute
  job settles it later.
- Otherwise:
  1. expire the provider session;
  2. CANCELLED and not paid, with the stock returned;
  3. if this session placed the order, refill this session's cart (FR-030);
  4. `303` to `/checkout` with the flash `Payment failed. Try another card or choose cash on
     delivery.` (FR-028).
- A session that did not place the order gets no cart refill and no filled-in details. The
  order is still cancelled, because whoever has the private link may cancel its unpaid payment,
  the same as pressing Cancel on Stripe.

## `POST /payment/webhook`

- The body is read raw. `Stripe-Signature` is checked against `FRESHBITE_STRIPE_WEBHOOK_SECRET`.
  - Missing or invalid signature, or a stale timestamp: **400**, no change, and a log line
    without the body.
- `checkout.session.completed` with `payment_status = "paid"`: `markPaid(sessionId)`, then
  **200**. An unknown session id also gets 200 (nothing to do) and a log line.
- Any other event type: **200**, ignored.
- No webhook secret configured: **404**.
- This is the **only** route with CSRF switched off (`csrf.ignoringRequestMatchers`, for
  `POST /payment/webhook` only). It needs no login.

## Practice payment page (simulated gateway only)

- `GET /payment/simulated/{sessionId}`:
  - a banner `Practice payment: no real money is taken.`;
  - the heading `Pay for order FB-0007` and the amount `160.00 AED`;
  - the button `Pay 160.00 AED (practice)` (a form to `…/pay`) and the button
    `Cancel payment` (a form to `…/cancel`), both with CSRF;
  - **no input fields** apart from the hidden `_csrf`.
- An unknown, expired or already used session shows the "payment not confirmed" page
  (`We could not confirm your payment.`) and cannot be paid (FR-028, FR-040).
- When `FRESHBITE_STRIPE_SECRET_KEY` is set, these routes do not exist: **404** (the paths are
  still permitted in the security configuration, but no page answers them).

## Cart page change (001)

- In the summary card, the disabled button `Go to checkout (opens with the checkout feature)`
  and the note `Checkout opens with the next feature. Cash on delivery or card.` are replaced by
  a primary link button `Go to checkout` to `/checkout`. It is shown only when the cart has at
  least one orderable line (FR-001); the note becomes `Cash on delivery or card.`

## Error pages

No error page shows technical details (SEC-7). The existing `error/403.html`, `error/404.html`,
`error/500.html` and `error.html` are reused. `Order not found.` gets its own view,
`order/not-found.html`, with status 404 and the same layout, so the generic 404 wording is not
used for orders. A 400 (tampered payment method) uses `error.html`.

## Security configuration (additions to `SecurityConfig`)

```java
.requestMatchers(HttpMethod.GET, "/checkout", "/orders/*", "/payment/return",
                 "/payment/cancel", "/payment/simulated/*").permitAll()
.requestMatchers(HttpMethod.POST, "/checkout", "/payment/simulated/*/pay",
                 "/payment/simulated/*/cancel", "/payment/webhook").permitAll()
// csrf: ignoringRequestMatchers(POST "/payment/webhook") only
// headers: referrerPolicy(SAME_ORIGIN)
// everything else: denyAll (unchanged)
```

## Screen text not in requirements

This wording is proposed and **needs the product owner's OK**, as the 001 screen text did.
Messages from `docs/REQUIREMENTS.md` are not repeated here; see
[data-model.md](../data-model.md#exact-messages-used-by-this-feature).

| Where | Text |
|---|---|
| Checkout heading / sections | `Checkout` · `Your details` · `Payment` · `Your order` |
| Labels | `Name` · `Mobile number` (hint `e.g. 0501234567`) · `Delivery address` |
| Payment choices | `Cash on delivery` · `Card` (with the small text `Pay securely on Stripe's page.`; with the simulated gateway: `Practice payment page (no real card).`) |
| Buttons | `Place order` · `Placing order…` · `Go to checkout` · `Back to cart` · `Browse the menu` · `Back to the menu` |
| Confirmation | heading `Order FB-0007` · `Thank you! We have your order.` (NEW) / `Waiting for your payment.` (AWAITING_PAYMENT) / `This order was cancelled.` (CANCELLED) · `Placed` · `Payment` · `Paid` / `Not paid` · `Deliver to` · `Total` |
| Keep-private note (FR-020) | `Keep this link private and safe: anyone who has it can see your delivery details, and it is the only way back to your order.` |
| Practice page | `Practice payment: no real money is taken.` · `Pay for order FB-0007` · `Pay 160.00 AED (practice)` · `Cancel payment` |
| Payment not confirmed page | heading `Payment not confirmed` + the F4 message |
