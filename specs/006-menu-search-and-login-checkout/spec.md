# Feature Specification: Richer Menu with Search, and Checkout for Logged-in Customers

**Feature Branch**: `006-menu-search-and-login-checkout` (spec directory name; no git branch was
created, work continues on the current branch until you choose otherwise)

**Created**: 2026-12-20

**Status**: Ready for implementation (clarified 2026-12-20; requirement changes C-1 to C-8 approved and written into `docs/REQUIREMENTS.md`)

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

**Input**: User description: "make the UI advanced like this website, allow search bar, add more
items, make images more fancy like this website https://lovable.dev/preview/jRmTZvFZJFgPnSi1Nf3NXYrXqTxKIsHs
also add more items. make checkout require logging so checkout does not need user name as these
info stored in sign up". Two screenshots of the reference site were attached: a menu page and a
cart page.

**Source requirements**: `docs/REQUIREMENTS.md` section 2 (Who uses it), F1 (Menu), F2 (Cart),
F3 (Checkout), F6 (Customer accounts), R-1, R-2, R-5, R-8, SEC-3, SEC-6, USE-1 to USE-3,
UI-1 to UI-12, PERF-1.

**Builds on**: `specs/001-menu-and-cart` (menu, dish cards, cart), `specs/002-checkout-and-payment`
(checkout rules, order confirmation, private order link) and `specs/004-customer-accounts`
(sign-up, login, saved name, mobile and default address).

### This request changes the agreed requirements

The constitution says that when a request and `docs/REQUIREMENTS.md` disagree, work stops and the
product owner decides. These parts of the request disagree with the current requirements. Each one
was approved by the product owner on 2026-12-20 and written into `docs/REQUIREMENTS.md` (word for
word, including the new messages in this spec):

| # | Current requirement | What this spec asks for instead |
|---|---|---|
| C-1 | F1 "Not included: search, filters" | Dish search, and category chips that filter the menu (User Stories 1 and 2) |
| C-2 | UI-5: category chips scroll to their section | Chips "All · Mains · Sandwiches · Desserts · Drinks" filter the dish grid in place; nothing scrolls |
| C-3 | UI-6: 4:3 photo, full-width Add button | Larger, square photo; price and a pill "Add" button side by side under the description |
| C-4 | Section 2: a visitor may "order as a guest"; F3: "nobody has to log in to order"; F6: "Guest checkout stays available" | Placing an order needs a customer account and login (User Story 4) |
| C-5 | F3: the checkout form asks for name, mobile and address | Name and mobile come from the account and are not asked again; only the address and payment method are on the form (User Story 5) |
| C-6 | No message exists for search or for "log in to check out" | New messages in FR-008, FR-009, FR-021 |
| C-7 | UI-1: `--fb-primary #C2410C` spiced orange, `--fb-primary-dark #9A3412` | Deep green as the main colour (buttons, links, selected chip, price), orange only for the cart-count badge (FR-030) |
| C-8 | UI-11: sample photos "only from a free-licence source" | Photos in the reference site's style, supplied or generated for the owner, with the owner's written OK to use them. This build uses free-licence stock photos (owner OK 2026-12-20); the owner may swap in their own later (FR-016) |

Things on the reference site that this spec deliberately does **not** copy, because they break
current rules: prices in EGP (FreshBite uses AED, R-1), a delivery fee and a "free delivery over
500" note (F3 "Not included: delivery fee"), grocery categories such as "Dairy & eggs" and
"Fruits & vegetables" (FreshBite is an Egyptian-food kitchen, section 1), and copying the
reference site's own photos without the owner confirming FreshBite may use them (FR-016).

**Delivery note**: CLAUDE.md asks for one feature per change. This spec is built as three changes,
in this order: (1) F1 menu look, more dishes and new photos: User Stories 1, 2 and 3; (2) F3/F6
checkout for logged-in customers only: User Stories 4 and 5; (3) the matching look on the cart and
checkout pages: User Story 6.

## Clarifications

### Session 2026-12-20

