# FreshBite: Requirements (Version 1, full)

> **What this file is:** the complete set of requirements for the FreshBite app that the course builds by the end of Session 6.
> - **Before Session 1:** the instructor gives it to Spec Kit to build the whole app (`FreshBite-SpecKit-Full-Build-Prompts.md`) and shows it live as "this is what we will build".
> - **During the course:** students write their own version in Session 3 (Lab 3.3). They compare it with this file, and copy it to `docs/REQUIREMENTS.md` if theirs drifted a lot.
>
> **How it is written:** every feature uses the same five parts we practise in Session 3:
> **What the user can do · Rules (with exact numbers) · When it goes wrong (the exact message) · Example · Not included.**
> If a line can't be checked with a yes or a no, it isn't finished.
>
> **Look and feel counts too.** The owner asked for a site that "looks nice". An AI that is told only the business rules builds the plainest page that passes them. Section 6 "Look and feel" (UI-1 to UI-15) turns "looks nice" into checkable rules, exactly as we do for "fast" and "secure", without fixing colours or fonts: it asks the agent for a premium design and for front-end code a senior engineer would approve.

---

## 1. The problem

FreshBite is a small Egyptian-food kitchen in **Dubai, UAE**. Customers order by phone and WhatsApp today. Some orders get lost, nobody knows what sells best, and regular customers retype their details every time.

Version 1 is a website where:
- customers create an account, order and pay online, and see their past orders
- staff manage orders, the menu and the stock, and see simple sales reports.

---

## 2. Who uses it

| Person | May do | May NOT do |
|---|---|---|
| **Visitor** (not logged in) | See the menu. Use a cart. Create an account or log in to order. | Place an order without logging in. See anyone's order. Change prices or totals. Open staff pages. |
| **Customer** (has an account, logged in) | Everything a visitor can do, plus place an order (name and mobile taken from the account, address filled in), pay cash on delivery or by card, see **their own** orders and their order history. | See another customer's orders or account. Change prices or totals. Order a sold-out or hidden item. Order fewer than 1 or more than 20 of one item. Open staff pages. |
| **Staff** (role ADMIN, logs in on the staff login) | See all orders, newest first. Move an order along the allowed status path. Cancel an order that is not delivered. Edit item price, stock and visible/hidden. See sales reports and download them as CSV. | See or store card numbers. Skip a status step. Change a delivered or cancelled order. See customers' passwords. |

---

## 3. Scope

### 3.1 In version 1
| # | Feature |
|---|---|
| **F1** | Menu by category |
| **F2** | Cart |
| **F3** | Checkout and order confirmation |
| **F4** | Card payment (Stripe hosted page, AED) |
| **F5** | Staff admin: orders and menu items |
| **F6** | Customer accounts |
| **F7** | Order history (customer) |
| **F8** | Sales reports (staff) |

