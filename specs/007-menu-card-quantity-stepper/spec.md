# Feature Specification: Quantity Buttons on the Dish Card after Add

**Feature Branch**: `007-menu-card-quantity-stepper` (spec directory name; no git branch was
created, work continues on the current branch until you choose otherwise)

**Created**: 2026-12-21

**Status**: Draft (changes C-1 and C-2 approved by the product owner on 2026-12-21 and written
into `docs/REQUIREMENTS.md`, F2, UI-6 and UI-7)

**Input**: User description: "add + and - buttons after add to cart is clicked". A screenshot of
the menu was attached: dish cards "Kofta with Rice" (70.00 AED per plate) and "Koshari"
(65.00 AED per plate), each with a green pill "+ Add" button in the bottom-right corner.

**Source requirements**: `docs/REQUIREMENTS.md` F1 (Menu), F2 (Cart), UI-6 (Dish card),
UI-7 (Add without reload), UI-9 (Motion), USE-1 to USE-3.

**Builds on**: `specs/001-menu-and-cart` (dish cards, cart rules and messages) and
`specs/006-menu-search-and-login-checkout` (current card look, search and category chips).

### This request changes the agreed requirements

The constitution says that when a request and `docs/REQUIREMENTS.md` disagree, work stops and the
product owner decides. These parts of the request change the current requirements. Both were
approved by the product owner on 2026-12-21 and written into `docs/REQUIREMENTS.md` (F2, UI-6,
UI-7):

| # | Current requirement | What this spec asks for instead |
|---|---|---|
| C-1 | UI-6: every dish card that is not sold out has a pill "+ Add" button | A dish that is already in the cart shows a quantity control `− [n] +` in place of the Add button, where n is the number in the cart (User Stories 1 and 2) |
| C-2 | UI-7: after a successful Add, the button shows "Added ✓" for 1.5 seconds | After a successful Add, the button turns straight into the quantity control showing 1. The header pulse and the "[item] added to your cart." toast stay as they are. "Added ✓" is no longer shown on the menu (User Story 1) |

Nothing else changes: the cart page (UI-8), the cart rules and messages (F2), and the way the
server checks every quantity stay exactly as they are.

## Clarifications

### Session 2026-12-21

- Q: What does `−` do when the quantity on the card is 1? → A: It takes the dish out of the cart,
  and the card shows "+ Add" again (User Story 2 scenario 3, FR-005).
- Q: Are changes C-1 (quantity control in place of Add) and C-2 (no "Added ✓"; the button turns
  straight into `− 1 +`) approved? → A: Yes, both approved and written into
  `docs/REQUIREMENTS.md` (F2, UI-6, UI-7).
- Q: When a visitor taps `+` several times quickly, should every tap count, or should taps made
  while the previous change is being saved be ignored? → A: Every tap counts. The card number
  changes at once with each tap, the changes are saved one after another, and if the server
  refuses one, the card shows the message and goes back to what the cart really holds (FR-014).
- Q: When the quantity on a card reaches the portions left in stock, should `+` be greyed out at
  once? → A: Yes. `+` is greyed out at the stock left or at 20, whichever comes first; the
  server's "Sorry, only N left." still covers stock that drops after the page was loaded (FR-006).
- Q: What exact words should a screen reader say for the quantity on a card, and may they go into
  UI-6? → A: "[item] in cart: [n]" (for example "Koshari in cart: 2"), added to UI-6 in
  `docs/REQUIREMENTS.md` (FR-010).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Add a dish and see its quantity on the card (Priority: P1)

A visitor presses "+ Add" on Koshari. The page does not move. Instead of the Add button, the card
now shows `− 1 +`, so the visitor can see at a glance that Koshari is in the cart and how many.
The header shows `1 item · 65.00 AED` with its short pulse, and the toast
"Koshari added to your cart." appears, as today.

**Why this priority**: it is the request itself. Without it, the + and − buttons have nowhere to
appear, and today the visitor gets no lasting sign on the card that the dish is in the cart.

**Independent Test**: open the menu with an empty cart, press Add on one dish, and check that this
card (and only this card) now shows `− 1 +`, the header shows 1 item, and the page has not moved.

