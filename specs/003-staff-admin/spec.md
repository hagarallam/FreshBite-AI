# Feature Specification: Staff Admin: Orders and Menu Items (F5)

**Feature Branch**: `003-staff-admin` (spec directory name; no git branch was created)

**Created**: 2026-12-18

**Status**: Draft

> **Changed by 008** (specs/008-staff-add-dish-photo, approved C-1 to C-4, 2026-12-29): staff can now
> add a new dish from Dishes ("Add a dish": name, description, category, portion, price, stock,
> shown or hidden, optional photo), and upload, replace or remove the photo on each dish card. Dishes
> are still never deleted; hiding stays the way to take one off the menu.

**Input**: User description: "FreshBite staff admin: feature F5 in docs/REQUIREMENTS.md.
Staff log in at /admin/login with one account from environment variables (password stored only
as a hash). They see all paid or cash orders newest first, 20 per page, and move each order along
NEW -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED, or cancel an undelivered order, which returns
its stock. Any other status change is refused. They edit each dish's price (0.01-10,000.00, up
to 2 decimals), stock (0-10,000) and visible/hidden. Every /admin page needs the ADMIN role;
everything not public is denied. Times are shown in Dubai time. Use the exact messages from F5."

**Source requirements**: `docs/REQUIREMENTS.md` section 2 (Who uses it: Staff), F5 (Staff admin:
orders and menu items), R-1 (Money), R-3 (Order status), R-4 (Cancel returns stock), R-5 (Price
copied), R-6 (Card orders), R-7 (Time), SEC-1 to SEC-4, SEC-6, SEC-7, PRI-3, USE-1 to USE-3,
UI-1 to UI-12 (UI-10: staff pages), section 7 (Data: "Staff is a single account from environment
variables"). Where this spec and the requirements disagree, the requirements win.

**Builds on**: `specs/001-menu-and-cart` (dishes, their price, stock and visible/hidden flag; the
cart's F2 marks) and `specs/002-checkout-and-payment` (orders, order lines, statuses, the
AWAITING_PAYMENT state and the card-order rules).

## Clarifications

### Session 2026-12-18

- Q: Is the staff username a fixed name or does it come from an environment variable? → A: Fixed
  username `admin`; only the password comes from `FRESHBITE_ADMIN_PASSWORD` (FR-001). No new
  environment variable.
- Q: Should repeated wrong staff passwords lock the staff login? → A: Yes, the same rule as F6:
  after 5 wrong logins in a row the staff login is locked for 15 minutes, with the F6 message "Too
  many attempts. Try again in 15 minutes." (FR-006, FR-006a).
- Q: Should staff confirm before an order is cancelled? → A: Yes. Pressing "Cancel" asks "Cancel
  order FB-0007?" (with the order's number) with "Yes" and "No"; only "Yes" cancels (FR-017a).
- Q: When a new order arrives while staff have the order list open, should the page let them
  know? → A: Yes. The page checks in the background every 30 seconds; when new orders have
  arrived, a fixed notice "New orders: reload to see them" appears without moving the page
  (FR-012a to FR-012c). Added to docs/REQUIREMENTS.md F5 on 2026-12-18.
- Q: If customers order a dish after staff opened the dish page, and staff then save a new stock
  number, should staff's number replace the stock? → A: Yes. The number staff type becomes the
  stock, whatever changed in between; the save is never refused for that reason and no extra
  message is shown (FR-029).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Staff log in and only staff get in (Priority: P1)

A member of the kitchen staff opens `/admin/login`, types the staff username and password, and
lands on the staff order list. Anyone else (a visitor, or later a logged-in customer) who opens
any `/admin` page is kept out. Staff can log out when they are done.

**Why this priority**: every other staff action depends on it, and an open staff page would let
anyone see customers' names, mobiles and addresses or change prices. It must exist and be safe
before anything else in F5 is shown.

**Independent Test**: start the site with a known staff password, log in with the right and the
wrong details, then open every `/admin` page without logging in.

**Acceptance Scenarios**:

1. **Given** the site was started with a staff password in its environment, **When** staff enter
   the username `admin` and that password at `/admin/login`, **Then** they land on the staff order
   list.
2. **Given** the login page, **When** staff enter the right username with a wrong password, or a
   wrong username with the right password, **Then** they see "Wrong username or password." (the
   same message in both cases), stay on the login page, and the username they typed is kept but
   the password field is empty.
3. **Given** a visitor who is not logged in, **When** they open `/admin/orders` or any other
   `/admin` page, **Then** they are sent to `/admin/login`; after a correct login they land on the
   page they first asked for.
4. **Given** a logged-in customer (once F6 exists), **When** they open any `/admin` page, **Then**
   they are refused with the friendly 403 page and see no staff data.
5. **Given** staff are logged in, **When** they press "Log out", **Then** their session ends and
   opening an `/admin` page sends them to `/admin/login` again.
6. **Given** the site runs in a staging or production profile, **When** no staff password is set
   in the environment, **Then** the site refuses to start. **Given** a local run without a staff
   password, **Then** a random password is created and shown once in the console.
7. **Given** 4 wrong staff logins in a row, **When** the 5th login is also wrong, **Then** that
   try and every try for the next 15 minutes, even with the right password, show "Too many
   attempts. Try again in 15 minutes." and nobody is logged in.
8. **Given** the staff login was locked, **When** 15 minutes have passed, **Then** the right
   password logs staff in again.
9. **Given** 3 wrong staff logins, **When** staff then log in correctly, **Then** the count of
   wrong logins starts again at 0.

---

### User Story 2 - See the orders, newest first (Priority: P1)

Logged-in staff see every order the kitchen has to act on (paid card orders and cash orders), the
newest at the top, 20 per page, with the order number, the time it was placed in Dubai time, the
customer's name and mobile, the total, the payment method, whether it is paid, and the status as
a coloured pill. They can open an order to see its lines and the delivery address.

**Why this priority**: today orders get lost on the phone and WhatsApp. Seeing every new order in
one place is the main reason the kitchen wants this feature.

**Independent Test**: with 45 sample orders in different statuses and payment states, open the
list, page through it and check order, count per page, times and which orders appear.

**Acceptance Scenarios**:

1. **Given** 45 orders that staff should see, **When** staff open the order list, **Then** page 1
   shows the 20 newest, page 2 the next 20, page 3 the last 5, and each page says which page it is
   and offers the next and previous pages where they exist.
2. **Given** order FB-0007 was placed at 2026-12-18 09:30 UTC, **When** it appears in the list,
   **Then** its time reads `18 Dec 2026, 13:30 Dubai time` (R-7), the same format as the
   customer's confirmation page.
3. **Given** a card order still AWAITING_PAYMENT, **When** staff open the list, **Then** that order
   does not appear; once the payment is confirmed it appears as NEW and paid (R-6).
4. **Given** a card order that was cancelled because its payment failed, was cancelled on the
   provider's page or timed out, and was never paid, **When** staff open the list, **Then** that
   order does not appear.
5. **Given** a card order that was paid after it had already been cancelled (002 FR-031), **When**
   staff open the list, **Then** it appears as CANCELLED and paid, so staff can see it needs a
   refund by hand in the provider's dashboard.
6. **Given** a cash order that staff cancelled, **When** staff open the list, **Then** it still
   appears, as CANCELLED.
7. **Given** an order in the list, **When** staff open it, **Then** they see its number, time
   placed (Dubai time), customer name, mobile, full delivery address, each line (copied name,
   quantity, copied unit price, line total), the total in AED, payment method, paid or not, and
   the status.
8. **Given** staff have the order list open with FB-0007 as the newest order, **When** a cash
   order FB-0008 is placed, **Then** within 30 seconds the notice "New orders: reload to see
   them" appears, the list itself and the page position do not change, and pressing the notice
   shows page 1 with FB-0008 at the top.
9. **Given** staff have the order list open, **When** a card order placed before the page was
   opened is paid (so it now belongs in the list), **Then** the same notice appears.
10. **Given** staff have the order list open, **When** no order has arrived or become paid,
   **Then** no notice appears.
11. **Given** no order yet, **When** staff open the list, **Then** they see an empty list with the
   line "No orders yet." and no error.

---

### User Story 3 - Move an order along, or cancel it (Priority: P1)

Staff move each order one step at a time: NEW → PREPARING → OUT_FOR_DELIVERY → DELIVERED. While an
order is not delivered they can cancel it, which puts its portions back in stock. Delivered and
cancelled orders can no longer be changed.

**Why this priority**: the kitchen runs on these steps, and cancelling must give the portions back
or the menu shows dishes as sold out that are still in the kitchen.

**Independent Test**: take one cash order through every step, then try every step that is not
allowed (by sending the request directly, not through the buttons), and cancel orders at each
undelivered status while watching the dishes' stock.

**Acceptance Scenarios**:

1. **Given** order FB-0007 is NEW, **When** staff press "Preparing", then "Out for delivery", then
   "Delivered", **Then** the status becomes PREPARING, OUT_FOR_DELIVERY and DELIVERED in turn, and
   once it is DELIVERED neither a next step nor "Cancel" is offered (F5 example).
2. **Given** an order in NEW, **When** a request to move it straight to DELIVERED arrives, **Then**
   staff see "This status change is not allowed." and the status stays NEW.
3. **Given** an order in any status, **When** a request arrives for any change outside R-3
   (skipping a step, going back a step, staying on the same status, changing a DELIVERED or
   CANCELLED order, or moving any order to AWAITING_PAYMENT), **Then** staff see "This status
   change is not allowed." and nothing changes.
4. **Given** a NEW order with 2 × Koshari and 1 × Basbousa, and Koshari stock 5 and Basbousa
   stock 0, **When** staff press "Cancel" and answer "Yes" to "Cancel order FB-0007?", **Then**
   the order becomes CANCELLED, Koshari stock becomes 7 and Basbousa stock becomes 1 (R-4), and
   Basbousa can be ordered again if it is visible.
5. **Given** a NEW order FB-0007, **When** staff press "Cancel" and then "No" at "Cancel order
   FB-0007?", **Then** the order stays NEW and no stock changes.
6. **Given** an order in PREPARING or OUT_FOR_DELIVERY, **When** staff cancel it, **Then** it
   becomes CANCELLED and its quantities go back to stock.
7. **Given** a DELIVERED or CANCELLED order, **When** a cancel request for it arrives, **Then**
   staff see "This status change is not allowed.", the status is unchanged and no stock is added.
8. **Given** the order list is open in two browser tabs and the order was already moved on (or
   cancelled) in one tab, **When** staff press an old button in the other tab, **Then** the change
   is judged against the order's current status: if it is no longer allowed they see "This status
   change is not allowed." and nothing changes; stock is never returned twice.
9. **Given** an order with a line for a dish that staff have since hidden, **When** staff cancel
   the order, **Then** that dish's stock still goes back up, and the dish stays hidden.

---

### User Story 4 - Edit a dish's price, stock and visibility (Priority: P2)

Staff see every dish, including hidden ones, and change its price, its stock, and whether
customers can see it. Customers see the change on their next page load; past orders keep their
old prices.

**Why this priority**: today menu changes are made by hand in the data. It matters for running the
kitchen every day, but orders (Stories 1 to 3) come first, and stock already goes down with every
order on its own.

**Independent Test**: change one dish's price, stock and visibility, check the menu and the cart,
then send each wrong value from F5 and from the edge cases and check that nothing changed.

**Acceptance Scenarios**:

1. **Given** Koshari at 65.00 AED, stock 12, visible, **When** staff save price `70.00`, stock `20`
   and visible, **Then** the menu shows Koshari at `70.00 AED`, carts now total with 70.00, and an
   order placed earlier at 65.00 still shows 65.00 (R-5).
2. **Given** Koshari at 65.00, **When** staff save price `-5`, `0` or `5.555`, **Then** they see
   "Enter a price from 0.01 to 10,000.00 with up to 2 decimals." under the price field, and the
   price stays 65.00.
3. **Given** Koshari with stock 12, **When** staff save stock `-1` or `20000`, **Then** they see
   "Stock must be 0 to 10,000." under the stock field, and the stock stays 12.
4. **Given** prices `0.01`, `10000`, `10000.00` and `65.5`, **When** staff save each, **Then** each
   is accepted and shown as `0.01 AED`, `10,000.00 AED`, `10,000.00 AED` and `65.50 AED`.
5. **Given** stock `0` or `10000`, **When** staff save it, **Then** it is accepted; with `0` the
   menu shows the dish as "Sold out" with no Add button (F1).
6. **Given** a visible dish, **When** staff set it to hidden, **Then** it disappears from the menu,
   carts that hold it mark it as F2 describes, it still appears in the staff dish list marked as
   hidden, and old orders that contain it are unchanged.
7. **Given** a hidden dish, **When** staff set it to visible, **Then** it appears on the menu again
   in its category.
8. **Given** a valid stock but a wrong price in the same save, **When** staff save, **Then** the
   price error is shown, nothing about the dish changes (neither price nor stock nor visibility),
   and the values staff typed stay in the form so they can fix the price.
9. **Given** staff opened the dish page when Koshari stock was 5 and two portions were sold
   since (stock now 3), **When** staff save stock `10`, **Then** Koshari stock becomes 10 and no
   warning is shown.

---

### Edge Cases

- Price input: spaces before and after are removed. Accepted: whole numbers or numbers with a dot
  and 1 or 2 decimals (`65`, `65.5`, `65.50`). Refused with the F5 price message: empty, `0`,
  `0.00`, negative, more than 2 decimals (`5.555`), above `10000.00` (`10000.01`), letters, a
  comma (`65,50` or `10,000.00`), spaces inside, and number shorthand such as `1e3`.
- Stock input: spaces before and after are removed. Accepted: whole numbers 0 to 10,000. Refused
  with "Stock must be 0 to 10,000.": empty, negative, above 10,000, decimals (`5.5`, `5.0`),
  letters and spaces inside.
- A dish id, order id or status value in a staff request that does not exist (edited by hand): the
  request is refused, nothing changes, and no technical details are shown (SEC-7).
- Staff set a dish's stock lower than the quantity a customer already has in the cart: the cart
  shows the F2 mark "Sorry, only N left." and checkout refuses the order until the customer
  lowers it (002 FR-012a).
- Staff save a new stock at the same moment a customer places an order for that dish: one change
  happens after the other, never at the same time; the stock never goes below 0 and the number
  staff typed is the stock after their save.
- Staff open the dish page with Koshari stock 5, two portions are then sold (stock 3), and staff
  save 10: the stock becomes 10, with no warning (Clarifications, FR-029).
- Cancelling an order would raise a dish's stock above 10,000: the stock stops at 10,000.
- Cancelling a paid card order: the order becomes CANCELLED, stock goes back, and it stays marked
  paid so staff can see a refund is due; the refund itself is made by hand in the provider's
  dashboard (refunds in the website are not in version 1).
- A staff page number that is not a number, is 0 or negative: page 1 is shown. A page number after
  the last page: the last page is shown.
- Two orders placed in the same second: the one with the higher order number is shown first.
- A form sent without the anti-forgery token (login, status change, cancel, dish edit, log out):
  it is refused with the friendly 403 page and nothing changes (SEC-3).
- The login page itself and its form stay reachable without logging in; every other `/admin`
  address, including ones that do not exist, is closed to anyone without the ADMIN role.
- Staff press "Preparing" twice quickly: the order moves one step only; the second press gets
  "This status change is not allowed." or is ignored, and never moves the order two steps.
- With JavaScript turned off, logging in, every status change, cancelling (with its "Cancel order
  FB-0007?" question on its own page) and every dish edit work the same with normal form posts.
- Logins with a wrong username count towards the 5-try lock exactly like a wrong password, so the
  lock never shows whether a username was right.
- Staff answer "Yes" to "Cancel order FB-0007?" after the order was already delivered or
  cancelled in another tab: "This status change is not allowed." is shown and nothing changes.
- The new-orders notice is showing and more orders arrive: the notice stays as it is (one notice,
  never several). A background check that fails (network down) is skipped quietly and tried
  again 30 seconds later; it never shows an error.
- With "reduce motion" turned on, the new-orders notice appears without any animation (UI-9).
- Staff already logged in when the lock starts (another person guessing at the login page) stay
  logged in; the lock only stops new logins.

## Requirements *(mandatory)*

### Functional Requirements

**Staff login and access (F5, SEC-1, SEC-2, SEC-4)**

- **FR-001**: Staff MUST log in at `/admin/login` with a username and password. There is exactly
  one staff account; the password comes only from the environment variable
  `FRESHBITE_ADMIN_PASSWORD`; the username is always `admin` (no other setting) and is matched
  without regard to letter case (`ADMIN` also works; the username is not secret).
- **FR-002**: The staff password MUST be kept only as a bcrypt hash while the site runs; the plain
  password MUST NOT be written to any file, the database, a page or a log (SEC-2, PRI-3). The one
  exception is the local-run rule in FR-004.
- **FR-003**: In staging and production, the site MUST refuse to start when
  `FRESHBITE_ADMIN_PASSWORD` is empty or missing.
- **FR-004**: In a local run, when `FRESHBITE_ADMIN_PASSWORD` is empty, the site MUST create a
  random password and show it once in the console at start-up.
- **FR-005**: A wrong username, a wrong password or both MUST give the same message, "Wrong
  username or password.", so the page never reveals which one was wrong.
- **FR-006**: After 5 wrong staff logins in a row (any wrong username or password at
  `/admin/login` counts), the staff login MUST be locked for 15 minutes. During the lock every
  try, even with the right password, MUST show "Too many attempts. Try again in 15 minutes." and
  MUST NOT log anyone in. The 5th wrong try already shows this message.
- **FR-006a**: A correct login MUST reset the count of wrong logins to 0. When the 15 minutes are
  over, the count starts again at 0. Logins and lock events MAY be logged without the password or
  the username typed (PRI-3).
- **FR-007**: Every `/admin` page and action, except the login page and its form, MUST require the
  ADMIN role. A visitor who is not logged in MUST be sent to `/admin/login` and, after logging in,
  to the page they asked for. A logged-in customer MUST be refused with 403. Any address the site
  does not list as public MUST be denied by default.
- **FR-008**: The ADMIN role MUST belong only to the staff account; no customer account can ever
  get it through the website (F6).
- **FR-009**: Staff MUST be able to log out from every staff page. The staff session MUST also end
  after 30 minutes without activity.

**Order list (F5, R-6, R-7)**

- **FR-010**: The order list MUST show every order that is paid or is a cash order, in any status,
  including CANCELLED. It MUST NOT show AWAITING_PAYMENT orders, nor card orders that were never
  paid.
- **FR-011**: Orders MUST be listed newest first by the time they were placed; orders placed at the
  same time are ordered by order number, highest first.
- **FR-012**: The list MUST show 20 orders per page, with links to the previous and next pages and
  the current page number.
- **FR-012a**: While any page of the order list is open with JavaScript on, the page MUST check
  in the background every 30 seconds whether any order has newly entered the staff list (FR-010)
  since the page was loaded: a new cash order, or a card order that has just been paid. The
  checks also run while the browser tab is in the background.
- **FR-012b**: When there is such an order, the page MUST show the fixed notice "New orders:
  reload to see them" in a place that does not push the list or move the page (UI-9), and that
  screen readers announce. The list itself MUST NOT change until staff press the notice, which
  opens page 1 of the order list. No sound is played.
- **FR-012c**: The background check MUST require the ADMIN role, MUST return no customer data
  (only whether there are new orders), and MUST NOT count as staff activity, so the 30-minute
  inactivity timeout (FR-009) still ends an unattended session. Once the session has ended, the
  checks stop and no notice is shown. With JavaScript off there is no check; staff reload by
  hand.
- **FR-013**: Each row MUST show the order number, the time placed in Dubai time (R-7), the
  customer name, the mobile, the total in AED as `65.00 AED` (R-1), the payment method, paid or
  unpaid, and the status code as a coloured pill (UI-10).
- **FR-014**: Staff MUST be able to open any listed order and see its full details: everything in
  FR-013 plus the full delivery address and each line with its copied name, quantity, copied unit
  price and line total (R-5).
- **FR-015**: All names, addresses and other text typed by customers MUST be shown as plain text,
  never as page markup.

**Status changes (R-3, R-4)**

- **FR-016**: Staff MUST be able to move an order only one step forward: NEW → PREPARING,
  PREPARING → OUT_FOR_DELIVERY, OUT_FOR_DELIVERY → DELIVERED. For each order the list and the
  detail view offer only the next allowed step.
- **FR-017**: Staff MUST be able to cancel an order whose status is NEW, PREPARING or
  OUT_FOR_DELIVERY. Cancelling sets the status to CANCELLED and adds each line's quantity back to
  its dish's stock, in one all-or-nothing step: either the status and every stock change are
  saved, or nothing is.
- **FR-017a**: Pressing "Cancel" MUST first ask "Cancel order FB-0007?" (with that order's
  number) with the choices "Yes" and "No". Only "Yes" cancels; "No" leaves the order and the
  stock unchanged. With JavaScript off, the same question is shown on its own staff page.
- **FR-018**: Every other status change MUST be refused with "This status change is not allowed."
  and MUST leave the status and the stock unchanged. This includes skipping or going back a step,
  any change to a DELIVERED or CANCELLED order, any change to or from AWAITING_PAYMENT made by
  staff, and a request whose target status is unknown.
- **FR-019**: Each status change MUST be checked on the server against the order's status at that
  moment, not the status shown on the page, so two tabs or a double click can never move an order
  two steps or return its stock twice.
- **FR-020**: After a cancel, a dish's stock MUST NOT go above 10,000; any extra is dropped.
- **FR-021**: DELIVERED and CANCELLED orders MUST show no status or cancel buttons.

**Dish editing (F5, R-1, R-5, SEC-6)**

- **FR-022**: Staff MUST see every dish, visible and hidden, grouped by category, with its name,
  current price, current stock and whether it is visible or hidden.
- **FR-023**: Staff MUST be able to change a dish's price, stock and visible/hidden, and nothing
  else (adding dishes, photos, names and descriptions are not in F5).
- **FR-024**: The price MUST be 0.01 to 10,000.00 AED with up to 2 decimals, checked on the server;
  otherwise "Enter a price from 0.01 to 10,000.00 with up to 2 decimals." and the price is
  unchanged. Accepted input is described in the edge cases.
- **FR-025**: The stock MUST be a whole number from 0 to 10,000, checked on the server; otherwise
  "Stock must be 0 to 10,000." and the stock is unchanged.
- **FR-026**: Visible/hidden MUST accept only those two values.
- **FR-027**: Saving a dish MUST be all or nothing: if any field is wrong, nothing about the dish
  changes, each error appears under its own field in the danger colour, the first wrong field
  gets focus, and the values staff typed stay in the form (UI-10).
- **FR-028**: A saved change MUST show on the menu and in carts on their next load; it MUST NOT
  change any order already placed (R-5).
- **FR-029**: A valid stock value staff save MUST become the dish's stock, even if orders or
  cancels changed the stock after the page was opened (staff type what is physically in the
  kitchen). Saving and a customer's order for the same dish MUST happen one after the other,
  never at the same time: the stock never goes below 0 and a portion is never sold twice
  (REL-1).

**Security, privacy and look and feel**

- **FR-030**: Every staff form (login, log out, status change, cancel, dish edit) MUST carry the
  anti-forgery token; a form without it is refused (SEC-3).
- **FR-031**: Staff pages MUST NOT show card numbers or card data (SEC-5) or any technical details
  in errors (SEC-7). Logs MUST NOT contain passwords, card data or full addresses; a status change
  or dish edit may be logged with the order number or dish id only (PRI-3).
- **FR-032**: Staff pages MUST follow UI-1 to UI-12 with the same design tokens as the customer
  pages, using the denser table layout and the coloured status pills of UI-10. At 375 px the order
  list and dish list MUST fit without sideways scrolling of the page, every input has a label, and
  tap targets are at least 44 px. Screenshots at 375 px and 1280 px are saved in
  `docs/screenshots/`.
- **FR-033**: Status changes, cancelling and dish edits MUST NOT make the page jump: with
  JavaScript on, they happen in the background and update the row in place; with JavaScript off,
  the same forms post normally and still work. The page never redirects to an `#anchor`.
- **FR-034**: Every message on these pages MUST be the exact wording from F5: "Wrong username or
  password.", "This status change is not allowed.", "Enter a price from 0.01 to 10,000.00 with up
  to 2 decimals." and "Stock must be 0 to 10,000."; plus the F6 lock message "Too many attempts.
  Try again in 15 minutes." (FR-006), the agreed question "Cancel order FB-0007?" (FR-017a) and
  the agreed notice "New orders: reload to see them" (FR-012b).

### Key Entities *(include if feature involves data)*

- **Staff account**: the single staff user. Username `admin`, a bcrypt hash of the password from
  `FRESHBITE_ADMIN_PASSWORD`, the ADMIN role, the count of wrong logins in a row and, when locked,
  the time the lock ends. Not stored in the database (section 7: no staff table).
- **Order (from 002)**: read by staff; its status is changed by staff along R-3. Number, time
  placed, customer name, mobile, address, payment method, paid, status, total.
- **Order line (from 002)**: read by staff; its quantity goes back to stock on cancel. Its copied
  name and price never change.
- **Dish (from 001)**: price (0.01-10,000.00 AED), stock (0-10,000) and visible/hidden are edited
  by staff; its stock also rises when an order is cancelled.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of `/admin` addresses tested without the ADMIN role (not logged in, and as a
  customer once F6 exists) show no staff data: visitors reach the login page, customers get 403.
- **SC-002**: A wrong username and a wrong password give exactly the same page and message in
  100% of tries.
- **SC-003**: Staff can find a new order and move it to PREPARING within 30 seconds of opening the
  staff pages.
- **SC-004**: Every one of the 36 possible "from → to" status pairs (6 statuses × 6) gives the
  expected result when staff send it: the 6 allowed staff changes (3 steps forward, 3 cancels)
  succeed and the other 30 are refused with "This status change is not allowed." with status and
  stock unchanged.
- **SC-005**: After any cancel, every dish's stock equals its stock before plus the order's
  quantities (capped at 10,000), and repeating the cancel adds 0 more.
- **SC-006**: Every wrong price and stock value in F5 and the edge cases is refused with the exact
  F5 message and leaves the dish unchanged; every valid boundary value (0.01, 10000.00, 0, 10000)
  is accepted.
- **SC-007**: A price change alters 0 existing orders.
- **SC-008**: Every order time on the staff pages matches Dubai time (UTC+4).
- **SC-009**: The staff password never appears in any file in git, any page or any log, except
  the one-time local console line of FR-004.
- **SC-010**: Every user-facing message on the staff pages matches F5 word for word (and the F6
  lock message, the agreed cancel question and the agreed new-orders notice).
- **SC-011**: After 5 wrong staff logins in a row, 0 logins succeed for the next 15 minutes, even
  with the right password; after the 15 minutes the right password works on the first try.
- **SC-012**: 0 orders are cancelled without staff answering "Yes" to the cancel question.
- **SC-013**: With the order list open, staff are told about 100% of new orders within 30
  seconds (plus at most 5 seconds), and the page never moves by itself while the notice appears.
- **SC-014**: An order list left open with no staff activity still logs staff out after 30
  minutes, in 100% of tries.

## Assumptions

- "Paid or cash orders" means: every cash order in any status, plus every card order that is
  marked paid (including a paid card order that ended up CANCELLED, so staff see a refund is
  due). Card orders that are AWAITING_PAYMENT or were cancelled without ever being paid are left
  out (R-6).
- Staff see customers' names, mobiles and full addresses because they deliver the food; this is
  allowed by section 2 ("See all orders") and PRI-1.
- The lock, the cancel question, the 30-second new-orders check and the texts "Too many
  attempts. Try again in 15 minutes.", "Cancel order FB-0007?", "New orders: reload to see
  them" and "No orders yet." were added to docs/REQUIREMENTS.md F5 on 2026-12-18, so the
  requirements and this spec agree.
- A comma in a price (`10,000.00` or `65,50`) is refused rather than guessed, because it can mean
  a thousands separator or a decimal point.
- The 30-minute inactivity timeout and the 5-tries/15-minutes lock for staff follow the F6
  customer rules; F5 gives neither (lock agreed in Clarifications, 2026-12-18).
- Because there is no staff table, the wrong-login count and the lock are kept only while the
  site runs; a restart clears them. The kitchen runs one copy of the site in version 1.
- The lock can be started on purpose by anyone who reaches the login page, keeping staff out for
  up to 15 minutes. This was accepted in Clarifications; staff already logged in are not
  affected.
- The username `admin` is not secret; the staff password must be long and random.
- Customer accounts (F6) are not built yet; the "logged-in customer gets 403" rule is designed now
  and its test is added when F6 exists.
- Refunds for paid orders that are cancelled are made by hand in the payment provider's dashboard
  (refunds in the website are not in version 1).
- Not included (F5 "Not included" and section 3.2): several staff roles, more than one staff
  account, adding or deleting dishes, photo uploads, editing dish names or descriptions, searching
  or filtering orders, printing orders, sound or push alerts for new orders, and reports (F8).
