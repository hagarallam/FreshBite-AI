# Quickstart: check feature 006 by hand

## Before you start

- Windows Command Prompt, in the project folder.
- Build and run the tests: `mvnw verify` (report the real summary line).
- Run locally on H2 with the sample data: `mvnw spring-boot:run`, then open http://localhost:8080
- Make a test customer at http://localhost:8080/signup (fake details), once with a default address
  and once without.
- Check every page at **375 px** and **1280 px** (browser developer tools, device toolbar).
  Screenshots go to `docs/screenshots/` (see the list at the end).

Details of routes and texts: [contracts/ui-routes.md](contracts/ui-routes.md). Dishes and fields:
[data-model.md](data-model.md).

## 1. Menu look and dishes (User Stories 2 and 3)

1. Open `/`. You should see:
   - the green header;
   - the banner with "Fresh every day", the heading, a search box and a large dish photo;
   - the strip "Delivery within Dubai · Cash on delivery or card · Cooked fresh every day";
   - "Our menu" with "27 dishes";
   - the chips with "All" selected;
   - the headings Mains, Sandwiches, Desserts and Drinks, each with its own grid.
2. Count: 6 Mains, 7 Sandwiches, 7 Desserts, 7 Drinks. Fatta is not shown. Hawawshi shows
   "Sold out" in greyscale with no Add button.
3. Every card has its own square photo, name, two-line description, price, "per plate" (or the
   right portion) and a pill "+ Add" beside the price. There are no broken images.
4. Point at a card with the mouse: it lifts and the photo zooms gently. Turn on "reduce motion" in
   the OS: nothing moves.
5. At 375 px: one card per row, chips scroll sideways inside their row, and the page never scrolls
   sideways. At 1280 px: 4 cards per row.
6. No orange anywhere except the cart-count badge.

## 2. Search and chips (User Story 1)

1. Type `kosh`: only Koshari stays, "1 dish", the page does not move, and the address shows
   `?q=kosh`.
2. Type `pizza`: `No dishes match "pizza".` with "Clear search". Press it: everything is back.
3. Tap "Desserts": only the Desserts heading and cards; then type `om`: only Om Ali.
4. Search `juice` with "All": only Drinks remains, with its heading.
5. Search `fatta`: no match. Search `hawawshi`: card shown as "Sold out".
6. Add Koshari from a search result: "Added ✓", toast, header updates, no reload.
7. Paste 101 characters: "Use up to 100 characters." and every dish shown.
8. Open `/?category=PIZZA`: the full menu ("All"). Open `/?q=%3Cscript%3E`: the text is shown as
   plain text, no error.
9. **JavaScript off** (developer tools → disable JavaScript):
   - search `basbousa` and press Enter → only Basbousa;
   - tap "Desserts" → filtered;
   - press Add on Basbousa → back on `/?q=basbousa&category=desserts` with the cart updated and
     no jump.

## 3. Checkout needs a login (User Story 4)

1. Log out. Add 2 Koshari. Press "Checkout" on the cart → the login page with "Log in to place
   your order." and "New here? Create an account".
2. Log in → back on checkout with 2 Koshari.
3. Log out, add again, follow "New here? Create an account", sign up → back on checkout with the
   cart kept.
4. Log in as staff at `/admin/login`, open `/checkout` → the 403 page.
5. As a visitor, send the checkout form without the page (for example an old saved page): no
   order, and you land on the login page.

## 4. Checkout without retyping (User Story 5)

1. Logged in with a default address: checkout shows "Delivering to" with your name and mobile
   (no input boxes) and your address already filled in. Choose Cash and press "Place order" →
   confirmation; the order is in "My orders".
2. Logged in without a default address:
   - the address is empty and "Save as my default address" is ticked;
   - press "Place order" empty → "Enter your delivery address (5 to 300 characters)." and
     nothing saved;
   - type an address and place the order → the next checkout shows it filled in;
   - untick the box on another account → nothing saved.
3. Change the address on checkout for one order: the order uses it, and "My account" still shows
   the old default.
4. Change your mobile in "My account": your old orders still show the old mobile.
5. Card with the simulated page, then press Cancel → back on checkout with "Payment failed…" and
   your address still there.

## 5. Cart and checkout look (User Story 6)

1. **Cart**:
   - "Your cart", one rounded card per line, and round `−`/`+` buttons;
   - the bin icon removes the line with a fade, no reload;
   - "Order summary" shows the items, the total in AED and a big "Checkout" button, and no
     delivery fee;
   - at 1024 px and wider the summary sits on the right; at 375 px it is below.
2. **Keyboard**: Tab through search, chips, Add, stepper, bin and checkout; every focus outline is
   visible.

## 6. Data and photos

1. `static/images/dishes/CREDITS.md` has one row per photo: source page, photographer, licence,
   date.
2. Every photo file is ≤ 150 KB and square (the test suite checks this too).
3. MySQL only: on an existing database run the upgrade block in `db/mysql/schema.sql` before
   starting with `-Dspring-boot.run.profiles=mysql`. The rollback statement is next to it.

## Screenshots to save (375 and 1280 px each)

`menu`, `menu-search`, `menu-no-match`, `menu-added`, `cart`, `cart-empty`, `login-checkout`,
`checkout`, `checkout-no-address`, plus the existing staff pages (to show the green tokens).