**Acceptance Scenarios**:

1. **Given** an empty cart and Koshari halfway down the menu, **When** the visitor presses
   "+ Add" on Koshari, **Then** the Koshari card shows `− 1 +` in the place of the Add button,
   the header shows `1 item · 65.00 AED`, the toast "Koshari added to your cart." appears for
   3 seconds, and the page stays exactly where it was.
2. **Given** the visitor has added Koshari, **When** they reload the menu, open it again later in
   the same visit, or search or filter by category, **Then** the Koshari card still shows `− 1 +`,
   and the other cards still show "+ Add".
3. **Given** the Add request is on its way, **When** the visitor looks at the button, **Then** it
   shows "Adding…" and cannot be pressed twice (as today).
4. **Given** Koshari has just been hidden or sold out by staff, **When** the visitor presses Add,
   **Then** the card shows "Sorry, Koshari is not available right now." in the danger colour,
   the button stays "+ Add", and the cart is unchanged.

---

### User Story 2 - Change the quantity from the dish card (Priority: P1)

The visitor wants two Koshari. They press `+` on the Koshari card and it shows `− 2 +`; the header
total goes to `130.00 AED`. They change their mind and press `−`; it shows `− 1 +` again. They do
not have to open the cart page to change how many they want.

**Why this priority**: the + and − buttons are the point of the request; Story 1 only makes room
for them.

**Independent Test**: with Koshari in the cart at 1, press `+` twice and `−` once on its card,
then open the cart page: Koshari shows 2 and the total is `130.00 AED`.

**Acceptance Scenarios**:

1. **Given** Koshari is in the cart at 1, **When** the visitor presses `+` on its card, **Then**
   the card shows `− 2 +`, the header shows `2 items · 130.00 AED` with its pulse, and the page
   does not move.
2. **Given** Koshari is in the cart at 2, **When** the visitor presses `−`, **Then** the card shows
   `− 1 +` and the header shows `1 item · 65.00 AED`.
3. **Given** Koshari is in the cart at 1, **When** the visitor presses `−`, **Then** Koshari is
   taken out of the cart, the card shows "+ Add" again, the header shows the new count and total
   (an empty cart shows as it does today), and the page does not move.
4. **Given** Koshari is in the cart at 20 and more than 20 are left, **When** the visitor looks at
   the card, **Then** `+` is greyed out and cannot be pressed; if 21 is sent anyway, the server
   answers "Choose 1 to 20." and the cart stays at 20.
5. **Given** Koshari is in the cart at 5 and only 5 are left when the menu is shown, **When** the
   visitor looks at the card, **Then** `+` is greyed out and cannot be pressed; if 6 is sent
   anyway, the server answers "Sorry, only 5 left." and the cart stays at 5.
6. **Given** Koshari is in the cart at 4 and the menu was shown with 10 left, but other customers
   have since bought all but 4, **When** the visitor presses `+`, **Then** the card shows
   "Sorry, only 4 left." in the danger colour, the number goes back to 4 (FR-014), `+` is greyed
   out, and the cart is unchanged.
7. **Given** the visitor changes the quantity on the card, **When** they open the cart page,
   **Then** the cart page shows the same quantity and the total it implies.

---

### User Story 3 - Same buttons without JavaScript and with a screen reader (Priority: P2)

A visitor whose browser has JavaScript turned off, or who uses a screen reader or only a
keyboard, can do everything in Stories 1 and 2.

**Why this priority**: FreshBite's rules (F2, USE-1 to USE-3) require every cart action to work
without JavaScript and for every control to have a clear name. It ships with Stories 1 and 2 but
is listed apart so it is tested on its own.

**Independent Test**: turn JavaScript off, add Koshari, press `+` once, and check that the menu
comes back with `− 2 +` on Koshari and with the same search and category still selected. Then,
with a screen reader, check the names of the buttons and that the new quantity is read out.

**Acceptance Scenarios**:

1. **Given** JavaScript is off and the visitor has searched "kosh", **When** they press `+` on
   Koshari, **Then** the form is sent normally, the visitor lands back on the menu with the same
   search and category, and the Koshari card shows the new quantity.
