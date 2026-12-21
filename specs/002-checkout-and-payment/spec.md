# Feature Specification: Checkout and Card Payment (F3, F4)

**Feature Branch**: `002-checkout-and-payment` (spec directory name; no git branch was created)

**Created**: 2026-12-18

**Status**: Draft

> **Changed by 006** (specs/006-menu-search-and-login-checkout, approved C-4 and C-5, 2026-12-21):
> guest checkout is removed. Only a logged-in customer opens checkout or places an order; a visitor
> is sent to `/login?from=/checkout` and comes back with the cart, and staff get the 403 page.
> Checkout no longer asks for name or mobile: they come from the account and are shown under
> "Delivering to". The address and payment rules below still apply. Where this spec says
> "visitor" places an order, read "logged-in customer".

**Input**: User description: "FreshBite checkout and card payment: features F3 and F4 in
docs/REQUIREMENTS.md.
A visitor with a non-empty cart enters name, UAE mobile number and delivery address, chooses
cash on delivery or card, and places the order.
Rules: name 2-80 characters; mobile 05X then 7 digits (X is 0, 2, 4, 5, 6 or 8), or +9715X
then 7 digits; address 5-300 characters; all checked on the server; totals recalculated from
current prices in AED; placing an order is all or nothing (order, stock, empty cart); two
customers can't both buy the last portion; the order gets a short number like FB-0012 and an
unguessable confirmation link; prices are copied into the order.
Card: the customer pays only on the payment provider's hosted page in AED; we never see or store
card numbers; the order is paid only after our server confirms it with the provider; a
declined or cancelled payment cancels the order and returns the stock; opening the return
address by hand never marks an order paid.
Use the exact messages from F3 and F4. Out of scope: delivery fee, refunds in the website."

**Source requirements**: `docs/REQUIREMENTS.md` sections F3 (Checkout and order confirmation),
F4 (Card payment), R-1 (Money), R-2 (Mobile), R-3 (Order status), R-4 (Cancel returns stock),
R-5 (Price copied), R-6 (Card orders), R-7 (Time), R-8 (Order link), SEC-1, SEC-3 to SEC-7,
PRI-1, PRI-3, REL-1, USE-1 to USE-3, PERF-2, UI-1 to UI-12, and section 9 (Test plan for
payments). Where this spec and the requirements disagree, the requirements win.

**Builds on**: `specs/001-menu-and-cart` (the session cart, its line checks and the header
summary).

## Clarifications

### Session 2026-12-18

- Q: How long may an unpaid card order hold its portions before FreshBite cancels it and returns
  the stock? → A: 30 minutes. After 30 minutes without a confirmed payment the order becomes
  CANCELLED, its quantities go back to stock, and its payment page can no longer be used
  (FR-040).
- Q: After a declined or cancelled card payment, what should the customer's cart contain? → A:
  The cancelled order's dishes and quantities are put back into the cart, checked again against
  the current menu and stock (with the usual F2 marks), so the customer can try another card or
  cash straight away (FR-030).
- Q: At checkout, what happens when a dish has stock left but less than the cart holds (e.g.
  5 × Om Ali, 3 left)? → A: The whole order is refused with the F2 message "Sorry, only 3 left.";
  nothing is created and the stock is unchanged; the checkout page marks that line and the
  customer lowers the quantity and places the order again (FR-012a).
- Q: Should the confirmation page (opened with the private link) also show the customer's name,
  mobile and delivery address? → A: Yes, in full, so the customer can check them; anyone with the
  link sees them, which is why the page tells the customer to keep the link private (FR-019,
  FR-020).
- Q: Apart from 2-80 characters, which characters may a customer's name contain? → A: Letters
  of any alphabet (Latin, Arabic and others), spaces, hyphens, apostrophes and dots, with at least
  2 letters; names made only of digits or symbols are refused with the same F3 message (FR-005).
