# Feature Specification: Menu and Cart (F1, F2)

**Feature Branch**: `001-menu-and-cart` (spec directory name; no git branch was created)

**Created**: 2026-12-16

**Status**: Draft

> **Changed by 006** (specs/006-menu-search-and-login-checkout, approved C-1, C-2, C-3, C-7, C-8,
> 2026-12-21): the menu now has a dish search box and category chips ("All · Mains · Sandwiches ·
> Desserts · Drinks") that filter the dish grid in place instead of jumping to a `#cat-…` section;
> FR-022 no longer rules out search and filters. Each category keeps its heading and grid. Dish
> cards have a larger square photo with the price and a pill "Add" button side by side, and the
> main colour is deep green. The sample menu has 28 dishes, each with a free-licence stock photo.
> The cart shows "65.00 AED / plate", a bin icon to remove a line, and an "Order summary" card
> with a "Checkout" button. The cart, quantity and stock rules below still apply.

> **Changed by 007** (specs/007-menu-card-quantity-stepper, approved C-1, C-2, 2026-12-21): after a
> successful Add the dish card shows "− [n] +" in place of "+ Add"; there is no "Added ✓" any more.
> The toast "[item] added to your cart." still appears for the first Add only. `+` and `−` change
> the cart from the card (`−` at 1 removes the dish), `+` is greyed out at the stock left or 20, and
> without JavaScript the same buttons are forms that return to the same filtered menu. Where this
> spec says "Added ✓" below, read "− 1 +".

> **Changed by 008** (specs/008-staff-add-dish-photo, approved C-1 to C-4, 2026-12-29): staff can
> upload a photo for any dish. An uploaded photo comes first, before the sample photo, on the menu
> card, in search results and on the cart line; without one, the sample photo or the category
> placeholder is shown as before. The photo address is `/dish-photos/{id}?v=…`.

**Input**: User description: "FreshBite menu and cart: features F1 and F2 in docs/REQUIREMENTS.md.
Anyone sees visible dishes grouped by category with name, description and price in AED;
sold-out dishes show "Sold out" with no Add button; hidden dishes don't appear.
Visitors keep a cart in their session: add, change quantity, remove, see the total.
Rules: 1 to 20 of each dish, never more than the stock left, only visible and available dishes,
the cart stores only dish ids and quantities, prices and totals always come from the database.
Use the exact messages and examples from F1 and F2.
Out of scope: search, filters, saving the cart between devices."

**Source requirements**: `docs/REQUIREMENTS.md` sections F1 (Menu), F2 (Cart), R-1 (Money),
SEC-3, SEC-6, SEC-7, USE-1 to USE-3, PERF-1. Where this spec and the requirements disagree,
the requirements win.

## Clarifications

### Session 2026-12-16

- Q: How should the cart page show a line whose dish became hidden or sold out, or whose
  quantity is now above the stock left? → A: Keep the line, mark it with the F2 message
  ("Sorry, [item] is not available right now." or "Sorry, only N left."), and leave it out of the
  total and header count until the visitor fixes or removes it (FR-023).
- Q: When a price or total is 1,000 AED or more, should it be shown with a comma for thousands
  (`1,300.00 AED`) or without one (`1300.00 AED`)? → A: With a comma for thousands, on every page
  (`65.00 AED`, `1,300.00 AED`, `10,000.00 AED`), matching the F8 example (FR-003).
- Q: After a visitor presses Add on the menu, where should they end up, and should they see a
  confirmation? → A: They stay on the menu at the same dish; the header item count and total
  update; no extra message (FR-009). *Superseded 2026-12-18 by UI-7 (docs/REQUIREMENTS.md
  v1 + Look and feel): the page does not reload or move, the button shows "Added ✓" and the
  confirmation "[item] added to your cart." appears for 3 seconds.*
- Q: How long should a visitor's cart last when they stop using the site? → A: 30 minutes
  without activity (same as F6), or when the browser session ends (FR-008).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Browse the menu (Priority: P1)

Anyone, logged in or not, opens the menu and sees the dishes FreshBite is selling, grouped by
category (Mains, Sandwiches, Desserts, Drinks). Each dish shows its name, a short description and
its price in AED. Dishes that are sold out are still listed but say "Sold out" and cannot be
added. Dishes that staff have hidden do not appear at all.

**Why this priority**: today customers ask on the phone or WhatsApp what is available. A correct
menu with live prices and stock is the first thing every customer needs, and it delivers value
on its own (customers can see what to order by phone) even before the cart exists.

**Independent Test**: load the menu with the sample dishes and check what is shown, what is not
shown, the prices and which dishes have an Add button.

**Acceptance Scenarios**:

1. **Given** Koshari is visible, in Mains, priced 65.00 with stock 30, **When** anyone opens the
   menu, **Then** Koshari appears under Mains with its description, the price `65.00 AED` and an
   Add button.
2. **Given** Hawawshi is visible with stock 0, **When** anyone opens the menu, **Then** Hawawshi
   appears with the text "Sold out" and no Add button.
3. **Given** a dish is hidden (any stock), **When** anyone opens the menu, **Then** the dish does
   not appear anywhere on the menu.
4. **Given** no dish is visible, **When** anyone opens the menu, **Then** the page shows "Our menu
   is being updated. Please check back soon." and no categories.
5. **Given** a category has no visible dishes, **When** anyone opens the menu, **Then** that
   category heading is not shown.
6. **Given** staff changed a dish's price, **When** the menu is opened again, **Then** the new
   price is shown.

---

### User Story 2 - Build a cart and see the total (Priority: P2)

A visitor adds dishes to a cart that lives in their browser session, opens the cart, changes the
quantity of a line, removes a line and sees the line totals and the cart total. A small summary in
the page header always shows the number of items and the total.

**Why this priority**: the cart is required before checkout (F3) can exist, but it depends on the
menu (Story 1).

**Independent Test**: from the menu, add 2 × Koshari and 1 × Basbousa, open the cart and check the
lines and the total `160.00 AED`; then change and remove lines and check the totals again.

**Acceptance Scenarios**:

1. **Given** an empty cart, **When** the visitor adds Koshari (65.00) twice and Basbousa (30.00)
   once, **Then** the cart shows Koshari × 2 = `130.00 AED`, Basbousa × 1 = `30.00 AED`, total
   `160.00 AED`, and the header shows 3 items and `160.00 AED`. After each Add the page does not
   reload or move, the button shows "Added ✓" and "[item] added to your cart." appears (UI-7).
2. **Given** Koshari × 2 in the cart, **When** the visitor changes the quantity to 3, **Then** the
   line shows 3 and the total is recalculated.
3. **Given** Koshari × 2 and Basbousa × 1 in the cart, **When** the visitor removes Basbousa,
   **Then** only Koshari remains and the total is `130.00 AED`.
4. **Given** Koshari × 2 in the cart and staff then change Koshari's price to 70.00, **When** the
   visitor opens the cart, **Then** the line shows 70.00 and `140.00 AED`.
5. **Given** the cart is empty, **When** the visitor opens it, **Then** the page shows
   "Your cart is empty." and a link back to the menu.
6. **Given** Koshari × 2 and Basbousa × 1 in the cart and staff then hide Basbousa, **When** the
   visitor opens the cart, **Then** the Basbousa line is still listed and marked "Sorry, Basbousa
   is not available right now.", the total is `130.00 AED` and the header shows 2 items.
7. **Given** Koshari × 6 in the cart and the stock left then drops to 5, **When** the visitor opens
   the cart, **Then** the Koshari line still shows 6, is marked "Sorry, only 5 left.", and is left
   out of the total; **When** the visitor changes it to 5, **Then** the mark goes away and the line
   counts in the total again.

---

### User Story 3 - Wrong or impossible quantities are refused (Priority: P2)

Whatever the visitor types or sends, the cart never holds a quantity outside 1 to 20, never more
than the stock left, and never a hidden or sold-out dish. When something is refused, the visitor
sees one clear message and the cart stays exactly as it was.

**Why this priority**: these rules protect stock and prices for every later feature (checkout,
payment, reports). They are part of the same release as Story 2.

**Independent Test**: send each wrong input from the "When it goes wrong" table in F2 (including
values edited outside the page) and check the message and that the cart is unchanged.

**Acceptance Scenarios**:

1. **Given** Koshari × 2 in the cart, **When** the visitor sets the quantity to 0, 21, -1, "abc",
   "2.5" or an empty value, **Then** the message "Choose 1 to 20." is shown and the cart is
   unchanged.
2. **Given** Koshari × 2 in the cart, **When** a quantity of 999 is sent by editing the page in
   the browser, **Then** the server refuses it with "Choose 1 to 20." and the cart is unchanged.
3. **Given** Koshari has 5 left, **When** the visitor asks for 6, **Then** the message "Sorry, only
   5 left." is shown and the cart is unchanged.
4. **Given** Koshari has 5 left and the cart already holds Koshari × 5, **When** the visitor adds
   one more Koshari, **Then** the message "Sorry, only 5 left." is shown and the cart is unchanged.
5. **Given** the cart already holds Koshari × 20 and stock is 30, **When** the visitor adds one
   more Koshari, **Then** the message "Choose 1 to 20." is shown and the cart is unchanged.
6. **Given** Hawawshi is sold out, **When** an add request for Hawawshi reaches the server (for
   example from a page opened before it sold out), **Then** the message "Sorry, Hawawshi is not
   available right now." is shown and the cart is unchanged.
7. **Given** a dish is hidden, **When** an add request for it reaches the server, **Then** the
   message "Sorry, [dish name] is not available right now." is shown and the cart is unchanged.
8. **Given** any cart, **When** a request tries to send a price or total, **Then** it is ignored;
   prices and totals shown are always the current database prices.

---

### Edge Cases

- Amounts of 1,000 AED or more show a comma for thousands: 20 × Koshari shows a line total of
  `1,300.00 AED` (FR-003).
- Quantity exactly 1 and exactly 20 are accepted; 0 and 21 are refused with "Choose 1 to 20.".
- Quantity equal to the stock left is accepted; one more than the stock left is refused with
  "Sorry, only N left.".
- When a quantity is both outside 1 to 20 and above the stock left (for example 21 with 5 left),
  "Choose 1 to 20." is shown (the range check comes first).
- Adding a dish already in the cart adds to the existing line; the combined quantity must still
  be 1 to 20 and not above the stock left.
- Spaces before and after a typed quantity are ignored; anything else that is not a whole number
  ("2.5", "1e2", "abc", "") is refused with "Choose 1 to 20.".
- A request for a dish id that does not exist on the menu at all changes nothing in the cart and
  shows a "not found" page without technical details.
- Removing a dish that is not in the cart changes nothing and shows no error.
- A form sent without the anti-forgery (CSRF) token is refused and the cart is unchanged.
- A dish in the cart becomes hidden or sold out after it was added: the cart page keeps the line,
  marks it "Sorry, [item] is not available right now." and leaves it out of the total and the
  header count (FR-023).
- The stock left drops below a line's quantity after it was added (for example 6 in the cart, 5
  left): the cart page keeps the line at 6, marks it "Sorry, only 5 left." and leaves it out of
  the total and the header count until the visitor lowers the quantity or removes the line
  (FR-023).