2. **Given** a screen reader, **When** the visitor moves to the Koshari controls, **Then** the
   buttons are read as "Decrease quantity of Koshari" and "Increase quantity of Koshari" (the same
   names as on the cart page), and the number is read as "Koshari in cart: 2".
3. **Given** the visitor changes the quantity with `+` or `−`, **When** the change succeeds,
   **Then** the new quantity is announced once ("Koshari in cart: 3") without moving the focus
   away from the button they pressed. When the pressed button disappears (Add turning into
   `− 1 +`, or `−` at 1 turning back into "+ Add"), focus moves to the button that took its
   place.
4. **Given** only a keyboard, **When** the visitor tabs through a card, **Then** they reach `−`
   and `+` in that order, each with a visible focus outline, and Enter or Space presses them.

---

### Edge Cases

- **Quick taps on `+` or `−`** (for example three taps in one second): every tap counts. The number
  on the card changes at once with each tap, and the changes are saved one after another, in the
  order tapped. If the server refuses one (for example "Sorry, only 5 left."), the card shows that
  message and the number goes back to what the cart really holds. Taps still waiting at that
  moment are dropped, because they were based on a number that turned out to be wrong, so nothing
  is counted twice.
- **The cart changes in another tab** (for example the visitor removes Koshari on the cart page in
  another tab): the menu card is correct again the next time the menu is loaded. If the visitor
  presses `+` or `−` on an out-of-date card, the server's answer decides, and the card shows what
  the cart really holds afterwards.
- **A dish in the cart becomes sold out or hidden**: its card follows the current rules (sold-out
  card with no controls, or no card at all). The dish stays in the cart until the cart page or
  checkout deals with it, as today.
- **Stock goes down after the menu was loaded**: pressing `+` past the stock now left shows
  "Sorry, only N left.", the number goes back to the quantity really in the cart, and `+` is greyed
  out from then on.
- **Stock goes up after the menu was loaded** (staff restock): `+` stays greyed out at the old stock
  until the menu is loaded again; this is accepted.
- **The session runs out** (the cart is empty again): pressing `+` or `−` on an old card does not
  create a wrong quantity. The old page's security token is refused, which is handled like a
  network error; after a reload the card shows "+ Add". A `+` on a dish that is no longer in the
  cart (for example removed in another tab) changes nothing, and the card shows "+ Add".
- **Network or server error**: the number on the card goes back to the quantity it had at the last
  answer from the server, the taps still waiting are dropped, and the toast
  "Something went wrong. Please try again." appears at the bottom of the screen, as for a failed
  Add today (F2 "When it goes wrong", added to `docs/REQUIREMENTS.md` on 2026-12-21).
- **Logged-in staff** on the menu see the same cards as visitors; nothing about staff changes.
- **Phone at 375 px**: the `− [n] +` control fits in the space of the Add button without sideways
  scrolling, and every button is at least 44 px.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: A dish card that is not sold out MUST show "+ Add" when the dish is not in the cart,
  and the quantity control `− [n] +` in the same place when it is, with n the quantity in the cart
  (change C-1).
- **FR-002**: The card MUST show the right control every time the menu is shown: after a reload,
  after a search, after choosing a category, with JavaScript on or off.
- **FR-003**: After a successful Add, the card MUST switch from "+ Add" to `− 1 +` without reloading
  or moving the page. The header pulse and the toast "[item] added to your cart." with its
  "View cart" link MUST stay as UI-7 describes; "Added ✓" is no longer shown on the menu
  (change C-2).
- **FR-004**: Pressing `+` MUST raise that dish's quantity in the cart by one; pressing `−` MUST
  lower it by one. The card number, the header count and the header total MUST update without
  reloading or moving the page.
- **FR-005**: Pressing `−` when the quantity is 1 MUST take the dish out of the cart and turn the
  control back into "+ Add", without reloading or moving the page.
- **FR-006**: `+` MUST be greyed out and not pressable when the quantity reaches the stock left or
  20 (the F2 limit), whichever comes first, using the stock known when the menu was shown or at the
  latest answer from the server. The stock number itself is not shown on the card. The server
  MUST still check every change exactly as today: 1 to 20, never more than the stock left, never
  a hidden or sold-out dish. A refusal leaves the cart unchanged.