- Q: How should the order status be worded for the customer on the confirmation page? → A: Plain
  labels only, without the status codes: NEW "Received", AWAITING_PAYMENT "Waiting for payment",
  PREPARING "Being prepared", OUT_FOR_DELIVERY "On the way", DELIVERED "Delivered", CANCELLED
  "Cancelled" (FR-019a). The codes stay the stored status and what staff see (F5).
- Q: Should a mobile number be saved exactly as typed, or always in one standard form? → A:
  Always in the international form: `0501234567` is saved and shown as `+971501234567` (FR-006).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Place a cash-on-delivery order (Priority: P1)

A visitor with dishes in the cart goes to checkout, sees the items and the total, types their
name, UAE mobile number and delivery address, chooses "Cash on delivery" and places the order.
They land on a confirmation page with a short order number, the items, the total and the
status. The kitchen now has the order; the stock is reduced and the cart is empty.

**Why this priority**: this is the reason the website exists: today orders arrive by phone and
WhatsApp and some get lost. A cash order needs no payment provider, so this story alone already
replaces the phone order and can be released on its own.

**Independent Test**: with the sample dishes, fill a cart, check out with valid details and
cash, and check the confirmation page, the stock and the empty cart; then repeat with each kind
of wrong input and with a dish that sold out in between.

**Acceptance Scenarios**:

1. **Given** a cart with 2 × Koshari (65.00) and 1 × Basbousa (30.00), **When** the visitor
   enters "Mona Ahmed", `0501234567`, "12 Al Wasl Rd, Dubai", chooses cash and places the order,
   **Then** a confirmation page shows an order number such as `FB-0007`, the three items with
   their prices, the total `160.00 AED`, payment "Cash on delivery" and the status "Received" (stored as NEW); Koshari stock
   is 2 lower, Basbousa stock 1 lower, and the cart is empty.
2. **Given** an empty cart, **When** the visitor opens checkout or sends the checkout form,
   **Then** they see "Your cart is empty." and no order is created.
3. **Given** a name of 1 character, **When** the order is placed, **Then** the form shows "Enter
   your name (2 to 80 characters)." under the name field, keeps everything the visitor typed,
   and no order is created.
4. **Given** the mobile `0531234567` (03 is not a mobile prefix) or `050123456` (too short),
   **When** the order is placed, **Then** the form shows "Enter a UAE mobile number, e.g.
   0501234567 or +971501234567." and no order is created.
5. **Given** the mobile `  +971501234567  ` with spaces before and after, **When** the order is
   placed, **Then** it is accepted and saved as `+971501234567`; the local form `0501234567` is
   saved and shown the same way, as `+971501234567`.
6. **Given** an address of 4 characters or of 301 characters, **When** the order is placed,
   **Then** the form shows "Enter your delivery address (5 to 300 characters)." and no order is
   created.
7. **Given** Om Ali was in the cart but sold out while the visitor was filling the form,
   **When** the order is placed, **Then** they see "Om Ali is no longer available.", no order is
   created and no stock changes.
8. **Given** the cart holds 5 × Om Ali and only 3 are left when the order is placed, **When** the
   visitor presses "Place order", **Then** they see "Sorry, only 3 left.", no order is created,
   no stock changes, the Om Ali line is marked and its quantity is still 5.
9. **Given** one portion of Om Ali is left and two visitors place an order for it at the same
   moment, **When** both orders are processed, **Then** exactly one order is created; the other
   visitor sees "Om Ali is no longer available." and the stock ends at 0, never below.
10. **Given** the price of Koshari changed from 65.00 to 70.00 after it was added to the cart,
   **When** the order is placed, **Then** the order uses 70.00 (the price at the moment of
   ordering) and the checkout page already showed 70.00 before the visitor confirmed.
11. **Given** an order was placed at 65.00 for Koshari, **When** staff later change the price to
    70.00, **Then** the order and its confirmation page still show 65.00 and the same total.

---

### User Story 2 - Pay by card on the payment provider's page (Priority: P2)