- The visitor's session ends (the browser session ends, or 30 minutes pass without activity): the
  cart is gone and the next visit starts with "Your cart is empty." This is expected because the
  cart is not saved between sessions or devices (FR-008).

## Requirements *(mandatory)*

### Functional Requirements

**Menu (F1)**

- **FR-001**: The menu MUST be open to everyone, without logging in.
- **FR-002**: The menu MUST show only visible (active) dishes, grouped under the categories
  Mains, Sandwiches, Desserts and Drinks, in that order. A category with no visible dishes MUST
  NOT be shown.
- **FR-003**: Each dish on the menu MUST show its name, short description and price in the format
  `65.00 AED`: 2 decimals, a comma between thousands, followed by " AED" (for example
  `65.00 AED`, `1,300.00 AED`, `10,000.00 AED`). The same format MUST be used for every price,
  line total and cart total on every page.
- **FR-004**: A visible dish with stock 0 MUST show "Sold out" and MUST NOT have an Add button.
- **FR-005**: Hidden dishes MUST NOT appear on the menu, whatever their stock.
- **FR-006**: When no dish is visible, the menu MUST show "Our menu is being updated. Please check
  back soon."
- **FR-007**: Prices and stock on the menu MUST be the current stored values every time the menu
  is shown.

**Cart (F2)**