- **FR-007**: A refused change MUST show the exact F2 message on that card, in the danger colour:
  "Choose 1 to 20.", "Sorry, only N left." or "Sorry, [item] is not available right now." The
  number on the card MUST stay at the quantity that is really in the cart.
- **FR-008**: The quantity on the card, on the cart page and in the header MUST always agree once
  each page has its latest answer from the server.
- **FR-009**: With JavaScript turned off, "+ Add", `+` and `−` MUST work as normal forms, and the
  visitor MUST land back on the menu with the same search and category, without being sent to an
  `#anchor`.
- **FR-010**: Each button MUST have a name that says what it does and to which dish, the same
  names as on the cart page ("Decrease quantity of Koshari", "Increase quantity of Koshari"), and
  the quantity MUST be readable as "[item] in cart: [n]" (for example "Koshari in cart: 2", worded
  as in UI-6). After a change, the new quantity MUST be
  announced once. The keyboard focus MUST stay on the button that was pressed; when that button
  disappears, focus MUST move to the control that took its place (after Add, to the new `+`;
  after `−` at 1, to "+ Add"), without moving the page.
- **FR-011**: The `−` and `+` buttons MUST be round, at least 44 px, and look like the cart page
  stepper (UI-8). The control MUST fit in the card's bottom row next to the price at 375 px and
  1280 px, with no sideways scrolling.
- **FR-012**: Any animation of the switch from "+ Add" to `− [n] +` MUST last 150–300 ms and MUST
  be turned off when the visitor's system asks for reduced motion (UI-9).
- **FR-013**: Sold-out cards MUST keep showing "Sold out" with no Add button and no quantity
  control, even when that dish is in the cart.
- **FR-014**: Every tap on `+` or `−` MUST count, even when the visitor taps again before the
  previous change is saved. The number on the card MUST change at once with each tap; the changes
  MUST be saved one after another in the order tapped; and once all of them are answered, the card,
  the header and the cart MUST show the same quantity. A refused change is shown as FR-007 says;
  taps still waiting at that moment MUST be dropped.

### Key Entities

- **Cart line** (existing, unchanged): a dish and its quantity (1 to 20) in the visitor's session.
  The dish card now shows this quantity; nothing new is stored.
- **Dish card** (existing): shows either "+ Add" or the quantity control, decided by whether the
  dish has a cart line.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A visitor can go from 0 to 3 of a dish from the menu in 3 presses (Add, +, +), without
  opening the cart page.
- **SC-002**: The page stays exactly where it is (0 px of movement) after every Add, `+` and `−`
  press, on a phone at 375 px and a desktop at 1280 px.
- **SC-003**: After each press, the card number and the header count and total show the new values
  within 1 second on a normal connection.
- **SC-004**: In 100% of tested cases, the quantity on the card matches the cart page after a
  reload.
- **SC-005**: Every flow in Stories 1 and 2 also works with JavaScript off, and the search and
  category are kept every time.
- **SC-006**: The menu keeps an accessibility score of at least 90 (UI-12), and every new button has
  a 44 px tap target and a name that says which dish it changes.

## Assumptions

- The quantity on the card is changed only with `+` and `−`; it cannot be typed in. Larger changes
  are made on the cart page, which already lets the visitor type a number.
- Pressing `+` or `−` does not show the toast; the toast is kept for the first Add, so it does not
  pop up on every tap. The header pulse still marks each change.
- The stock left is not shown as a number on the menu; it only decides when `+` is greyed out.
  Stock that drops after the menu was loaded is caught by the server's message.
- The existing cart actions (add, change quantity, remove) and their server checks are reused; no
  new cart rules are added.
- The cart page, checkout, the header and the staff pages look and work as before. The only
  change outside the menu is an invisible screen-reader announcement area on customer pages (not
  on staff pages).
- No new user-facing message is needed: `−` at 1 removes the dish and the card simply goes back to
  "+ Add", and the existing F2 messages cover every refusal.