- Q: Keep the spiced-orange accent (UI-1) or switch to the reference's green? → A: Switch to a
  deep green as the main colour, with an orange badge for the cart count (FR-030, change C-7).
- Q: Where do the new dish photos come from? → A: Photos in the same style as the reference site,
  supplied or generated for the owner rather than limited to free-licence stock (FR-016, change
  C-8).
- Q: Who provides the photos for the new and restyled dishes? → A: Free-licence stock photos,
  downloaded and saved in the project during the build, chosen to match the reference style as
  closely as possible, each with a credits line; the owner may swap in their own later (FR-016).
- Q: With "All" selected, one continuous grid or a heading per category? → A: A heading per
  category (Mains, Sandwiches, Desserts, Drinks), each followed by its own grid of photo cards;
  choosing a chip shows only that category's heading and grid (FR-004).
- Q: Should an address typed at checkout be saved as the default address? → A: Only when the
  account has no default address: a "Save as my default address" checkbox, ticked by default, is
  shown; an existing default address is never changed from checkout (FR-023).
- Q: What happens when someone logged in as staff opens checkout or places an order? → A: The
  existing "access denied" (403) page; no order is created, stock and cart unchanged (FR-025).
- Q: With JavaScript off, does Add from a search result or a chosen chip return to the same view?
  → A: Yes: the menu reloads with the same search text and category, with no `#anchor` and no
  scrolling. JavaScript may be used freely to improve the experience (plain JavaScript in
  `static/js/`), as long as every action still works with it off (FR-006).
- Q: May the build use a JavaScript framework? → A: The owner allows a JavaScript framework if the
  plan shows it is needed. It must be justified in writing in the plan (SEC-8), served from the
  project (no CDN), keep every action working with JavaScript off, and needs a constitution
  amendment (Principle III) and a CLAUDE.md update in their own change before it is added. If plain
  JavaScript is enough, no framework is added.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Find a dish by typing its name (Priority: P1) — F1

A visitor opens the menu and types part of a dish name or an ingredient ("kosh", "lentil",
"mango") into the search box in the welcome banner. The dish grid shows only the matching dishes
as they type. The page does not reload and does not move.

**Why this priority**: with the menu growing from 9 to more than 24 dishes, finding one dish by
scrolling gets slow on a phone. Search is the main new thing the user asked for.

**Independent Test**: open the menu with the sample dishes, type into the search box and check
which cards stay visible; repeat with JavaScript turned off by pressing Enter.

**Acceptance Scenarios**:

1. **Given** the menu with Koshari visible, **When** the visitor types "kosh", **Then** only
   dishes whose name or description contains "kosh" (any capital letters) are shown, the count
   reads "1 dish" (or the right number), and the page stays where it is.
2. **Given** a search showing results, **When** the visitor clears the box, **Then** every visible
   dish is shown again.
3. **Given** the visitor types "pizza", **When** no dish matches, **Then** the grid is replaced by
   the message `No dishes match "pizza".` and a "Clear search" button that shows every dish again.
4. **Given** JavaScript is turned off, **When** the visitor types "basbousa" and presses Enter or
   the Search button, **Then** the menu page loads again showing only Basbousa, with "basbousa"
   still in the box.
5. **Given** Hawawshi is sold out, **When** the visitor searches "hawawshi", **Then** the
   Hawawshi card is shown with its "Sold out" badge and no Add button.
6. **Given** Fatta is hidden by staff, **When** the visitor searches "fatta", **Then** Fatta is
   not shown and the "No dishes match" message appears.
7. **Given** search results are shown, **When** the visitor presses Add on a result, **Then**
   adding works exactly as on the full menu ("Added ✓", toast, header update, no reload).
8. **Given** JavaScript is turned off and the menu shows the search "basbousa" with "Desserts"
   selected, **When** the visitor presses Add on Basbousa, **Then** the menu loads again with
   "basbousa" still in the box, "Desserts" still selected, and the cart updated.

---

### User Story 2 - Browse a richer menu by category (Priority: P1) — F1

