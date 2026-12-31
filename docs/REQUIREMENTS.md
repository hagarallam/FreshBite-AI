# FreshBite: Requirements (Version 1, full)

> **What this file is:** the complete set of requirements for the FreshBite app that the course builds by the end of Session 6.
> - **Before Session 1:** the instructor gives it to Spec Kit to build the whole app (`FreshBite-SpecKit-Full-Build-Prompts.md`) and shows it live as "this is what we will build".
> - **During the course:** students write their own version in Session 3 (Lab 3.3). They compare it with this file, and copy it to `docs/REQUIREMENTS.md` if theirs drifted a lot.
>
> **How it is written:** every feature uses the same five parts we practise in Session 3:
> **What the user can do · Rules (with exact numbers) · When it goes wrong (the exact message) · Example · Not included.**
> If a line can't be checked with a yes or a no, it isn't finished.
>
> **Look and feel counts too.** The owner asked for a site that "looks nice". An AI that is told only the business rules builds the plainest page that passes them. Section 6 "Look and feel" (UI-1 to UI-12) turns "looks nice" into checkable rules, exactly as we do for "fast" and "secure".

---

## 1. The problem

FreshBite is a small Egyptian-food kitchen in **Dubai, UAE**. Customers order by phone and WhatsApp today. Some orders get lost, nobody knows what sells best, and regular customers retype their details every time.

Version 1 is a website where:
- customers order and pay online, and regular customers can keep an account and see their past orders
- staff manage orders, the menu and the stock, and see simple sales reports.

---

## 2. Who uses it

| Person | May do | May NOT do |
|---|---|---|
| **Visitor / guest** (not logged in) | See and search the menu. Use a cart. Create an account or log in to order. See **their own** order placed as a guest before login was required, through its private link. | Place an order without logging in. See anyone else's order. Change prices or totals. Open staff pages. |
| **Customer** (has an account, logged in) | Everything a visitor can do, plus place an order (name and mobile taken from the account, address filled in), pay cash on delivery or by card, see **their own** order through its private link, and see **their own** order history. | See another customer's orders or account. Change prices or totals. Order a sold-out or hidden item. Order fewer than 1 or more than 20 of one item. Open staff pages. |
| **Staff** (role ADMIN, logs in on the staff login) | See all orders, newest first. Move an order along the allowed status path. Cancel an order that is not delivered. Edit item price, stock and visible/hidden. Reset a customer's password (F6). See sales reports and download them as CSV. | See or store card numbers. Skip a status step. Change a delivered or cancelled order. See customers' passwords. |

---

## 3. Scope