A visitor chooses "Card" at checkout and places the order. They are sent to the payment
provider's secure page, which shows the amount in AED. FreshBite never shows a card field. After
paying they come back to FreshBite's confirmation page, which says the order is paid and NEW
once FreshBite's server has confirmed the payment with the provider.

**Why this priority**: many Dubai customers prefer card, but cash orders already deliver the core
value (Story 1). Card payment adds a provider, more failure cases and stricter security rules, so
it comes second.

**Independent Test**: with the provider's test mode (or the practice payment page when no
provider key is configured), place a card order, pay with the test success card and check that
the order becomes paid and NEW; check the amount the provider received.

**Acceptance Scenarios**:

1. **Given** a cart worth `160.00 AED`, **When** the visitor chooses card and places the order,
   **Then** an order is created as AWAITING_PAYMENT with the stock reduced, and the visitor is
   sent to the provider's payment page asking for exactly 160.00 AED.
2. **Given** the visitor pays with the test card `4242 4242 4242 4242`, **When** they come back,
   **Then** FreshBite asks the provider whether the payment is complete, and only after the
   provider says it is paid does the order become paid and NEW, and the confirmation page shows
   the status "Received".
3. **Given** the test card `4000 0025 0000 3155` that needs an extra bank check, **When** the
   visitor approves the check, **Then** the order becomes paid and NEW.
4. **Given** the visitor paid but closed the browser before coming back, **When** the provider
   tells FreshBite on its own that the payment is complete, **Then** the order still becomes paid
   and NEW.
5. **Given** no payment provider key is configured (local runs), **When** a visitor chooses card,
   **Then** a clearly labelled practice payment page is used instead, with no card field, so the
   whole flow can be tried without a provider account.
6. **Given** the payment provider cannot be reached when the order is placed, **When** the
   visitor chooses card, **Then** they see "Card payment is unavailable right now. Please choose
   cash on delivery.", no order is created, the stock is unchanged and the cart keeps its items.

---

### User Story 3 - Failed, cancelled or faked payments never count as paid (Priority: P2)

A card payment can fail: the card is declined, the customer presses Back or Cancel on the
provider's page, or someone opens FreshBite's "payment finished" address by hand. In every case
the order must not count as paid. A failed or cancelled payment cancels the order and gives the
portions back to the menu.

**Why this priority**: this is what protects the kitchen from cooking unpaid orders and the menu
from showing portions as gone that were never sold. It ships together with Story 2.

**Independent Test**: run the section 9 test plan cases "Declined", "Customer cancels on
Stripe" and "Fake return", and check the message, the order status, the paid flag and the stock.

**Acceptance Scenarios**:

1. **Given** a card order for 2 × Koshari, **When** the visitor pays with the declined test card
   `4000 0000 0000 0002` and gives up, or presses Back/Cancel on the provider's page, **Then** they
   see "Payment failed. Try another card or choose cash on delivery.", the order is CANCELLED and
   not paid, and Koshari's stock goes back up by 2.
2. **Given** a card order that has not been paid, **When** someone opens FreshBite's payment
   return address by hand (for example with a made-up session reference), **Then** the order stays
   unpaid and the page says "We could not confirm your payment."
3. **Given** a card order was cancelled after a failed payment, **When** the visitor goes back to
   the provider's page through the browser history, **Then** that payment page can no longer be
   used to pay.
4. **Given** a card order is still AWAITING_PAYMENT, **When** anyone looks at the order through
   its private link, **Then** its status reads "Waiting for payment", never "Received" or paid.
5. **Given** a card order for 2 × Koshari and 1 × Basbousa failed, **When** the visitor sees
   "Payment failed. Try another card or choose cash on delivery.", **Then** their cart again holds
   2 × Koshari and 1 × Basbousa at current prices, and they can go straight back to checkout.
6. **Given** a card order for 2 × Koshari was placed and the visitor left the payment page,
   **When** 30 minutes pass without a confirmed payment, **Then** the order is CANCELLED and not
   paid, Koshari's stock goes back up by 2, and the payment page no longer accepts a payment.