### 3.2 Not in version 1 (later list)
- Discount codes and coupons
- Delivery tracking map, driver app
- Arabic language (English only in v1)
- Mobile app (the website works on phones)
- Reviews and ratings
- Refunds inside the website (staff refund by hand in the Stripe dashboard)
- "Order again" button, favourites, loyalty points
- Password reset by email (staff reset a customer's password by hand in v1)
- Several branches / kitchens

---

## 4. Shared rules (used by many features)

| ID | Rule |
|---|---|
| **R-1 Money** | Prices are in **AED** with 2 decimals, shown as `65.00 AED`. Totals are always calculated by the server from database prices, never taken from the browser. |
| **R-2 Mobile** | UAE mobile only: `05` + one of `0 2 4 5 6 8` + 7 digits (`0501234567`), or the same with `+971` instead of the first `0` (`+971501234567`). Spaces before and after are removed. |
| **R-3 Order status** | NEW → PREPARING → OUT_FOR_DELIVERY → DELIVERED. From NEW, PREPARING or OUT_FOR_DELIVERY an order may go to CANCELLED. Every other change is refused. |
| **R-4 Cancel returns stock** | A cancelled order adds its quantities back to stock. |
| **R-5 Price copied** | Each order keeps the item name and unit price as they were when it was placed. A later menu price change doesn't change old orders. |
| **R-6 Card orders** | A card order waits as AWAITING_PAYMENT. It becomes NEW (paid) only after the **server** confirms the payment with Stripe. Staff see it in the order list only after that. |
| **R-7 Time** | All times are shown in Dubai time (Asia/Dubai, GST, UTC+4). |
| **R-8 Order link** | Every order has a random, unguessable link (UUID). Plain numbers like `/orders/12` never open an order. |

---

## 5. Features

### F1 Menu
**What the user can do:** anyone can see the dishes grouped by category (Mains, Sandwiches, Desserts, Drinks), with a photo, name, short description and price, and pick a category (All, Mains, Sandwiches, Desserts, Drinks) to see only its dishes.

**Rules**
- Only visible (active) items are shown.
- An item with stock 0 shows "Sold out" and has no Add button.
- Prices follow R-1.
- The page meets UI-1 to UI-15: an inviting welcome section, easy category navigation and appetising dish cards in a responsive grid.

**When it goes wrong**
- No visible items at all → "Our menu is being updated. Please check back soon."

**Example:** Koshari, Mains, `65.00 AED`, stock 30 → shown with an Add button. Hawawshi, stock 0 → "Sold out".

**Not included:** text search, filters by price or diet, photos uploaded by staff (sample images are fine).

---

### F2 Cart
**What the user can do:** add dishes, change quantities, remove lines and see the total before checkout. The cart lives in the visitor's session.

**Rules**
- Quantity per item: **1 to 20**.
- Never more than the stock left.
- Hidden or sold-out items can't be added.
- The cart stores only item IDs and quantities. Prices are read fresh from the database every time the cart is shown.
- The header shows the number of items and the total.
- Adding, changing a quantity and removing happen **without reloading the page and without moving it** (UI-5). The server checks every rule in exactly the same way, and the same forms still work with JavaScript turned off.
- After a successful Add, the customer sees the confirmation "[item] added to your cart." (UI-5).

**When it goes wrong**
| Situation | Message the user sees | Result |
|---|---|---|
| Quantity 0, 21, negative or not a number | "Choose 1 to 20." | Cart unchanged |
| 6 asked, 5 left | "Sorry, only 5 left." | Cart unchanged |
| Item sold out or hidden | "Sorry, [item] is not available right now." | Cart unchanged |
| Quantity edited in the browser to 999 | "Choose 1 to 20." (server check) | Cart unchanged |

**Example:** add 2 × Koshari (65.00) + 1 × Basbousa (30.00) → total `160.00 AED`. Pressing Add on Koshari halfway down the menu: the page stays exactly where it is, the button confirms the add, the header changes to `1 item · 65.00 AED`, and "Koshari added to your cart." appears.

**Not included:** saving the cart to the account between devices.

---

### F3 Checkout and order confirmation
**What the user can do:** a logged-in customer (F6) checks their name and mobile, confirms or changes the delivery address, chooses cash on delivery or card, places the order, and sees a confirmation page with the order number, items, total and status.

**Rules**
- **Placing an order needs a logged-in customer account**, checked on the server. Visitors can still see the menu and use the cart without one.
- A visitor who presses "Checkout", opens checkout or sends the place-order form is sent to the customer login page, which shows "Log in to place your order." and the link "New here? Create an account". No order is created; stock and cart are unchanged. After logging in or signing up they come back to checkout with the cart kept.
- The checkout form does **not** ask for name or mobile: they are shown from the account under "Delivering to", with a "Change in My account" link. When the order is placed, the server takes them from the account and ignores any name or mobile sent by the browser.
- The address is filled in with the account's default address and may be changed for this order (the saved default doesn't change). An account without a default address gets the checkbox "Save as my default address", ticked by default. Address 5–300 characters, checked on the server; what the customer typed is kept after an error.
- Every order is linked to the customer's account and keeps its own copy of name, mobile and address.
- Staff (logged in on the staff login) can't open checkout or place orders: they get the "access denied" (403) page, and no order is created.
- Placing an order is **all or nothing**: create the order, reduce the stock and empty the cart succeed together, or nothing changes.
- If two customers order the last portion at the same moment, exactly one order succeeds.
- Totals are recalculated from the database (R-1), and prices are copied into the order (R-5).
- The order number is short and readable (`FB-0012`). The confirmation link follows R-8.

