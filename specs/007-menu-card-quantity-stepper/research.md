# Research: Quantity Buttons on the Dish Card after Add

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Date**: 2026-12-21

The Technical Context has no open "NEEDS CLARIFICATION": the stack is fixed (CLAUDE.md,
constitution III) and the three behaviour questions were answered on 2026-12-21. The decisions
below settle how to build it inside the existing code.

---

## R1. The page draws the right control; the cart decides the numbers

**Decision**:
- `MenuController` reads the visitor's existing cart (`CartController.existingCart`, which never
  creates a session).
- `CartService.view(cart)` already loads every dish in the cart. Each line now also carries
  `maxQuantity`, worked out in `CartService` as `min(20, stock)`, or 0 when the dish is hidden or
  sold out.
- `MenuController` hands a map of dish id → (quantity, maxQuantity) to `MenuService.menu(filter,
  inCart)`. `MenuService` only copies the two numbers into each `MenuDishView`; it applies no rule.
- A dish that is not in the cart gets quantity 0, and the card shows "+ Add".

**Rationale**:
- The 1-20 and stock rules already live in `CartService`. Putting "how many more can be added"
  next to them keeps one owner for the rule (CLAUDE.md: rules in `*Service`).
- The menu only needs `maxQuantity` for dishes that are already in the cart. When Add succeeds,
  the JSON answer brings that dish's `maxQuantity` (R5), so the menu never has to load the stock
  of every dish.

**Alternatives considered**:
- `MenuService` reads the cart itself. Rejected: the `menu` package would then depend on cart
  rules, and the two packages would call each other.
- Put the stock of every dish in the page. Rejected: not needed, and it would show stock numbers
  in the page source that the spec keeps off the card.

## R2. Every tap counts: one request per tap, sent one after another

**Decision**:
- Each card keeps two numbers in the script: `confirmed` (what the last server answer said) and a
  queue of taps (+1 or −1).
- A tap changes the number on the card at once (confirmed plus the waiting taps).
- Requests go one at a time. Each request sends the **whole new quantity**, worked out from
  `confirmed`, not "+1":
  - `/cart/update` with `quantity = confirmed ± 1`;
  - `/cart/remove` when that would be 0;
  - `/cart/add` for the very first one, because `setQuantity` changes only dishes already in the
    cart.
- When the answer comes back:
  - **OK**: `confirmed` becomes the line quantity in the answer, and the next tap is sent.
  - **Refused** (422): the card shows the F2 message and `confirmed` becomes the quantity the
    answer says is really in the cart. The taps still waiting are dropped (spec FR-014).
  - **Network error**: the same, with the existing fallback message.

**Rationale**:
- This follows the answer to clarification Q1 literally: every tap is saved, in order.
- Sending the whole quantity, not "+1", means a request that is repeated or retried can never
  count twice.
- With at most 20 portions per dish, the most requests one card can queue is 20, each a small
  answer.