- **FR-008**: Each visitor MUST have their own cart, kept for the length of their browser session.
  The session, and the cart with it, MUST end after 30 minutes without activity (the same limit
  as F6) or when the browser session ends. No visitor can see or change another visitor's cart.
- **FR-009**: Visitors MUST be able to add a dish from the menu (the Add button adds 1), change a
  line's quantity, and remove a line. With JavaScript on, these actions MUST run in the
  background: the page MUST NOT reload or scroll by itself, the header item count and total MUST
  update, and a successful add MUST show "Added ✓" on the button and the confirmation
  "[item] added to your cart." for 3 seconds (UI-7, UI-8). A refusal shows the FR-013 message in
  the same place and changes nothing. With JavaScript off, the same forms post and redirect back
  to the menu or the cart page (never to an `#anchor`) and show the same messages.
- **FR-010**: The cart MUST store only dish ids and quantities. It MUST NOT store prices, names or
  totals.
- **FR-011**: Every time the cart or header summary is shown, each line's price MUST be read from
  the stored menu prices, and line totals and the cart total MUST be calculated by the server.
  Any price or total sent by the browser MUST be ignored.
- **FR-012**: The page header MUST show the number of items in the cart (the sum of the
  quantities of lines that are not marked under FR-023) and the cart total in the format
  `160.00 AED`.