A visitor sees a welcoming, photo-led menu page: a large banner with a food photo, the heading,
a short line and the search box; a strip of three reassurance points; then the heading "Our menu"
with the number of dishes and the chips "All", "Mains", "Sandwiches", "Desserts", "Drinks". Tapping
a chip shows only that category's dishes, in place.

**Why this priority**: this is the "advanced look" the user asked for, and the page every customer
sees first.

**Independent Test**: open the menu at 375 px and 1280 px, tap each chip, and compare with the
reference screenshot and with the UI rules.

**Acceptance Scenarios**:

1. **Given** the menu page, **When** it opens, **Then** the visitor sees in this order: the sticky
   header, the welcome banner (heading "Egyptian home cooking, delivered across Dubai", one
   supporting line, the search box, a small "Fresh every day" label, and a large dish photo
   behind or beside the text), the reassurance strip ("Delivery within Dubai", "Cash on delivery
   or card", "Cooked fresh every day", each with a small icon), and then the menu section.
2. **Given** "All" is selected, **When** the menu section is shown, **Then** it has the headings
   Mains, Sandwiches, Desserts and Drinks in that order, each followed by its own grid of dish
   cards.
3. **Given** the menu section, **When** the visitor taps "Desserts", **Then** only the Desserts
   heading and its cards are shown, the "Desserts" chip looks selected, the dish count updates, and
   the page does not scroll.
4. **Given** "Desserts" is selected, **When** the visitor types "om", **Then** only desserts
   matching "om" are shown (search and chip work together).
5. **Given** "All" is selected, **When** the visitor types "juice", **Then** only the categories
   with a matching dish keep their heading and grid; categories with no match disappear.
6. **Given** JavaScript is turned off, **When** the visitor taps "Drinks", **Then** the menu page
   loads again showing only drinks with "Drinks" selected.
7. **Given** a phone 375 px wide, **When** the menu is shown, **Then** the chips scroll sideways
   inside their own row, cards are one per row, and the page itself never scrolls sideways.

---

### User Story 3 - More dishes with better photos (Priority: P2) — F1

The sample menu grows to at least 24 visible Egyptian dishes across the four existing categories,
each with an appetising, consistent photo: the dish shot from above or at a slight angle, on a
plain light background, filling the top of the card.

**Why this priority**: more choice and better photos make the menu feel like a real delivery app;
it depends on the new card layout in User Story 2 to show well.

**Independent Test**: run the site with sample data, count visible dishes per category, open every
photo and check its size, `alt` text and its line in the photo credits.

**Acceptance Scenarios**:

1. **Given** the sample data, **When** the menu opens, **Then** at least 24 dishes are visible,
   with at least 5 in each of Mains, Sandwiches, Desserts and Drinks.
2. **Given** any visible dish, **When** its card is shown, **Then** it has its own photo (not a
   placeholder) with the dish name as its alternative text.
3. **Given** a device with a mouse, **When** the visitor points at a card, **Then** the card lifts
   slightly and the photo zooms in gently (150-300 ms); with "reduce motion" on, nothing moves.
4. **Given** a dish whose photo file is missing, **When** its card is shown, **Then** the branded
   placeholder appears, never a broken-image icon (UI-11, unchanged).

---

### User Story 4 - Log in before placing an order (Priority: P1) — F3, F6

A visitor can still browse and fill a cart without an account. When they press "Checkout", they
must log in or sign up first. After that they come straight back to checkout with their cart kept.

**Why this priority**: the user asked for checkout to require login. It is a security and data
rule: every new order belongs to an account.

**Independent Test**: as a visitor with items in the cart, press Checkout; log in; check that the
cart is unchanged and checkout opens. Repeat with sign-up. Try sending the place-order form
directly without being logged in.

**Acceptance Scenarios**:

1. **Given** a visitor (not logged in) with 2 Koshari in the cart, **When** they press "Checkout",
   **Then** they see the customer login page with the note "Log in to place your order." and a
   link "New here? Create an account".
2. **Given** that login page, **When** they log in, **Then** they land on checkout with 2 Koshari
   still in the cart.
3. **Given** that login page, **When** they follow "New here? Create an account" and sign up,
   **Then** they land on checkout with the cart kept.
4. **Given** a visitor who is not logged in, **When** a place-order request reaches the server
   anyway (for example a saved form or a crafted request), **Then** no order is created, stock is
   unchanged, and they are sent to the login page.
5. **Given** a customer whose session ends while on the checkout page, **When** they press "Place
   order", **Then** no order is created and they are sent to log in, then back to checkout with
   the cart kept.
6. **Given** a staff member logged in on the staff login, **When** they open checkout or send the
   place-order form, **Then** they see the existing "access denied" (403) page, no order is created,
   and stock and cart are unchanged.

---

### User Story 5 - Check out without retyping your details (Priority: P1) — F3, F6

A logged-in customer opens checkout and sees their name and mobile from the account, shown as
"Delivering to" details with a "Change in My account" link. Their saved default address is already
in the address field. They choose cash or card and press "Place order".

**Why this priority**: it is the reason for requiring login: regular customers stop retyping.

**Independent Test**: log in as a customer with a saved address and place a cash order without
typing anything; then as a customer with no saved address, place an order typing only the address.

**Acceptance Scenarios**:

1. **Given** Sara is logged in with name "Sara Ali", mobile `0551234567` and default address
   "12 Al Wasl Rd, Dubai", **When** she opens checkout, **Then** she sees her name and mobile as
   text (no input boxes for them), the address field filled with her default address, and the
   payment choice.
2. **Given** that checkout, **When** she chooses Cash and presses "Place order", **Then** the order
   is created with her current account name and mobile, that address, linked to her account, and
   the confirmation page and "My orders" show it.
3. **Given** a customer with no default address, **When** they open checkout, **Then** the address
   field is empty, the checkbox "Save as my default address" is shown ticked, and pressing "Place
   order" without filling the address shows "Enter your delivery address (5 to 300 characters)."
   under the field and saves nothing.
4. **Given** a customer with no default address, **When** they type "5 Jumeirah St, Dubai", leave
   the checkbox ticked and place the order, **Then** "5 Jumeirah St, Dubai" becomes their default
   address and is filled in on their next checkout; if they untick it, nothing is saved.
5. **Given** Sara changes the address on the checkout page to another valid address, **When** she
   places the order, **Then** the order uses the typed address and her saved default address is
   not changed.
6. **Given** a request that sends a different name or mobile with the place-order form, **When**
   the server receives it, **Then** those values are ignored and the account's name and mobile are
   used.
7. **Given** Sara changes her mobile in "My account" after an order, **When** she opens that old
   order, **Then** it still shows the mobile it was placed with.

---

### User Story 6 - Cart and checkout match the new look (Priority: P3) — F2, F3

The cart page follows the reference layout: "Your cart" with one rounded card per line (photo,
name, unit price, `− n +` stepper, line total, a bin icon to remove) on the left and an "Order
summary" card on the right with the total and a large "Checkout" button.

**Why this priority**: the cart already meets UI-8; this is a visual refresh only.

**Independent Test**: compare the cart and checkout pages at 375 px and 1280 px with the reference
cart screenshot and UI-8.

**Acceptance Scenarios**:

1. **Given** items in the cart, **When** the cart page opens at 1280 px, **Then** lines are on the
   left and the summary card on the right; at 375 px the summary is under the lines.
2. **Given** the cart, **When** the visitor presses the bin icon on a line, **Then** the line
   fades out and totals update without reload, exactly as UI-8 says; the icon has the accessible
   name "Remove [item]".
3. **Given** the order summary, **When** it is shown, **Then** it shows the number of items and
   the total in AED and no delivery fee line.

---

### Edge Cases

- Search text with spaces before or after: the spaces are ignored. Only spaces: treated as empty,
  every dish shown.
- Search text longer than 100 characters: refused on the server with "Use up to 100 characters."
  and every dish shown.
- Search text with special characters (`%`, `_`, `'`, `<script>`): treated as plain text, matches
  nothing unusual, never shown as page code, never causes an error page.
- Category value in the address that is not one of the four (for example `?category=PIZZA`): treated
  as "All".
- Search with no visible dishes at all on the menu: the existing message "Our menu is being updated.
  Please check back soon." wins over the search message.
- A dish goes sold out while it is in search results: the next page load shows it as "Sold out";
  pressing Add on the stale card shows the existing F2 message "Sorry, [item] is not available
  right now."
- Customer account locked (5 wrong passwords) while trying to reach checkout: the existing message
  "Too many attempts. Try again in 15 minutes." and the cart is kept for later.
- Customer must choose a new password (temporary password from staff): they choose it first, then
  return to checkout with the cart kept.
- Customer's saved address is shorter than 5 characters (older data): the field is filled but the
  normal address rule refuses it until corrected.
- Old guest orders placed before this change: still open through their private link (R-8); nothing
  about them changes.
- Very long dish names or descriptions in the new sample data: name wraps, description stops after
  2 lines with "…" (UI-6).

## Requirements *(mandatory)*

### Functional Requirements

**Search and category filter (F1, needs C-1, C-2, C-6)**

- **FR-001**: The menu page MUST show a labelled search box ("Search dishes") inside the welcome
  banner, with the hint text "Search koshari, basbousa, karkadeh…".
- **FR-002**: Search MUST match dishes whose name or description contains the typed text, ignoring
  capital letters and spaces before and after. Part of a word matches ("kosh" finds Koshari).
- **FR-003**: Search MUST only ever return visible dishes. Hidden dishes never appear; sold-out
  visible dishes appear with their "Sold out" badge and no Add button.
- **FR-004**: The menu MUST show chips "All", "Mains", "Sandwiches", "Desserts", "Drinks". "All" is
  selected when the page opens and shows every category in the order Mains, Sandwiches, Desserts,
  Drinks, each as a category heading followed by its own grid of dish cards (FR-013). Choosing a
  chip shows only that category's heading and grid. Search and chip apply together; a category with
  no matching dishes is left out entirely (no empty heading).
- **FR-005**: With JavaScript on, search results and chip changes MUST update the grid as the
  visitor types or taps, without reloading the page and without moving it.
- **FR-006**: With JavaScript off, the search box and chips MUST still work by loading the menu
  again with the chosen search and category, the search text kept in the box. Pressing Add on a
  filtered view with JavaScript off MUST bring the visitor back to the menu with the same search
  text and category, without an `#anchor` and without scrolling.
- **FR-007**: The menu section MUST show how many dishes are currently shown: "1 dish" or
  "[n] dishes", once, next to "Our menu". There is no separate count under each category heading.
- **FR-008**: When no dish matches, the page MUST show `No dishes match "[text]".` and a "Clear
  search" button that clears the search and the chip back to "All".
- **FR-009**: The server MUST check the search text: at most 100 characters after trimming;
  longer text shows "Use up to 100 characters." and every dish is shown. An unknown category is
  treated as "All".

**Menu look and dishes (F1, needs C-3)**

- **FR-010**: The welcome banner MUST keep the UI-5 heading "Egyptian home cooking, delivered across
  Dubai" with part of it in the primary green, a supporting line, a small "Fresh every day" label,
  the search box, and a large dish photo, softened so the text stays readable (contrast UI-1).
- **FR-011**: Under the banner the page MUST show a strip with three points, each with an icon:
  "Delivery within Dubai", "Cash on delivery or card", "Cooked fresh every day".
- **FR-012**: Dish cards MUST show a square photo filling the top of the card, then the name, the
  description (at most 2 lines), the price (`65.00 AED`), the portion word ("per plate", "per
  sandwich", "per piece", "per glass", "per bowl") and a pill "Add" button beside the price, at
  least 44 px tall.
- **FR-013**: Cards MUST sit in a grid of 1 column below 640 px, 2 from 640 px, 3 from 1024 px and
  4 from 1200 px, with content no wider than 1280 px.
- **FR-014**: On devices with a mouse, a card MUST lift and its photo zoom in slightly on hover in
  150-300 ms; with "reduce motion" on, nothing moves.
- **FR-015**: The sample menu MUST hold at least 24 visible dishes, at least 5 in each of the four
  categories, all Egyptian dishes with fake sample stock and AED prices, plus the existing one hidden
  dish and one sold-out dish for testing. The final list is fixed in the plan; examples: Mahshi,
  Macarona Bechamel, Kofta with Rice, Ful Medames, Kebda Eskandarani, Roz bel Laban, Konafa, Qatayef,
  Tamr Hindi, Lemon Mint Juice (in place of Sobia, R5 swap rule), Mint Tea.
- **FR-016**: Every sample dish MUST have its own photo in one consistent style (plain light
  background, dish centred, soft natural light), saved in the project, at most 150 KB, exactly
  800 × 800 px, lazily loaded below the first row, with the dish name as alternative text and a
  credits line. For this feature every photo MUST come from a free-licence source whose licence
  allows use on a commercial website without asking (for example Unsplash, Pexels or a Wikimedia
  Commons CC0 / CC BY image), chosen to match the reference style as closely as possible (dish
  centred, plain light background, soft light), cropped and compressed to the limits above, and
  listed in the photo credits with its source page, photographer, licence, download date and the date of the owner's OK
  (2026-12-20 for this set, UI-11). No
  photo is copied from the reference site or any other site without such a licence, and photos are
  never hot-linked. The owner may later replace any photo with their own (change C-8) by swapping
  the file and its credits line, without other changes.
- **FR-017**: Menu photos and new sample dishes MUST NOT change how prices, stock, cart rules or
  sold-out behaviour work (F1, F2 unchanged).

**Checkout needs an account (F3, F6, needs C-4, C-5, C-6)**

- **FR-018**: Visitors MUST still be able to see the menu and use the cart without an account.
- **FR-019**: Opening checkout or sending the place-order form MUST require a logged-in customer
  account, checked on the server. Without one, no order is created, stock and cart are unchanged,
  and the visitor is sent to the customer login page.
- **FR-020**: After logging in or signing up from that point, the customer MUST land back on
  checkout with the cart kept, including after a forced "Choose a new password" step.
- **FR-021**: The login page reached from checkout MUST show "Log in to place your order." and the
  link "New here? Create an account". The old line "Have an account? Log in" is removed from
  checkout.
- **FR-022**: The checkout page MUST NOT ask for name or mobile. It shows them from the account
  under "Delivering to" with a "Change in My account" link.
- **FR-023**: The checkout address field MUST be filled with the account's default address when
  there is one, MAY be changed for this order, and follows the existing rule and message (5-300
  characters). When the account already has a default address, changing the field never changes
  the saved one. When the account has no default address, checkout MUST show the checkbox "Save as
  my default address", ticked by default; if it is ticked and the order is placed successfully, the
  typed address becomes the account's default address. If the order is not placed (any error), the
  address is not saved.
- **FR-024**: When the order is placed, the server MUST take name and mobile from the logged-in
  account at that moment, ignore any name or mobile sent by the browser, link the order to the
  account, and copy name, mobile and address into the order so later account changes do not alter
  it.
- **FR-025**: Staff logged in on the staff login MUST NOT be able to open checkout or place
  customer orders: both answer with the existing "access denied" (403) page, no order is created,
  and stock and cart are unchanged.
- **FR-026**: Every existing checkout and payment rule MUST stay as it is: empty cart, sold-out
  item, all-or-nothing order, last-portion lock, prices from the database, card payment confirmed
  by the server, private order link (F3, F4, R-1, R-5, R-6, R-8, REL-1).

**Cart and checkout look (F2, F3)**

- **FR-027**: The cart page MUST follow the reference layout described in User Story 6 while
  keeping every UI-8 rule; the remove control is a bin icon with the accessible name
  "Remove [item]".
- **FR-028**: The order summary MUST show the number of items and the total in AED, and MUST NOT
  show a delivery fee or a free-delivery threshold.

**All pages**

- **FR-029**: Every changed page MUST work at 375 px with no sideways scrolling, tap targets of at
  least 44 px, a label on every input, keyboard use, visible focus outlines, and UI-9 motion rules.
- **FR-030**: Colours MUST come only from the design tokens. The main colour becomes a deep green
  (buttons, links, selected chip, prices, focus outline), with a darker green for hover and a pale
  green for soft backgrounds such as the "Fresh every day" label; orange is used only for the cart
  count badge. The exact values are fixed in the plan and written into UI-1 (change C-7). White text
  on green and green text on the page background MUST reach a contrast of at least 4.5:1. The change
  applies to every page, customer and staff, through the tokens alone.
- **FR-031**: Screenshots of the menu (all dishes, a search result, no results), cart, login from
  checkout and checkout MUST be saved at 375 px and 1280 px in `docs/screenshots/`.

### Key Entities

- **Dish (menu item)**: name, description, category (Mains, Sandwiches, Desserts, Drinks), price in
  AED, stock, visible or hidden, photo, portion word (new: "per plate", "per glass"…).
- **Search request**: the typed text (0-100 characters) and the chosen category; not stored.
- **Customer account**: name, email, mobile, optional default address (unchanged); now the only way
  to place a new order.
- **Order**: now always linked to a customer account; still stores its own copy of name, mobile,
  address, item names and prices.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A visitor who knows a dish name finds and adds it to the cart in under 15 seconds on
  a phone, without scrolling the menu.
- **SC-002**: Search results appear within half a second of the visitor stopping typing, and the
  page never jumps while typing.
- **SC-003**: No new order can be created without a logged-in customer account: 0 out of all
  attempts by visitors, including requests sent without the page.
- **SC-004**: A logged-in customer with a saved address places a cash order from the cart in 2
  actions on the checkout page (choose payment, press "Place order"), typing nothing.
- **SC-005**: 100% of visible sample dishes (at least 24) show their own photo; no broken images;
  every photo at most 150 KB with a credits line.
- **SC-006**: The menu with all sample dishes still loads in under 2 seconds with 50 shoppers at
  once (PERF-1).
- **SC-007**: Every changed page has no sideways scrolling at 375 px and scores at least 90 for
  accessibility in the browser audit named in UI-12.
- **SC-008**: The product owner, comparing the new 1280 px screenshots with the reference
  screenshots, confirms the green colour scheme, banner with search, reassurance strip, chips with
  "All" and dish count, photo-led cards in the reference style and cart layout are all present.
- **SC-009**: Every existing automated test of F1-F8 still passes, after being updated only where
  the approved requirement changes C-1 to C-8 change the expected behaviour.
- **SC-010**: Every page, customer and staff, uses the green colour scheme, with no leftover orange
  except the cart-count badge.

## Assumptions

- The product owner approved changes C-1 to C-8 on 2026-12-20, and `docs/REQUIREMENTS.md` was
  updated with them.
- The reference site is used for layout, colours and photo style. FreshBite keeps its name, AED
  prices, English text, Egyptian dishes and its existing messages.
- Free-licence stock photos exist for every chosen dish. If no suitable photo is found for a
  dish, that dish is swapped for another Egyptian dish that has one, so every visible sample dish
  still has its own photo (SC-005).
- Categories stay the four in F1. Grocery categories are out of scope for an Egyptian-food kitchen.
- The UI-5 banner heading stays word for word; the reference's "Good food, delivered fresh." is not
  used.
- No delivery fee is added (F3 "Not included"), so the summary has no delivery or free-delivery
  line.
- Search covers name and description in English only; spelling variants ("taamiya" vs "taameya")
  are not matched. No search history, suggestions or sorting.
- Name and mobile are not editable at checkout; customers change them in "My account" (F6).
  The address stays editable per order because a default address is optional at sign-up; a
  customer with no default address can save one from checkout once (FR-023).
- New sample dishes are fake local data like the existing `data.sql`, for local runs only; the
  sales-report sample orders keep working.
- Same stack and local files. The owner permits a JavaScript framework if the plan shows it is
  needed (see Clarifications); otherwise plain JavaScript is used. No font host or CDN either way.
- Existing guest orders keep working through their private links; there is no move of guest orders
  into accounts (F7 rule unchanged).
- The uncommitted `ui-polish` work in the working tree is the starting point and is not discarded.