---

### User Story 4 - Come back to my order later (Priority: P3)

After ordering, the visitor can reopen the confirmation page through its private link (for
example from the browser history or a bookmark) to check the status. Nobody else can open it by
guessing.

**Why this priority**: useful and expected, but the order is already placed and the kitchen
already has it without this; full order history for account holders is F7.

**Independent Test**: place an order, open its private link in a new browser, then try plain
numbers and changed links.

**Acceptance Scenarios**:

1. **Given** an order was placed, **When** its private link is opened later, in any browser,
   **Then** the confirmation page shows the order number, items, total, payment method, current
   status, the time it was placed in Dubai time, and the name, mobile and delivery address given
   for the order.
2. **Given** order `FB-0012` exists, **When** someone opens an address made of a plain number or
   the order number (for example `/orders/12` or `/orders/FB-0012`) or a link with one character
   changed, **Then** no order is shown.

---

### Edge Cases

- A cart line is marked by F2 (dish hidden, sold out, or more than the stock left) when the
  visitor reaches checkout: checkout shows the same marks, and placing the order is refused until
  the visitor fixes the cart. A sold-out or hidden dish gives "[item] is no longer available.";
  a quantity above the stock left gives the F2 message "Sorry, only N left." (FR-012a).
- The visitor presses "Place order" twice quickly, or reloads the page after placing it: only
  one order is created.
- The visitor changes the cart in another tab while the checkout page is open: the order is built
  from the cart as it is at the moment "Place order" is pressed, with current prices, and the
  confirmation shows exactly what was ordered.
- A name or address with spaces before and after: the spaces are removed before the length is
  checked; a name made only of spaces is invalid.
- A name of exactly 2 or 80 characters and an address of exactly 5 or 300 characters are valid;
  1/81 and 4/301 are invalid.
- Names accepted: "Mona Ahmed", "منى أحمد", "Anne-Marie O'Neil", "Dr. Ali". Names refused with
  "Enter your name (2 to 80 characters).": "12", "!!", "A1", "<b>Mona</b>" (contains symbols
  that are not allowed).
- Mobile numbers with spaces inside (`050 123 4567`), with `00971`, with `971` without `+`, or
  landlines (`04…`) are invalid.
- The form is sent with an edited total, price or extra fields: they are ignored; the total
  always comes from current database prices.
- The form is sent without its anti-forgery token: it is refused with the friendly 403 page and
  no order is created.
- A provider message says a payment is complete for an order that is already CANCELLED: the
  order is not reopened and does not become NEW; the payment is recorded on the order so staff
  can refund it by hand in the provider's dashboard (refunds in the website are out of scope).
- The provider confirms the same payment twice (return page and provider message): the order
  becomes paid once; stock and status change only once.
- A card order is never paid and never cancelled by the visitor (they simply leave): after 30
  minutes it is cancelled and its portions go back to stock (FR-040). If the visitor comes back
  later, the confirmation page shows the status "Cancelled" and not paid.
- A payment that the provider confirms after the 30 minutes, for an order that was already
  cancelled, is handled as in FR-031 (not reopened; kept for a refund by hand).
- After a failed card payment, a dish that sold out in the meantime comes back into the cart
  marked "Sorry, [item] is not available right now." and is left out of the total (001 FR-023).
- The order number goes past `FB-9999`: numbering continues as `FB-10000` (no reset).
- With JavaScript turned off, checkout and "Place order" work the same (normal form post).

## Requirements *(mandatory)*

### Functional Requirements

**Checkout page**

- **FR-001**: The cart page's "Go to checkout" button MUST open the checkout page when the cart
  has at least one line that is not marked under 001 FR-023.
- **FR-002**: The checkout page MUST show every cart line (name, quantity, unit price, line total)
  and the total, calculated from current database prices (R-1), with the F2 marks for lines that
  cannot be ordered.