- **FR-013**: Every add and quantity change MUST be checked on the server, whatever the page
  allowed, in this order:
  1. The dish exists, is visible and has stock above 0; otherwise show "Sorry, [item] is not
     available right now." with the dish's name.
  2. The resulting quantity of that dish in the cart is a whole number from 1 to 20; otherwise
     show "Choose 1 to 20."
  3. The resulting quantity is not more than the stock left; otherwise show "Sorry, only N left."
     where N is the stock left.
- **FR-014**: When any check in FR-013 fails, the cart MUST stay exactly as it was before the
  request.
- **FR-015**: Setting a quantity to 0 MUST be refused with "Choose 1 to 20."; removing a line is a
  separate action.
- **FR-016**: An empty cart MUST show "Your cart is empty." with a link to the menu.
- **FR-017**: Messages MUST use the exact wording from F1 and F2 in `docs/REQUIREMENTS.md`
  ("Our menu is being updated. Please check back soon.", "Choose 1 to 20.", "Sorry, only N
  left.", "Sorry, [item] is not available right now.").
- **FR-018**: Adding to the cart MUST NOT reserve or reduce stock. Stock is reduced only when an
  order is placed (F3).

**Security, usability and errors (apply to both)**

- **FR-019**: Every cart form (add, change quantity, remove) MUST be refused if it is sent without
  a valid anti-forgery (CSRF) token (SEC-3).
- **FR-020**: Error pages MUST NOT show technical details such as stack traces or database
  queries (SEC-7).
- **FR-021**: The menu and cart pages MUST work on a phone screen 375 px wide with no sideways
  scrolling, tap targets of at least 44 px, a visible label on every quantity input, and full use
  with the keyboard (USE-1, USE-3).
- **FR-022**: Out of scope for this feature: search, filters, staff photo uploads, and saving the
  cart between devices or sessions.

**Lines that became unavailable (clarified 2026-12-16)**

- **FR-023**: Each time the cart is shown, every line MUST be checked against the current dish
  data. A line whose dish is now hidden or has stock 0 MUST stay in the cart, be marked "Sorry,
  [item] is not available right now.", and be left out of the cart total and the header count. A
  line whose quantity is now above the stock left MUST stay in the cart unchanged, be marked
  "Sorry, only N left." (N = stock left), and be left out of the cart total and the header count.
  The cart MUST NOT change these lines by itself; the visitor removes the line or lowers the
  quantity (FR-013 applies). A marked line counts again as soon as it passes all checks again.

### Key Entities

- **Dish (menu item)**: something FreshBite sells. Has a name, short description, category (one
  of Mains, Sandwiches, Desserts, Drinks), price in AED (0.01 to 10,000.00, 2 decimals), stock
  (whole number 0 to 10,000) and a visible/hidden flag. Staff manage dishes in F5; this feature
  only reads them.
- **Cart**: belongs to one visitor's browser session. Holds a list of lines.
- **Cart line**: a dish id and a quantity (1 to 20). Its name, unit price and line total are looked
  up from the dish each time the cart is shown; they are never stored in the cart.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: With 50 shoppers using the site at once, the menu appears in under 2 seconds
  (PERF-1).
- **SC-002**: In 100% of tests, the cart total equals the sum of (current stored price × quantity)
  for every line not marked under FR-023, including after a price change; example: 2 × Koshari
  + 1 × Basbousa = `160.00 AED`.
- **SC-003**: 0 hidden dishes appear on the menu, and 0 sold-out or hidden dishes can be added to
  the cart, including through requests edited outside the page.
- **SC-004**: 100% of refused cart requests show the exact F2 message and leave the cart unchanged.
- **SC-005**: A first-time visitor on a phone can find a dish, add it and see the cart total in
  under 1 minute, with no sideways scrolling at 375 px wide.
- **SC-006**: Every acceptance scenario, edge case and "When it goes wrong" line of F1 and F2 is
  covered by an automated test that passes.

## Assumptions

- Categories are shown in the order Mains, Sandwiches, Desserts, Drinks; inside a category, dishes
  are listed by name A to Z.
- The Add button on the menu adds a quantity of 1; larger quantities are set on the cart page.
- "Number of items" in the header is the sum of the quantities (2 × Koshari + 1 × Basbousa shows
  3 items).
- The empty-cart message reuses the F3 wording "Your cart is empty."
- A stock check when adding is a courtesy check only. The final, locked stock check happens when
  the order is placed (F3), so two visitors can both have the last portion in their carts.
- A dish id that does not exist is treated as a bad request: "not found" page, cart unchanged. F2
  gives no exact message for it because it can only happen when a request is edited by hand.
- Until staff screens exist (F5), dishes come from fake sample data for local runs, including
  Koshari (Mains, 65.00 AED, stock 30), Hawawshi (stock 0) and Basbousa (Desserts, 30.00 AED).
- Sample dish images are allowed; staff photo uploads are not part of this feature.
- Staff can hide dishes but cannot delete them in version 1 (F5), so every dish id in a cart
  still exists; a marked line can always show the dish's name.
- What happens if the visitor goes to checkout with a marked line is decided in F3 ("[item] is no
  longer available."), not here.
- If a visitor logs in later (F6), whether the session cart is kept is decided in F6, not here.
- This spec covers two features (F1 and F2) because the user asked for them together.
  `CLAUDE.md` asks for one feature per change, so planning and delivery can still ship F1 first
  and F2 second.