**When it goes wrong**
| Situation | Message |
|---|---|
| Not logged in, opens checkout or places an order | Sent to the customer login page with "Log in to place your order." No order is created, stock and cart unchanged. |
| Session ended while on checkout, then "Place order" | Same as above; after logging in, back to checkout with the cart kept. |
| Empty cart | "Your cart is empty." |
| Address invalid (also an empty address when the account has no default address) | "Enter your delivery address (5 to 300 characters)." |
| Item sold out since it was added | "[item] is no longer available." No order is created, stock unchanged. |

**Example:** Mona Ahmed is logged in (mobile `0501234567`, default address "12 Al Wasl Rd, Dubai"). At checkout she sees her name and mobile and the address already filled in, chooses cash and presses "Place order" without typing anything → confirmation page, order `FB-0007`, status NEW, total `160.00 AED`, listed in her "My orders".

**Not included:** delivery fee, delivery time slots, delivery outside Dubai.

---

### F4 Card payment (Stripe, AED)
**What the user can do:** choose Card at checkout and pay on Stripe's hosted payment page in AED.

**Rules**
- FreshBite has **no card-number field**. The card is typed only on Stripe's page (Stripe Checkout).
- The Stripe Checkout Session uses currency `aed`. Amounts are sent in **fils** (1 AED = 100 fils): `160.00 AED` → `16000`. Stripe's minimum card charge in AED is 2.00 AED; the cart minimum (1 item) is above it.
- On return, the server asks Stripe "is this session paid?" (`payment_status = paid`). It never trusts the return URL.
- Production adds a Stripe webhook (`checkout.session.completed`) so payment is confirmed even if the customer never returns.
- The secret key comes only from the environment variable `FRESHBITE_STRIPE_SECRET_KEY`. Test keys (`sk_test_…`) outside production.
- Locally, with no key set, a **simulated** payment page is used, so the course works without a Stripe account.

**When it goes wrong**
| Situation | Message / result |
|---|---|
| Card declined or customer presses Back/Cancel on Stripe | "Payment failed. Try another card or choose cash on delivery." Order not paid, stock returned, status CANCELLED. |
| Someone opens the return address by hand without paying | Order stays unpaid. "We could not confirm your payment." |
| Stripe unreachable when placing the order | "Card payment is unavailable right now. Please choose cash on delivery." No order is created. |

**Example (Stripe test mode):** card `4242 4242 4242 4242`, any future date, any CVC → paid. Card `4000 0000 0000 0002` → declined.