- **FR-003**: The checkout form MUST ask for name, mobile and delivery address, each with a
  visible label above the field (USE-3, UI-10), and a choice between "Cash on delivery" and
  "Card"; FreshBite MUST NOT have any field for card numbers, expiry dates or security codes
  (SEC-5).
- **FR-004**: An empty cart at checkout (opening the page or sending the form) MUST show "Your
  cart is empty." and MUST NOT create an order.

**Checking what the visitor typed (all on the server, SEC-6)**

- **FR-005**: The name MUST be 2-80 characters after removing spaces before and after, MUST
  contain only letters of any alphabet (Latin, Arabic and others), spaces, hyphens, apostrophes
  and dots, and MUST contain at least 2 letters; otherwise "Enter your name (2 to 80
  characters)." Names are always shown as plain text, never as page markup.
- **FR-006**: The mobile MUST match R-2 after removing spaces before and after: `05`, then one of
  `0 2 4 5 6 8`, then 7 digits; or `+9715`, then one of `0 2 4 5 6 8`, then 7 digits; otherwise
  "Enter a UAE mobile number, e.g. 0501234567 or +971501234567." A valid mobile MUST be saved
  and shown in the international form `+9715X` + 7 digits: the leading `0` of the local form is
  replaced by `+971` (`0501234567` → `+971501234567`); a number already in that form is kept.
- **FR-007**: The address MUST be 5-300 characters after removing spaces before and after;
  otherwise "Enter your delivery address (5 to 300 characters)."
- **FR-008**: A payment method MUST be chosen, and only "Cash on delivery" or "Card" is accepted.
- **FR-009**: When any field is wrong, the checkout page MUST show every error under its own
  field in the danger colour, give that field a red border, put focus on the first wrong field,
  and keep everything the visitor typed (F3, UI-10). No order is created.

**Placing the order (REL-1, Principle V)**

- **FR-010**: Placing an order MUST be all or nothing: create the order with its lines, reduce
  the stock of every dish and empty the cart all succeed together, or nothing changes.
- **FR-011**: Each dish's stock MUST be checked and reduced in a way that lets only one order
  take the last portion when several orders arrive at the same moment; stock MUST never go below
  0.
- **FR-012**: If a dish in the cart is hidden or has stock 0 at the moment of ordering, the order
  MUST be refused with "[item] is no longer available." (with the dish name), and nothing
  changes.
- **FR-012a**: If a dish has stock left but less than the quantity in the cart at the moment of
  ordering, the whole order MUST be refused with the F2 message "Sorry, only N left." (N = the
  stock left); nothing is created, no stock changes, the quantity is never lowered automatically,
  and the checkout page marks that line so the customer can change it and order again.
- **FR-013**: The order total MUST be recalculated from current database prices at the moment
  of ordering; values sent by the browser (prices, totals) MUST be ignored (R-1).
- **FR-014**: Each order line MUST keep a copy of the dish name and unit price as they were when
  the order was placed; later menu changes MUST NOT change the order (R-5).
- **FR-015**: Each order MUST get a short readable order number `FB-` followed by at least 4
  digits (`FB-0001`, `FB-0012`, …), unique and increasing.
- **FR-016**: Each order MUST get a random, unguessable private link (R-8). Plain numbers and
  order numbers MUST NOT open an order; an unknown link shows no order details.
- **FR-017**: Pressing "Place order" more than once, or reloading after placing, MUST NOT create
  a second order.
- **FR-018**: A cash-on-delivery order MUST be created with status NEW and not paid.

**Confirmation page**

- **FR-019**: After placing an order, the visitor MUST land on the confirmation page through the
  order's private link. It shows the order number, each line (name, quantity, unit price, line
  total), the total in AED (R-1), the payment method, the status, whether it is paid, the
  time it was placed in Dubai time (R-7), and the delivery details exactly as stored for this
  order: full name, mobile and delivery address.