**Alternatives considered**:
- Merge quick taps into one request (send only the final number). Rejected: when a stock refusal
  falls in the middle, the result differs from "saved one after another" (the spec's FR-014).
- Send "+1" or "−1" to the server. Rejected: a retried request would count twice, and it would
  need a new endpoint.

## R3. Without JavaScript: two small forms that go back to the menu

**Decision**:
- The quantity control is two plain forms on the card, each with the CSRF token, `dishId`, `q` and
  `category`:
  - `−` posts `/cart/update` with `quantity = n − 1`, or `/cart/remove` when n is 1;
  - `+` posts `/cart/update` with `quantity = n + 1`.
- Both forms add `returnTo=menu`. The no-JavaScript `update` and `remove` handlers then send the
  visitor back to the same menu address the Add form already uses, with 303 and no `#anchor`.
  Without `returnTo=menu`, they keep going to `/cart`, as today.
- A refusal is flashed and shown on the dish card, just like a refused Add today (the menu already
  draws `cartError` under the card whose id is `cartErrorDishId`).

**Rationale**: these are the same endpoints and rules as today, with only one new hidden value.
`returnTo` accepts a single fixed word, so it can never redirect anywhere else (no open redirect).

**Alternatives considered**:
- New `/cart/step` endpoints. Rejected: they would repeat rules and responses that already exist.
- Redirect back to the page that sent the form (the `Referer` header). Rejected: it is untrusted
  and can be missing.

## R4. Both controls are in the page; the script only shows one

**Decision**:
- Every card that is not sold out has the Add form **and** the quantity control. The one that
  does not apply has `hidden`. Without JavaScript the server's choice is final; with JavaScript,
  `cart.js` swaps them and changes the number and the hidden `quantity` values.
- The script never builds HTML.
- Focus:
  - after Add succeeds, focus moves to the new `+` button;
  - after `−` at 1, it moves back to "+ Add";
  - otherwise it stays on the button that was pressed.

  Every move uses `focus({ preventScroll: true })`, so the page never moves.

**Rationale**:
- The no-JavaScript markup and the JavaScript markup are exactly the same, so one set of server
  tests covers both.
- There is nothing to escape, because the script changes only text and attributes.
- When the button the visitor pressed disappears, moving focus to the button that takes its place
  is the nearest thing to "focus stays where it was" (spec FR-010).

**Alternatives considered**:
- Build the stepper in JavaScript after Add. Rejected: the markup would be duplicated in JS and
  in the template, and the two could drift apart.

## R5. The JSON answer says how far `+` may go

**Decision**:
- `CartActionResponse.Line` gains `maxQuantity`, from `CartLineView`.
- When the answer's `line` is null (the dish was removed, or never added), the card goes back to
  "+ Add".
- `+` is greyed out when the quantity on the card reaches `maxQuantity`:
  - **Without JavaScript**, the server draws the button `disabled`.
  - **With JavaScript**, the script swaps `disabled` for `aria-disabled="true"`, so the button
    stays in the keyboard order, and ignores presses while it is set. The greyed look uses the
    same tokens as the other disabled buttons.

**Rationale**: the "stock known at the latest answer" in FR-006 comes straight from the server. A
greyed button that keeps keyboard focus matches how the Add button already shows "busy"
(`aria-disabled`).

## R6. What screen readers hear

**Decision**:
- The buttons are named "Decrease quantity of [item]" and "Increase quantity of [item]", the same
  as on the cart page.
- The number is drawn as `<span class="visually-hidden">[item] in cart: </span>3`, so it is read as
  "Koshari in cart: 3" (UI-6).
- After each saved change, the same words are written once into a visually hidden
  `aria-live="polite"` region in the layout (`data-cart-announce`). The toast region is not
  reused: `+` and `−` show no toast.

**Rationale**: the wording is from UI-6, word for word. One region for the whole page means one
announcement per change, never one per card.

## R7. The code goes into `cart.js`

**Decision**: the card stepper is a new section of `static/js/cart.js` (about 120 lines). It
reuses that file's `send`, `updateHeader`, `toast`, `showInlineAlert` and `clearInlineAlert`. The
Add handler loses its "Added ✓" timer and shows the stepper instead.

**Rationale**:
- `cart.js` is loaded on every customer page and already owns all cart requests.
- `menu.js` stays about search and chips, and its rule "never moves the focus" (`MenuScriptTest`)
  stays true for that file.

**Alternatives considered**: put the stepper in `menu.js`. Rejected: the helpers would have to be
copied or made global.

## R8. How it is tested

**Decision**:
- **Server tests (MockMvc)** cover:
  - what each card draws (0, 1, at max, sold-out dish in the cart);
  - names and the "[item] in cart: [n]" text;
  - the no-JavaScript `+`, `−` and `−` at 1, which go back to the same `q` and `category`;
  - refusals flashed on the card;
  - `returnTo` accepting only "menu";
  - `maxQuantity` in every JSON answer.
- **Service tests** cover `maxQuantity` (20 cap, stock below 20, hidden, sold out).
- **Script tests** read `cart.js` as text, as `CartScriptTest` and `MenuScriptTest` do today. They
  check:
  - one request at a time;
  - the whole quantity is sent, never "+1";
  - waiting taps are dropped after a refusal;
  - `preventScroll` is used;
  - nothing is written with `innerHTML`;
  - there is no "Added ✓".
- **By hand**, the quick-tap timing and the screen-reader checks follow
  [quickstart.md](quickstart.md).

**Rationale**:
- These are the project's existing test kinds.
- Running the script in a real or headless browser inside `mvnw verify` would need a new tool (a
  browser driver, or Node in the build), and that needs a written reason and the owner's OK
  (SEC-8).
- The behaviour that matters for safety (limits, stock, refusals) is enforced and tested on the
  server.

**Alternatives considered**: add a JavaScript test runner. Deferred: it is not needed to meet the
spec, and it can be proposed separately.

## R9. Documents that still say "Added ✓"

**Decision**: before any feature code (tasks T003-T004), because the constitution's Governance
says that conflicting documents stop work until they agree again, and that amendments are made in
their own change:
- **CLAUDE.md** line 32: "show 'Added ✓' and a toast" becomes "the card shows `− [n] +` and a
  toast".
- **Constitution VI** (line 122): a PATCH amendment, 1.1.0 → 1.1.1, done with
  `/speckit-constitution`, that drops the "Added ✓" example.
- **specs 001 and 006**: a short "Changed by 007" note, in Polish (T030); they are older specs, not
  governing documents.

**Rationale**: CLAUDE.md and the constitution would otherwise contradict the approved UI-7. The
constitution changes only through its own amendment process.