### 3.1 In version 1
| # | Feature |
|---|---|
| **F1** | Menu by category, with search |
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
- Password reset by email (staff reset a customer's password on a staff page in v1, see F6)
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
**What the user can do:** anyone can see the dishes, each with a photo, name, short description, price and portion ("per plate"), show only one category (Mains, Sandwiches, Desserts, Drinks) or "All", and search the dishes by typing part of a name or an ingredient.

**Rules**
- Only visible (active) items are shown, in the menu and in search results.
- An item with stock 0 shows "Sold out" and has no Add button, in the menu and in search results.
- Prices follow R-1.
- The search box is labelled "Search dishes" and shows the hint "Search koshari, basbousa, karkadeh…".
- Search matches dishes whose name or description contains the typed text, ignoring capital letters and spaces before and after. Part of a word matches ("kosh" finds Koshari). Only spaces counts as empty: every dish is shown.
- Search text is at most **100 characters** after trimming, checked on the server. Special characters are plain text.
- The chips "All", "Mains", "Sandwiches", "Desserts", "Drinks" filter the dishes in place; "All" is selected when the page opens. Search and the chosen chip apply together. An unknown category is treated as "All".
- The menu section shows how many dishes are shown: "1 dish" or "[n] dishes".
- With JavaScript on, search and chips update the dishes as the visitor types or taps, without reloading or moving the page. With JavaScript off, the same search box and chips load the menu again with the search text kept in the box, and pressing Add brings the visitor back to the menu with the same search text and category (no `#anchor`, no scrolling).
- The sample menu has at least **24** visible dishes, at least 5 in each category, each with its own photo (UI-11).
- The page looks and behaves as UI-1 to UI-6 and UI-9 to UI-12 describe: welcome banner with search, reassurance strip, category chips, dish cards with photos in a responsive grid.

**When it goes wrong**
| Situation | Message |
|---|---|
| No visible items at all | "Our menu is being updated. Please check back soon." (shown instead of any search message) |
| No dish matches the search | `No dishes match "[text]".` with a "Clear search" button that clears the search and selects "All" |
| Search text longer than 100 characters | "Use up to 100 characters." Every dish is shown. |

**Example:** Koshari, Mains, `65.00 AED`, stock 30 → shown with an Add button. Hawawshi, stock 0 → "Sold out". Typing "kosh" → only Koshari, "1 dish". Typing "pizza" → `No dishes match "pizza".` Searching "fatta" (hidden) → no match.

**Not included:** search suggestions, spelling variants ("taamiya" for "taameya"), sorting, search in other languages.

---

### F2 Cart
**What the user can do:** add dishes, change quantities, remove lines and see the total before checkout. The cart lives in the visitor's session.

**Rules**
- Quantity per item: **1 to 20**.
- Never more than the stock left.
- Hidden or sold-out items can't be added.
- The cart stores only item IDs and quantities. Prices are read fresh from the database every time the cart is shown.
- The header shows the number of items and the total.
- Adding, changing a quantity and removing happen **without reloading the page and without moving it** (UI-7, UI-8). The server checks every rule in exactly the same way, and the same forms still work with JavaScript turned off.
- After a successful Add, the customer sees the confirmation "[item] added to your cart." (UI-7).
- A dish that is in the cart shows its quantity on its menu card, with `−` and `+` to change it by one (UI-6). `−` at 1 takes the dish out of the cart.

**When it goes wrong**
| Situation | Message the user sees | Result |
|---|---|---|
| Quantity 0, 21, negative or not a number | "Choose 1 to 20." | Cart unchanged |
| 6 asked, 5 left | "Sorry, only 5 left." | Cart unchanged |
| Item sold out or hidden | "Sorry, [item] is not available right now." | Cart unchanged |
| Quantity edited in the browser to 999 | "Choose 1 to 20." (server check) | Cart unchanged |
| The request fails (no connection, server error, or the session has expired) | "Something went wrong. Please try again." | Cart unchanged |

**Example:** add 2 × Koshari (65.00) + 1 × Basbousa (30.00) → total `160.00 AED`. Pressing Add on Koshari halfway down the menu: the page stays exactly where it is, the button turns into `− 1 +`, the header changes to `1 item · 65.00 AED`, and "Koshari added to your cart." appears for 3 seconds.

**Not included:** saving the cart to the account between devices.

---

### F3 Checkout and order confirmation
**What the user can do:** a logged-in customer (F6) checks their name and mobile, confirms or changes the delivery address, chooses cash on delivery or card, places the order, and sees a confirmation page with the order number, items, total and status.

**Rules**
- **Placing an order needs a logged-in customer account**, checked on the server. Visitors can still see the menu and use the cart without one.
- A visitor who presses "Checkout", opens checkout or sends the place-order form is sent to the customer login page, which then shows "Log in to place your order." and the link "New here? Create an account". No order is created and stock and cart are unchanged. After logging in or signing up (and after a forced "Choose a new password" step, F6) they come back to checkout with the cart kept.
- The checkout form does **not** ask for name or mobile. They are shown from the account under "Delivering to" with a "Change in My account" link.
- The address field is filled with the account's default address when there is one and may be changed for this order; changing it does not change the saved default address. When the account has no default address, checkout shows the checkbox "Save as my default address", ticked by default; if it is ticked and the order is placed, the typed address becomes the default address (nothing is saved if the order is not placed). Address 5–300 characters, checked on the server; what the customer typed is kept after an error.
- When the order is placed, the server takes name and mobile from the account at that moment and ignores any name or mobile sent by the browser. The order is linked to the account and keeps its own copy of name, mobile and address, so later account changes don't change it.
- Staff (logged in on the staff login) can't open checkout or place customer orders: they get the "access denied" (403) page, and no order is created.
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
| Name invalid (sign-up and My account, F6) | "Enter your name (2 to 80 characters)." |
| Mobile invalid (sign-up and My account, F6) | "Enter a UAE mobile number, e.g. 0501234567 or +971501234567." |
| Address invalid (also an empty address when the account has no default address) | "Enter your delivery address (5 to 300 characters)." |
| Item sold out since it was added | "[item] is no longer available." No order is created, stock unchanged. |

**Example:** Mona Ahmed is logged in (mobile `0501234567`, default address "12 Al Wasl Rd, Dubai"). At checkout she sees her name and mobile, the address already filled in, chooses cash and presses "Place order" without typing anything → confirmation page, order `FB-0007`, status NEW, total `160.00 AED`, listed in her "My orders".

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
**What the user can do:** staff log in at `/admin/login`. They see all orders newest first, move each order along the status path, cancel undelivered orders, edit each item's price, stock and visible/hidden, add new dishes, and upload, replace or remove the photo of any dish.

**Rules**
- Every `/admin` page needs the ADMIN role. Visitors and customers are sent to the staff login (visitors) or refused with 403 (logged-in customers).
- The staff password comes from `FRESHBITE_ADMIN_PASSWORD` and is stored only as a bcrypt hash.
- Status changes follow R-3. Cancel follows R-4.
- Price 0.01–10,000.00 with up to 2 decimals. Stock 0–10,000 whole numbers. Both checked on the server.
- The order list shows 20 orders per page.
- The staff username is `admin`. After **5 wrong logins in a row** (wrong username or wrong password), the staff login is locked for **15 minutes**, even for the right password.
- Cancelling an order first asks "Cancel order FB-0007?" (with that order's number) with "Yes" and "No". Only "Yes" cancels.
- While the order list is open, the page checks **every 30 seconds** for new orders (new cash orders, or card orders that have just been paid). If there are any, it shows "New orders: reload to see them" without moving the page. This check does not count as activity: the staff session still ends after **30 minutes** without activity.
- **Add a dish** (Dishes page, "Add a dish"): Name 2–80 characters, not already used by another dish (ignoring capital letters and spaces before and after; hidden dishes count); Description 2–300 characters; Category Mains, Sandwiches, Desserts or Drinks; Portion plate, sandwich, piece, glass or bowl; Price and Stock as above; Photo optional; "Show on the menu" ticked by default. Spaces before and after are removed; everything is checked on the server. If anything is wrong, nothing is saved, each message appears under its field, and the other values stay in the form. A new visible dish is on the menu at once and works like every other dish. Dishes are never deleted: staff hide them.
- **Dish photo**: any dish can get one uploaded photo (in the add form, or on its row in the Dishes list). JPG or PNG only, at most **10 MB**, checked to be a real picture. Customers get a square version of about 800×800 px (never enlarged), at most 150 KB, the right way up, cut automatically to the centre square (the edges of the longer side are cut off; with JavaScript on, the form shows a preview of exactly that square before saving), with no hidden details from the original (location, date taken, camera or phone model). A new upload replaces the old photo, which is not kept. "Remove photo" first asks "Remove the photo of [item]?" with "Yes" and "No"; only "Yes" removes it. Uploaded photos are files in a photo folder on permanent storage (on Railway: a volume), one per dish, named after the dish id; they survive restarts and new deployments and are backed up with that folder, together with the database backup. In staging and production the site refuses to start without a photo folder. A dish shows its uploaded photo, else its sample photo, else the category placeholder (UI-11). The uploaded file's name is never used or shown.

**When it goes wrong**
| Situation | Message |
|---|---|
| Wrong username or password | "Wrong username or password." (same message for both) |
| 5 wrong logins in a row (locked) | "Too many attempts. Try again in 15 minutes." No login for 15 minutes. |
| NEW → DELIVERED | "This status change is not allowed." Status stays NEW. |
| Price `-5`, `0` or `5.555` | "Enter a price from 0.01 to 10,000.00 with up to 2 decimals." Price unchanged. |
| Stock `-1` or `20000` | "Stock must be 0 to 10,000." Stock unchanged. |
| No orders yet | "No orders yet." |
| Dish name empty, 1 character, or longer than 80 | "Enter a dish name (2 to 80 characters)." |
| Dish name already used by another dish | "A dish with this name already exists." |
| Description empty, 1 character, or longer than 300 | "Enter a description (2 to 300 characters)." |
| No category chosen, or an unknown one | "Choose a category." |
| No portion chosen, or an unknown one | "Choose a portion." |
| Photo not a JPG or PNG picture | "Choose a JPG or PNG photo." |
| Photo larger than 10 MB | "The photo must be 10 MB or smaller." |
| Dish added | "[name] added." |
| Photo uploaded or replaced (on the Dishes list) | "Photo saved." |
| Photo removed | "Photo removed." |

**Example:** order FB-0007 NEW → PREPARING → OUT_FOR_DELIVERY → DELIVERED, then "Cancel" is no longer offered.

**Not included:** several staff roles (kitchen vs manager), deleting dishes (staff hide them), changing an existing dish's name, description, category or portion, photo types other than JPG and PNG, sound or push alerts for new orders.

---

### F6 Customer accounts
**What the user can do:** a visitor can create an account, log in and log out. A logged-in customer can update their name, mobile and default address. An account is needed to place an order (F3); browsing the menu and using the cart don't need one. A customer who forgot their password phones the kitchen, and staff reset it.

**Rules**
- Sign-up fields: name (2–80), email (valid format, unique, stored in lower case), mobile (R-2), password, default address (optional, 5–300).
- Password: **10 to 64 characters**, at least one letter and one digit. Stored only as a bcrypt hash; never logged or shown.
- After **5 wrong passwords in a row**, that account is locked for **15 minutes**.
- Customer login is at `/login`; staff login stays separate (`/admin/login`). A customer account can never get the ADMIN role through the website.
- Session ends after 30 minutes without activity, or on "Log out".
- All forms are protected with the CSRF token.
- While an account is locked, further tries are not counted and don't make the lock longer: it ends 15 minutes after the 5th wrong password.
- **Staff reset of a customer password** (staff page, ADMIN role like every `/admin` page): staff look up the account by email and are asked "Reset the password for sara@example.com?" with "Yes" and "No". Only "Yes" resets. The site then creates a random **12-character** temporary password (following the password rule), stores only its hash, and shows it to staff **once**. The old password stops working, the lock is cleared, and the account's open sessions end.
- A temporary password works for **24 hours** after the reset. After logging in with it, the customer must choose a new password (same password rule) before using any other page; the temporary password then stops working.

**When it goes wrong**
| Situation | Message |
|---|---|
| Email empty or not a valid email address | "Enter a valid email address." |
| Email already used | "An account with this email already exists. Log in instead." |
| Weak password | "Use 10 to 64 characters with at least one letter and one number." |
| Wrong email or password | "Wrong email or password." (never say which one) |
| Locked | "Too many attempts. Try again in 15 minutes." |
| New password is the same as the temporary one | "Choose a password different from the temporary one." |
| Temporary password used 24 hours or more after the reset | "Wrong email or password." Staff reset again. |
| Staff look up an email that has no account | "No customer account has this email." Nothing changes. |

After a customer saves their account details: "Your details are saved." above the form.

After staff answer "Yes" to the reset question: "Temporary password for sara@example.com: [password]. Read it to the customer now. It is shown only once and works for 24 hours."

The page where a customer chooses a new password is titled "Choose a new password".

**Example:** sign up as `sara@example.com`, `0551234567`, password `Fresh2026bite` → logged in; checkout shows her name and mobile, and fills in her default address if she saved one.

**Not included:** password reset by email, login with Google/Apple, deleting the account from the website (done by staff on request in v1).

---

### F7 Order history
**What the user can do:** a logged-in customer opens "My orders" and sees their own orders, newest first, and opens any one to see its details and current status.

**Rules**
- Only orders placed **while logged in** to that account appear. Guest orders are not attached later.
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
| From or To empty or not a real date | "Enter a valid date." (the last 7 days are shown) |

**Example:** 1–7 Dec: 42 orders, revenue `5,670.00 AED`, average `135.00 AED`; top item Koshari (68 portions); cash 25 orders / card 17 orders.

**Not included:** charts (tables only in v1), profit and cost of goods, VAT reports, emailing reports.

---

## 6. Quality rules (how well it must work; each is a yes/no check)

### Security
- **SEC-1** Passwords and API keys are never in code or in files saved in git. They come from environment variables: `FRESHBITE_ADMIN_PASSWORD`, `FRESHBITE_STRIPE_SECRET_KEY`, `FRESHBITE_DB_PASSWORD`.
- **SEC-2** Staff and customer passwords are stored only as bcrypt hashes.
- **SEC-3** Every form is protected against cross-site request forgery (CSRF). A form sent without the token is refused.
- **SEC-4** Nobody can see another person's order or account: R-8 links for guests, an ownership check for customers (F7), the ADMIN role for staff pages.
- **SEC-5** FreshBite never shows, stores or logs a card number.
- **SEC-6** Every input (quantity, name, mobile, email, password, address, price, stock, dates) is checked on the server, not only in the page.
- **SEC-7** Error pages never show technical details (stack traces, SQL).
- **SEC-8** No new library is added without the product owner's OK.

### Privacy (UAE)
- **PRI-1** We store only what we need: name, mobile, address and orders for everyone; email and password hash for account holders. No birthday, no Emirates ID, no card data.
- **PRI-2** A list of every piece of personal data (what, where, who can see it, how long we keep it) is reviewed with legal/compliance before launch, against the UAE Personal Data Protection Law (Federal Decree-Law No. 45 of 2021). *Check its current status and executive regulations before launch; this is not legal advice.*
- **PRI-3** Logs never contain passwords, card data or full addresses.

### Reliability
- **REL-1** Placing an order is all or nothing (see F3).
- **REL-2** The database is backed up daily, and a restore is tested before launch.
- **REL-3** Every release has a written rollback plan (previous git tag + backup).

### Usability
- **USE-1** Every page works on a phone 375 pixels wide without sideways scrolling. Tap targets are at least 44 px.
- **USE-2** Error messages are in plain words and say what to do next.
- **USE-3** Every input has a label; pages work with the keyboard.

### Look and feel (brand, layout, interaction)
**Direction:** a warm, modern Egyptian street-food kitchen. Think of a good food-delivery app, not a form. Big appetising photos, generous white space, rounded cards, one bold accent colour, calm motion. Every page (customer and staff) uses the same design tokens.

- **UI-1 Colours.** All colours are CSS variables defined once at the top of `static/css/site.css`:
  `--fb-primary #166534` (deep green: buttons, links, selected chips, prices, focus outline) · `--fb-primary-dark #14532D` (hover) · `--fb-primary-soft #E8F3EC` (pale green: soft backgrounds such as the "Fresh every day" label and icon circles) · `--fb-accent #F97316` (orange: the cart-count badge only, with `--fb-ink` text; never text on white) · `--fb-ink #1C1917` (text) · `--fb-muted #57534E` (secondary text) · `--fb-cream #FFF8F0` (page background) · `--fb-surface #FFFFFF` (cards) · `--fb-sand #F1E4D3` (borders, chips) · `--fb-success #2F7D32` · `--fb-danger #B42318`.
  Text contrast is at least 4.5:1 (normal text) and 3:1 (text 24 px and larger).
- **UI-2 Type.** Headings use a display font (an open-licence font such as *Fraunces* or *Poppins*, the `.woff2` file served from `static/fonts/`, never from a third-party CDN), body text uses the system font stack. Body 16 px, line height 1.5; page title 32–40 px on desktop and 28 px on phones. Prices use tabular figures and bold weight. If the font file is missing, the fallback stack still looks right.
- **UI-3 Spacing and shape.** Spacing uses only the scale 4 · 8 · 12 · 16 · 24 · 32 · 48 · 64 px (CSS variables). Cards have 16 px rounded corners and a soft shadow; buttons are pill-shaped (fully rounded) and at least 44 px tall. No inline `style=""` attributes.
- **UI-4 Header and footer.** A sticky header (stays at the top while scrolling) shows the logo "FreshBite", and a cart button with an item-count badge and the total. A simple footer shows "FreshBite · Egyptian kitchen · Delivery within Dubai" and "Cash on delivery or card".
- **UI-5 Menu layout.** The menu page opens with a welcome banner: a small "Fresh every day" label, the heading "Egyptian home cooking, delivered across Dubai" (part of it in the primary green), one short supporting line, the F1 search box (pill-shaped, at least 48 px tall), and a large dish photo behind or beside the text, softened so the text keeps the UI-1 contrast. Below it, a reassurance strip with three points, each with a small icon in a pale-green circle: "Delivery within Dubai", "Cash on delivery or card", "Cooked fresh every day". Then the heading "Our menu" with the dish count ("[n] dishes") and the chips "All", "Mains", "Sandwiches", "Desserts", "Drinks", which filter the dishes in place (F1) and never scroll the page; below 640 px the chips scroll sideways inside their own row. With "All" selected, each category (Mains, Sandwiches, Desserts, Drinks, in that order) has its own heading followed by its own grid of dish cards; a chosen chip shows only that category's heading and grid, and a category with no matching dishes is left out (no empty heading). Dish cards sit in a grid: **1 column below 640 px, 2 columns from 640 px, 3 columns from 1024 px, 4 columns from 1200 px**; content no wider than 1280 px.
- **UI-6 Dish card.** Photo on top (square, cropped to fill, rounded top corners), then name, description (at most 2 lines, then "…"), and a bottom row with the price and its portion ("per plate", "per sandwich", "per piece", "per glass", "per bowl") on the left and a pill "+ Add" button (at least 44 px tall) on the right. When the dish is already in the cart, a quantity control `− [n] +` takes the place of the Add button: n is the quantity in the cart, the round `−` and `+` buttons are at least 44 px and look like the cart page stepper, and their accessible names are "Decrease quantity of [item]" and "Increase quantity of [item]", and screen readers read the number as "[item] in cart: [n]". `+` is greyed out when the quantity reaches the stock left or 20, whichever comes first; `−` at 1 takes the dish out of the cart and the card shows "+ Add" again. On devices with a mouse, the card lifts by 2–4 px with a stronger shadow and the photo zooms in slightly on hover (150–300 ms). A sold-out card shows its photo in greyscale with a "Sold out" badge on the photo, and no Add button or quantity control.
- **UI-7 Add without reload.** Pressing Add sends the request in the background (plain JavaScript `fetch`, with the CSRF token). The page **does not reload and does not scroll**. While waiting, the button shows "Adding…" and can't be pressed twice. On success the button turns into the quantity control `− 1 +` (UI-6), the header count and total update with a short pulse (at most 400 ms), and a toast at the bottom of the screen says "[item] added to your cart." with a "View cart" link, for 3 seconds. A refusal shows the exact F2 message in the same place in the danger colour, and the cart is unchanged. Pressing `−` or `+` on a card works the same way (no reload, no scroll, the header pulse, the new quantity announced to screen readers, focus stays on the button), without a toast. With JavaScript turned off, the same forms post normally and the visitor lands back on the menu with the same search and category.
- **UI-8 Cart page.** The heading "Your cart". From 1024 px: two columns, cart lines on the left and an "Order summary" card on the right that stays in view while scrolling (number of items, total, and a large primary "Checkout" button; no delivery fee line). Below 1024 px the summary sits under the lines. Each line is its own rounded card with a small photo, name, unit price ("65.00 AED / plate"), a quantity stepper `− [n] +` (round buttons, each at least 44 px), the line total and a bin-icon Remove button with the accessible name "Remove [item]". Changing the quantity or removing a line updates the line, total and header without reloading or moving the page; a removed line fades out in 200 ms. The empty cart shows a friendly icon, "Your cart is empty." and a "Browse the menu" button.
- **UI-9 Motion.** Transitions last 150–300 ms (ease-out). Nothing moves by itself except the toast and the header pulse. **The page never scrolls by itself**, not even when the visitor taps a category chip or types in the search box. With the system setting "reduce motion" on (`prefers-reduced-motion: reduce`), all animations are turned off.
- **UI-10 States and forms.** Every button and link has hover, pressed, keyboard-focus (3 px visible outline) and disabled styles. Form labels sit above inputs; inputs are at least 48 px tall; an error message appears under its field in the danger colour, the field gets a red border, and the first wrong field receives focus. Staff pages use the same tokens with a denser table layout and coloured status pills (NEW, PREPARING, OUT_FOR_DELIVERY, DELIVERED, CANCELLED, AWAITING_PAYMENT).
- **UI-11 Photos.** Every sample dish has a photo in `static/images/dishes/` (`.webp` or `.jpg`, at most 150 KB, about 800×800), with the dish name as `alt` text. Photos below the first row load lazily. All photos share one style: the dish centred on a plain light background, soft natural light, shot from above or at a slight angle. Photos are supplied or generated for the owner (or come from a free-licence source), are used only with the owner's written OK, are saved in the project (never hot-linked), and each one's source, maker or licence, and the date of the owner's OK are listed in `static/images/dishes/CREDITS.md`. A dish without a photo shows a branded placeholder (warm gradient with the dish's first letter or a simple food icon), never a broken-image icon. **Photos uploaded by staff** (F5) are stored by the site, not in the project, and are not listed in `CREDITS.md`: staff act for the kitchen, so uploading a photo counts as the owner's OK. They get the same square look (about 800×800, at most 150 KB).
- **UI-12 Visual check.** Before a page is called done, it is looked at in a real browser at **375 px and 1280 px** wide and checked against UI-1 to UI-11, and Chrome Lighthouse gives it an Accessibility score of at least 90. Each page has screenshots at both widths saved in `docs/screenshots/` so the product owner can compare versions.

### Performance
- **PERF-1** The menu loads in under 2 seconds with 50 shoppers at once.
- **PERF-2** "Place order" answers in under 3 seconds (excluding the time on Stripe's page).
- **PERF-3** Reports: see F8 (under 3 seconds for 366 days).

---

## 7. Data (what is stored)

| Table | Main fields | Notes |
|---|---|---|
| `menu_item` | name, description, category, price (AED), portion (plate, sandwich, piece, glass, bowl), stock, active | price 0.01–10,000; stock 0–10,000; name unique, ignoring capital letters (F5) |
| dish photo (a file, not a table) | one JPEG per dish in the photo folder, named after the dish id | F5; no personal data; not in the database; backed up with the photo folder (on Railway: the volume) |
| `customer` | name, email (unique, lower case), mobile, default address, password hash, failed attempts, locked until, must choose new password, temporary password expires at, created at | F6 |
| `customer_order` | public id (UUID), order number, customer (link to `customer`), name, mobile, address, status, payment method, paid, Stripe session id, total (AED), created at | every new order has a customer link (F3); only guest orders placed before login was required have none |
| `order_line` | order, item id, item name, unit price, quantity | prices copied (R-5) |

Staff is a single account from environment variables in v1 (no staff table).

---

## 8. Stack (fixed for the course)

Java 21, Spring Boot 4, Maven, Thymeleaf pages, Spring Data JPA, Spring Security, MySQL 8.4 (H2 for local runs and tests), Stripe Java library with Stripe Checkout.

Front end: hand-written CSS with the design tokens of UI-1 to UI-3, and plain JavaScript (no framework, no build step, no CDN) in `static/js/` for the interactions in UI-7 and UI-8. "No framework" means no React, Vue or Bootstrap; it does **not** mean a plain-looking page. Every form must still work with JavaScript turned off (progressive enhancement), and every rule is enforced on the server either way.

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