- **FR-019a**: Customer pages MUST show the order status as a plain label, never as the status
  code: NEW → "Received", AWAITING_PAYMENT → "Waiting for payment", PREPARING → "Being prepared",
  OUT_FOR_DELIVERY → "On the way", DELIVERED → "Delivered", CANCELLED → "Cancelled". The stored
  status and the staff pages (F5) keep the codes of R-3.
- **FR-020**: The confirmation page MUST tell the visitor to keep the link private (it shows
  their delivery details to anyone who has it) and to keep it safe, because it is the
  only way back to the order for a guest.

**Card payment (F4)**

- **FR-021**: A card order MUST be created as AWAITING_PAYMENT, with stock reduced and cart
  emptied exactly as for a cash order (FR-010), and the visitor MUST be sent to the payment
  provider's hosted page.
- **FR-022**: The amount on the provider's page MUST be exactly the order total, in AED.
- **FR-023**: Card details MUST be typed only on the provider's page. FreshBite MUST NOT show,
  store or log card numbers or card data (SEC-5).
- **FR-024**: An order MUST become paid and NEW only after FreshBite's server has asked the
  provider directly and the provider says the payment is complete (R-6). Coming back to the
  return address alone MUST NOT mark an order paid.
- **FR-025**: The return address opened without a confirmed payment (by hand, with a made-up or
  someone else's reference) MUST leave the order unpaid and show "We could not confirm your
  payment."
- **FR-026**: FreshBite MUST also accept the provider's own message that a payment is complete,
  so that an order becomes paid even if the customer never comes back; only messages that are
  verified as coming from the provider are accepted.
- **FR-027**: Confirming the same payment more than once MUST have the same effect as confirming
  it once.
- **FR-028**: When the card is declined or the customer cancels on the provider's page, the
  visitor MUST see "Payment failed. Try another card or choose cash on delivery.", and the order
  MUST become CANCELLED, not paid, with its quantities added back to stock (R-4). Its payment
  page MUST no longer accept a payment.
- **FR-029**: If the provider cannot be reached when a card order is placed, the visitor MUST see
  "Card payment is unavailable right now. Please choose cash on delivery.", and no order is
  created, no stock changes and the cart keeps its items.
- **FR-030**: After a failed or cancelled card payment (FR-028), the cancelled order's dishes and
  quantities MUST be put back into the visitor's cart, after the stock has been returned. The cart
  stores only dish ids and quantities as in F2; prices are read fresh, and each line is checked
  again against the current menu and stock with the usual F2 marks (001 FR-023). Dishes already
  in the cart are not doubled: the returned quantity replaces a smaller one, capped at 20.
- **FR-031**: A paid confirmation from the provider for an order that is already CANCELLED MUST
  NOT reopen the order; the payment reference is kept on the order so staff can refund it by
  hand.
- **FR-032**: When no provider key is configured, a clearly labelled practice payment page MUST
  stand in for the provider (with "pay" and "cancel" choices and no card field), following the
  same rules FR-024 to FR-028. It MUST NOT be available where a real provider key is required
  (production).
- **FR-033**: The provider's secret key MUST come only from the environment (SEC-1); outside
  production only test keys are used.

**Status and security**

- **FR-034**: Orders follow R-3: a new cash order starts at NEW; a card order starts at
  AWAITING_PAYMENT and goes only to NEW (paid) or CANCELLED (failed, cancelled, or unpaid after 30
  minutes, FR-040).
- **FR-035**: Every checkout and payment form MUST carry the anti-forgery token (SEC-3); the
  provider's own payment messages are checked by their signature instead.
- **FR-036**: Logs MUST NOT contain card data or full delivery addresses (PRI-3, SEC-5).
- **FR-037**: Only name, mobile, address and the order are stored for a guest order (PRI-1).

**Look and feel**

- **FR-038**: The checkout and confirmation pages (and the practice payment page) MUST follow
  UI-1 to UI-12: design tokens only, labels above inputs at least 48 px tall, errors under their
  field, 375 px with no sideways scrolling, screenshots at 375 px and 1280 px, Lighthouse
  accessibility at least 90. While the order is being placed, the "Place order" button MUST show
  that it is working and MUST NOT send the order twice.
- **FR-039**: Every message on these pages MUST be the exact wording from F3 and F4.

**Unpaid card orders**

- **FR-040**: A card order that is still AWAITING_PAYMENT 30 minutes after it was placed MUST be
  cancelled: status CANCELLED, not paid, quantities added back to stock (R-4), and its payment
  page MUST no longer accept a payment. This MUST happen even if nobody opens the order again.
  The cart is not refilled in this case, because the visitor may have left long ago.

### Key Entities *(include if feature involves data)*

- **Order**: one placed order. Private link id (random), order number (`FB-0012`), customer
  name and delivery address given for this order (spaces before and after removed), mobile in
  the international form `+9715X…` (FR-006), payment method (cash or card),
  status (AWAITING_PAYMENT, NEW, PREPARING, OUT_FOR_DELIVERY, DELIVERED, CANCELLED), paid
  (yes/no), payment provider reference (card orders only), total in AED, time placed. Optional
  link to a customer account (F6, later); guest orders have none.
- **Order line**: one dish in an order. The dish it came from, a copy of the dish name and unit
  price at the time of ordering, and the quantity (1-20). Its line total is unit price ×
  quantity.
- **Dish (from F1)**: its stock goes down when an order is placed and back up when an order is
  cancelled.
- **Cart (from F2)**: read at checkout; emptied when an order is placed.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A guest on a 375 px phone can go from a filled cart to the confirmation page with
  cash in under 2 minutes, with no sideways scrolling.
- **SC-002**: "Place order" answers in under 3 seconds, not counting time spent on the
  provider's page (PERF-2).
- **SC-003**: In a test where 20 visitors order the last portion of a dish at the same moment,
  exactly 1 order is created and the stock ends at 0, in 100% of runs.
- **SC-004**: In every failed placement (wrong input, empty cart, sold-out dish, provider
  unreachable), 0 orders are created and every dish's stock is unchanged.
- **SC-005**: Every case of the section 9 payment test plan gives the expected result: success
  and extra bank check → paid; declined and cancelled → "Payment failed…", stock returned; fake
  return → not paid.
- **SC-006**: 0 orders become paid without a confirmation from the provider, and 0 card numbers
  appear in any page, stored record or log.
- **SC-007**: 100% of the order totals match the sum of the copied line prices × quantities, and
  a later price change alters 0 existing orders.
- **SC-008**: Every user-facing message on checkout, payment and confirmation matches F3/F4 word
  for word.
- **SC-009**: 100% of card orders left unpaid are cancelled with their stock returned within 30
  minutes of being placed (plus at most 1 minute), and none of them can be paid afterwards.
- **SC-010**: After a failed card payment, the customer can retry with cash or another card
  without adding any dish again.

## Assumptions

- Prefilling name, mobile and address for logged-in customers (F3) depends on customer accounts
  (F6), which are not built yet; until then everyone checks out as a guest. The form is designed
  so the prefill can be added with F6 without changing these rules.
- The staff order list (F5) is not built yet; R-6 ("staff see a card order only after it is
  paid") is met by the status: a card order is AWAITING_PAYMENT until paid, and F5 will list only
  the other statuses.
- A hidden dish gives the same message as a sold-out one: "[item] is no longer available."
- Spaces before and after are removed from name and address, as R-2 does for the mobile.
- The payment provider is Stripe with its hosted Checkout page (docs/REQUIREMENTS.md section 8);
  this spec describes the behaviour without depending on how it is connected.
- The amount is charged in AED; the provider's minimum card charge (2.00 AED) is below the
  cheapest possible order, so no minimum-order rule is needed.
- The confirmation link is the guest's only way back to the order; no email or SMS is sent in
  v1 (not in the requirements).
- Delivery fee, delivery time slots, delivery outside Dubai, refunds in the website, saved
  cards and Apple Pay / Google Pay testing are out of scope (F3, F4 "Not included").