**Not included:** refunds in the website, saved cards, Apple Pay / Google Pay buttons (may appear automatically on Stripe's page; not tested in v1).

---

### F5 Staff admin: orders and menu items
**What the user can do:** staff log in at `/admin/login`. They see all orders newest first, move each order along the status path, cancel undelivered orders, and edit each item's price, stock and visible/hidden.

**Rules**
- Every `/admin` page needs the ADMIN role. Visitors and customers are sent to the staff login (visitors) or refused with 403 (logged-in customers).
- The staff password comes from `FRESHBITE_ADMIN_PASSWORD` and is stored only as a bcrypt hash.
- Status changes follow R-3. Cancel follows R-4.
- Price 0.01–10,000.00 with up to 2 decimals. Stock 0–10,000 whole numbers. Both checked on the server.
- The order list shows 20 orders per page.

**When it goes wrong**
| Situation | Message |
|---|---|
| Wrong username or password | "Wrong username or password." (same message for both) |
| NEW → DELIVERED | "This status change is not allowed." Status stays NEW. |
| Price `-5`, `0` or `5.555` | "Enter a price from 0.01 to 10,000.00 with up to 2 decimals." Price unchanged. |
| Stock `-1` or `20000` | "Stock must be 0 to 10,000." Stock unchanged. |

**Example:** order FB-0007 NEW → PREPARING → OUT_FOR_DELIVERY → DELIVERED, then "Cancel" is no longer offered.

**Not included:** several staff roles (kitchen vs manager), adding new dishes with photos (staff edit the existing list; adding is a later item).

---

### F6 Customer accounts
**What the user can do:** a visitor can create an account, log in and log out. A logged-in customer can update their name, mobile and default address. An account is needed to place an order (F3); browsing the menu and using the cart don't need one.

**Rules**
- Sign-up fields: name (2–80), email (valid format, unique, stored in lower case), mobile (R-2), password, default address (optional, 5–300).
- Password: **10 to 64 characters**, at least one letter and one digit. Stored only as a bcrypt hash; never logged or shown.
- After **5 wrong passwords in a row**, that account is locked for **15 minutes**.
- Customer login is at `/login`; staff login stays separate (`/admin/login`). A customer account can never get the ADMIN role through the website.
- Session ends after 30 minutes without activity, or on "Log out".
- All forms are protected with the CSRF token.

**When it goes wrong**
| Situation | Message |
|---|---|
| Email already used | "An account with this email already exists. Log in instead." |
| Name invalid | "Enter your name (2 to 80 characters)." |
| Mobile invalid | "Enter a UAE mobile number, e.g. 0501234567 or +971501234567." |
| Weak password | "Use 10 to 64 characters with at least one letter and one number." |
| Wrong email or password | "Wrong email or password." (never say which one) |
| Locked | "Too many attempts. Try again in 15 minutes." |

**Example:** sign up as `sara@example.com`, `0551234567`, password `Fresh2026bite` → logged in; checkout shows her name and mobile, and fills in her default address if she saved one.

**Not included:** password reset by email, login with Google/Apple, deleting the account from the website (done by staff on request in v1).

---

### F7 Order history
**What the user can do:** a logged-in customer opens "My orders" and sees their own orders, newest first, and opens any one to see its details and current status.

**Rules**
- Every order the customer placed appears (every order belongs to an account, F3).
- **Ownership check on the server:** a customer can open an order only if it belongs to their account (or through the private R-8 link). Changing an ID in the address bar never shows another customer's order.
- 10 orders per page. Each row: order number, date (R-7), number of items, total (R-1), status, paid/unpaid.
- Unpaid cancelled card orders are shown as "Payment failed".

**When it goes wrong**
| Situation | Result |
|---|---|
| Not logged in, opens `/account/orders` | Sent to the customer login page. |
| Opens another customer's order | "Order not found." (404). It does not say the order exists. |
| No orders yet | "You have no orders yet." with a link to the menu. |

**Example:** Sara has 3 orders → "My orders" lists FB-0012, FB-0009, FB-0004.

**Not included:** "Order again", invoices as PDF, cancelling from the customer side.

---

### F8 Sales reports (staff)
**What the user can do:** staff open "Reports" and choose a date range to see daily sales, the top-selling items and totals by payment method, and download the data as CSV.

**Rules**
- Staff only (ADMIN role), same as F5.
- Date range: default **last 7 days** including today. Longest range **366 days**. "From" can't be after "To". Days follow Dubai time (R-7).
- **Counted orders:** status NEW, PREPARING, OUT_FOR_DELIVERY or DELIVERED and paid (or cash). CANCELLED and AWAITING_PAYMENT are not counted.
- **Daily sales table:** date, number of orders, revenue (AED), average order value (AED). Days with no orders show 0.
- **Top items:** top 10 by quantity sold, with revenue per item, using the copied order prices (R-5).
- **By payment method:** cash vs card: number of orders and revenue.
- **CSV export** of the daily table and the top items. **No personal data** in the CSV (no names, mobiles, addresses, emails).
- A report for 366 days with 10,000 orders loads in under **3 seconds**.

**When it goes wrong**
| Situation | Message |
|---|---|
| From after To | "The start date must be before the end date." |
| Range longer than 366 days | "Choose a range of up to 366 days." |
| No orders in range | "No sales in this period." (tables show zeros) |

**Example:** 1–7 Dec: 42 orders, revenue `5,670.00 AED`, average `135.00 AED`; top item Koshari (68 portions); cash 25 orders / card 17 orders.

**Not included:** charts (tables only in v1), profit and cost of goods, VAT reports, emailing reports.

---

## 6. Quality rules (how well it must work; each is a yes/no check)

### Security
- **SEC-1** Passwords and API keys are never in code or in files saved in git. They come from environment variables: `FRESHBITE_ADMIN_PASSWORD`, `FRESHBITE_STRIPE_SECRET_KEY`, `FRESHBITE_DB_PASSWORD`.
- **SEC-2** Staff and customer passwords are stored only as bcrypt hashes.
- **SEC-3** Every form is protected against cross-site request forgery (CSRF). A form sent without the token is refused.
- **SEC-4** Nobody can see another person's order or account: unguessable private order links (R-8) plus an ownership check on the "My orders" pages (F7), the ADMIN role for staff pages.
- **SEC-5** FreshBite never shows, stores or logs a card number.
- **SEC-6** Every input (quantity, name, mobile, email, password, address, price, stock, dates) is checked on the server, not only in the page.
- **SEC-7** Error pages never show technical details (stack traces, SQL).
- **SEC-8** No new library is added without the product owner's OK.

### Privacy (UAE)
- **PRI-1** We store only what we need: for each customer account: name, email, mobile, password hash, address and their orders. No birthday, no Emirates ID, no card data.
- **PRI-2** A list of every piece of personal data (what, where, who can see it, how long we keep it) is reviewed with legal/compliance before launch, against the UAE Personal Data Protection Law (Federal Decree-Law No. 45 of 2021). *Check its current status and executive regulations before launch; this is not legal advice.*
- **PRI-3** Logs never contain passwords, card data or full addresses.

### Reliability
- **REL-1** Placing an order is all or nothing (see F3).
- **REL-2** The database is backed up daily, and a restore is tested before launch.
- **REL-3** Every release has a written rollback plan (previous git tag + backup).

### Usability
- **USE-1** Every page works on a small phone without sideways scrolling, and every tap target is comfortably large (see UI-4, UI-9).
- **USE-2** Error messages are in plain words and say what to do next.
- **USE-3** Every input has a label; pages work with the keyboard.

### Look and feel (UI/UX design and front-end quality)
**Direction:** customers should *love* using FreshBite and the owner should be proud to share it: premium, modern and beautiful, with a personality that fits the brand (a warm, home-style Egyptian kitchen in Dubai). The quality bar is the best food-delivery apps, not a form.
No colours, fonts or sizes are fixed here **on purpose**: the agent works as a senior product designer and front-end engineer, **proposes** the design system, and the owner approves it in the plan. Every rule below is still a yes/no check.

**UI/UX design**
- **UI-1 Design system first.** Before building pages, the agent proposes a small design system that fits the brand mood: colour palette (primary, accent, neutrals, success, danger) with contrast checked, a type scale (display + body font, open-licence or system fonts, self-hosted), spacing scale, corner radius, shadows and motion timings. It is written in `docs/DESIGN.md` and coded once as design tokens. Every page uses only these tokens.
- **UI-2 Premium visual quality.** Clear visual hierarchy (one main action per screen), generous white space, consistent alignment on a grid, polished details (depth, hover and pressed states). A product owner would choose it over a website-builder template.
- **UI-3 Imagery.** Products are shown with appetising images in one consistent shape; a missing image shows a designed, branded fallback, never a broken-image icon. Images are free-licence, saved in the project (never hot-linked) and credited in a `CREDITS.md` next to them.
- **UI-4 Responsive by design.** Mobile-first, and it looks *designed* (not just squeezed) on phone, tablet and desktop. No sideways scrolling, comfortable reading width, and the key navigation (cart, categories, main action) is always within easy reach.
- **UI-5 Instant feedback.** Every action answers immediately and where it happened (working, success, refused). Actions that change something on the page (add to cart, change a quantity, remove) update it **without reloading the page and without moving it**, and can't be sent twice by double-clicking.
- **UI-6 Every state designed.** Empty, loading, error, success, sold-out or disabled, and first-visit states each have a designed look, a plain-language message and a clear next step.
- **UI-7 Purposeful motion.** Subtle micro-interactions that explain what happened; nothing moves by itself or pushes content around unexpectedly; all animation is off when the visitor's system asks for reduced motion.
- **UI-8 Friendly forms.** Visible labels, the right keyboard for each field on phones, errors next to the field in plain words, typed values kept after an error, and the first wrong field gets the focus.
- **UI-9 Accessible.** WCAG 2.2 AA: readable contrast, full keyboard use with a visible focus, labels and alt text, large enough tap targets. Chrome Lighthouse Accessibility score 90 or more on every page.
- **UI-10 One family.** Customer and staff pages share the same design system; staff pages are denser and data-first (tables, status pills, clear filters).

**Front-end code quality**
- **UI-11 Semantic, reusable markup.** Semantic HTML (header, nav, main, section, button, form); shared pieces (header, footer, cards, buttons, form fields, messages) are reusable page fragments, not copy-paste.
- **UI-12 Clean CSS.** Design tokens as CSS variables in one place; no inline styles, no magic numbers outside the tokens, no `!important` patches; organised into base, layout, components and utilities; modern layout (grid, flexbox, fluid sizes).
- **UI-13 Progressive JavaScript.** Small, plain, unobtrusive scripts (no framework, no CDN, no build step); every form still works with JavaScript off and the server enforces every rule either way; no errors in the browser console.
- **UI-14 Fast front end.** Images in a modern format, sized for their slot and lazy-loaded below the first screen; fonts self-hosted with a good fallback; Lighthouse Performance 90 or more on the menu page.
- **UI-15 Visual check before "done".** Each changed page is opened in a real browser at phone and desktop width, compared with UI-1 to UI-14, gaps fixed, and screenshots saved in `docs/screenshots/` so the owner can compare versions.

### Performance
- **PERF-1** The menu loads in under 2 seconds with 50 shoppers at once.
- **PERF-2** "Place order" answers in under 3 seconds (excluding the time on Stripe's page).
- **PERF-3** Reports: see F8 (under 3 seconds for 366 days).

---

## 7. Data (what is stored)

| Table | Main fields | Notes |
|---|---|---|
| `menu_item` | name, description, category, price (AED), stock, active | price 0.01–10,000; stock 0–10,000 |
| `customer` | name, email (unique, lower case), mobile, default address, password hash, failed attempts, locked until, created at | F6 |
| `customer_order` | public id (UUID), order number, customer (link to `customer`, required), name, mobile, address, status, payment method, paid, Stripe session id, total (AED), created at | every order belongs to a customer account (F3) |
| `order_line` | order, item id, item name, unit price, quantity | prices copied (R-5) |

Staff is a single account from environment variables in v1 (no staff table).

---

## 8. Stack (fixed for the course)

Java 21, Spring Boot 4, Maven, Thymeleaf pages, Spring Data JPA, Spring Security, MySQL 8.4 (H2 for local runs and tests), Stripe Java library with Stripe Checkout.

Front end: hand-written CSS built on the design tokens of UI-1 (UI-12), and plain JavaScript (no framework, no build step, no CDN) in `static/js/` for the interactions in UI-5 (UI-13). "No framework" means no React, Vue or Bootstrap; it does **not** mean a plain-looking page. Every form must still work with JavaScript turned off (progressive enhancement), and every rule is enforced on the server either way.

---

## 9. Test plan for payments (Stripe test mode, AED)

| Case | Card / action | Expected |
|---|---|---|
| Success | `4242 4242 4242 4242` | Order NEW, paid, shown to staff |
| Declined | `4000 0000 0000 0002` | "Payment failed…", stock returned |
| Needs 3-D Secure | `4000 0025 0000 3155`, approve the test pop-up | Paid |
| Customer cancels on Stripe | Press Back | "Payment failed…", stock returned |
| Fake return | Open `/payment/return?session_id=cs_test_fake` by hand | Not paid |

Test card numbers are from Stripe's testing documentation (docs.stripe.com/testing). Check them again before teaching.
