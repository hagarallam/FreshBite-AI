# Research: Richer Menu with Search, and Checkout for Logged-in Customers

All open points from the spec were settled in `/speckit-clarify` (2026-12-20). This file records
the technical decisions the plan rests on.

## R1. Search: server rule plus in-page filtering

**Decision**:
- The **rule lives once, on the server**. `MenuService.menu(MenuFilter)`:
  - takes the visible dishes (already loaded for the menu);
  - keeps those whose name or description contains the search text;
  - compares after trimming and lower-casing both sides with `Locale.ROOT`;
  - applies the category.
- `GET /?q=…&category=…` renders the result. That is the no-JavaScript path, and the page always
  opens in a state the server worked out.
- **With JavaScript on**, the page always holds every visible dish. When `q` or `category` is in
  the address, the server marks the non-matching cards `hidden`. Each card carries
  `data-search="<name> <description>"` (lower case, written by the server) and
  `data-category="mains"`.
- `menu.js` then:
  - repeats the same "contains" check on `data-search` 150 ms after the last key;
  - shows or hides cards and section headings, updates the count and the "no match" message;
  - keeps the address in step with `history.replaceState`.
- It never calls `scrollTo` or `focus()` on anything off-screen.

**Rationale**:
- With 27 dishes, sending them all once is cheaper than a request per key, and results appear
  instantly (SC-002).
- The server rule stays the reference: tests check it directly, and a unit test of `menu.js`
  checks that its matching gives the same answers for the same inputs (`MenuScriptTest` runs the
  matching function on a fixed table of cases, the way `CartScriptTest` checks `cart.js`).

**Alternatives considered**:
- **A JSON search endpoint called on each key**: more requests, a loading state, a second
  rendering path for cards. Rejected.
- **A SQL `LIKE` query**: needs escaping of `%` and `_`, and gains nothing at this size. Rejected
  (the edge case "special characters are plain text" is free in memory).
- **Accent and spelling folding** ("taamiya"): out of scope (F1 "Not included").

## R2. Add without JavaScript keeps the view

**Decision**:
- Each Add form carries two hidden fields, `q` and `category`, filled by the server with the
  current checked filter.
- `CartController` (no-JS `POST /cart/add`) sends 303 to `/` with those two values. It runs them
  through `MenuService.filter(q, category)` first, so only a checked text (≤ 100 characters) and a
  known category key go into the address, built with `UriComponentsBuilder` (encoded).
- An empty filter gives a plain `/`.
- The fetch path (`X-Requested-With: fetch`) ignores both fields.

**Rationale**: UI-9 forbids `#anchor` redirects. A query string is a normal address, so the
visitor sees the same filtered dishes and the browser keeps the scroll position on reload where it
can.

**Alternatives considered**:
- **Storing the filter in the session**: hidden state that survives into later visits. Rejected.
- **The `Referer` header**: not reliable and not under our control. Rejected.

## R3. Login required at checkout: two layers

**Decision**:
1. **Security chain** (`siteChain`): `GET /checkout` and `POST /checkout` move from `permitAll`
   to `hasRole("CUSTOMER")`. The entry point now has a checkout case:
   - a non-background request to `/checkout` → 303 to `/login?from=/checkout` (not the generic
     403);
   - a background request → 401 with no body, as today; `checkout.js` handles 401 by going to
     `/login?from=/checkout`.
   - A logged-in staff session has `ROLE_ADMIN` only, so the access-denied path gives the
     existing 403 page (FR-025).
2. **Service**: `OrderService.placeOrder(cart, form, baseUrl, customerId)` returns a new
   `PlaceOrderResult.LoginRequired` when `customerId` is null, before any lock or write. The
   controllers turn it into the same login redirect or 401.
3. **Login page**: when `from` is `/checkout` (already whitelisted by `SafeReturnPath`), the page
   shows "Log in to place your order." above the form. Its sign-up link reads
   "New here? Create an account" and goes to `/signup?from=/checkout`.
   - The existing success handler already returns to `from`.
   - The existing forced "Choose a new password" step already keeps a whitelisted return path
     (`CustomerSessionFilter`).
   - The cart lives in the session, which survives login (only the session id changes), so the
     cart is kept.

**Rationale**: defence in depth. Security config changes are easy to get wrong, and the service
check makes "no order without an account" a business rule that tests can hit directly (SC-003).

**Alternatives considered**:
- **A check only in the controller**: rules belong in services (CLAUDE.md). Rejected.
- **Saving the POST in the request cache**: a replayed order POST after login is surprising and
  risky; the customer lands on checkout and presses "Place order" again. Rejected.

## R4. Name and mobile from the account, address saved once

**Decision**:
- `CheckoutForm` drops `name` and `mobile` and gains `saveAddress` (boolean). The `@InitBinder`
  allows only `address`, `paymentMethod`, `saveAddress` and `checkoutToken`, so a name or mobile
  sent by the browser is never bound (FR-024).
- Inside the order transaction, `OrderService` loads the `CustomerAccount` by id.
  - If it no longer exists → `LoginRequired`.
  - `CheckoutService.validate(form, account)`, where `account` is the `CustomerAccount` loaded in
    the order transaction, checks the address (existing rule and message) and
    the payment method, and builds `CheckoutDetails(account.name, account.mobile, address,
    method)`.
  - The order copies these as it does today, so later account changes never alter it.
- **Saving the address**: only when the form's `saveAddress` is true and the account's default
  address is empty at that moment. `CustomerAccount.setDefaultAddressIfMissing(address)` runs in
  the same transaction as the order. If the order is refused or rolled back, nothing is saved.
  Two tabs racing: the second sees an address already saved and leaves it.
- **The page**:
  - a "Delivering to" card (name, mobile, "Change in My account" link to `/account`);
  - the address field filled with the default address;
  - the checkbox only when the account has no default address, ticked by default;
  - with JavaScript off, an unticked checkbox sends nothing, which means false.
- **Failed card payment**: `PaymentService.Prefill` keeps only the address for the form (name and
  mobile are shown from the account anyway).

**Rationale**: matches the clarified answer. Keeping it in the order transaction keeps "all or
nothing" (REL-1).

**Alternatives considered**: read-only name/mobile inputs (still sent, so they still need
ignoring, and confusing to screen-reader users). Rejected.

## R5. Free-licence stock photos

**Decision**:
- **Sources**, in this order:
  1. Unsplash (Unsplash Licence) or Pexels (Pexels Licence): commercial use allowed, no
     permission needed;
  2. if no suitable photo exists there, Wikimedia Commons images under CC0, CC BY or CC BY-SA,
     with the attribution the licence requires.
- **Style**: dish centred, plain light background, soft light, from above or at a slight angle.
- **Processing**: each photo is cropped square, resized to exactly 800 × 800, saved as `.jpg` (quality
  about 75-80, progressive) or `.webp`, and kept at or under 150 KB. It is named with the
  existing slug rule (`DishPhotos.slug`).
- **Credits**: `static/images/dishes/CREDITS.md` gets one row per photo: dish, file, source page
  URL, photographer, licence, download date, and the date of the owner's OK (UI-11). The owner
  approved free-licence stock photos for the whole set on 2026-12-20.
- **No suitable photo**: the dish is replaced by another Egyptian dish that has one (spec
  Assumptions).
- **Tooling**: resizing is done once on the developer's machine, with any installed image tool,
  and the files are committed. It adds nothing to `pom.xml` or the runtime.
- **Checks**: a test checks that every sample dish has a file, that each file is ≤ 150 KB and
  exactly 800 × 800, and that `CREDITS.md` names every file with a non-empty owner OK date.

**Rationale**: the clarified answer (Q: who provides photos → free-licence stock). UI-11 already
allows free-licence sources.

**Risks**: some dishes (Kebda Eskandarani, Sobia) may have few good photos; the swap rule covers
it. CC BY-SA images need their attribution exactly; CREDITS.md holds it.

**Working notes (T040, 2026-12-21)**:
- Unsplash and Pexels only allow scripted downloads through their APIs, which need an account key
  that this project does not have (and adding one would be a secret to manage). Their web pages
  cannot be fetched by a script. So every photo comes from source 2, **Wikimedia Commons**, whose
  API returns each file's licence and author with the file. Only CC0, public domain, CC BY and
  CC BY-SA files at least 800 px on the short side were considered.
- Candidates per dish: the lead image of the dish's English Wikipedia article, then Commons search
  hits whose file name names the dish. They were compared on contact sheets and the clearest,
  best-lit, most centred photo was picked.
- The chosen file, page, author and licence of every dish are in
  `src/main/resources/static/images/dishes/CREDITS.md` (one row per photo), which is the working
  list.
- **Swap**: Sobia had no usable free-licence photo (only a branded can, and photos of places named
  Sobia), so it was replaced by **Lemon Mint Juice** (lamoon bel na'na'), same price, stock and
  portion. `data.sql`, `data-model.md` and `spec.md` were updated to match.
- Fatta and Taameya Sandwich reuse the earlier vetted Commons sources (`Egyptian_Fattah.jpg`, and a
  falafel-with-pita photo found in the second search); Tamr Hindi is cropped to the glass only so no
  brand shows.

## R6. No JavaScript framework

**Decision**: plain JavaScript in `static/js/`, as today. The owner's permission for a framework
is recorded in the spec and **not used**.

**Rationale**:
- The interactions are small: filter cards, mark a chip, update a count, handle a 401. They take
  about 150 lines in `menu.js`, plus a few lines in `checkout.js`.
- A framework would add a vendored bundle or a build step (the constitution forbids a CDN), a
  second way to render cards, and a harder no-JavaScript path.
- It would also need a constitution amendment and a CLAUDE.md change in their own change, for no
  visible gain to customers.

**Alternatives considered**:
- **Alpine.js or petite-vue, vendored**: small, but each is still a new library (SEC-8) and adds
  a template syntax on top of Thymeleaf. Rejected.
- **React or Vue with a build**: build step, duplicate rendering. Rejected.

**Revisit if**: a later feature needs client-side state across many pages (for example live
order tracking).

## R7. Green tokens and the new look

**Decision**:
- **Token values** in `site.css` follow the updated UI-1: `--fb-primary #166534`,
  `--fb-primary-dark #14532D`, `--fb-primary-soft #E8F3EC`, `--fb-accent #F97316` (cart badge
  only).
- Other existing tokens (`--fb-accent-soft` for the "Waiting for payment" pill, and similar) are
  re-pointed to green or neutral values so no orange is left except the badge (SC-010).
- **Contrast pairs**, checked: white on `#166534` 7.13:1; `#166534` on cream 6.77:1; ink on
  `#F97316` 6.24:1; `#166534` on `#E8F3EC` 6.27:1.
- **New components**, tokens only:
  - banner with a softened photo (a cream gradient overlay so the text keeps contrast);
  - pill search box (48 px);
  - reassurance strip;
  - chip row (scrolls sideways inside itself below 640 px);
  - square card photo with a hover zoom (`transform: scale(1.04)`, 200 ms, off under
    `prefers-reduced-motion`);
  - price and pill Add in one row;
  - cart line cards with round stepper buttons and a bin icon button;
  - "Order summary" card;
  - "Delivering to" card.
- **Icons**: small inline SVGs written by hand (truck, cash/card, leaf). No icon library.

**Rationale**: UI-1 to UI-11 as updated on 2026-12-20; one source of colour.

## R8. Portion column, sample dishes and the MySQL upgrade

**Decision**:
- **Data**:
  - new enum `Portion` (PLATE, SANDWICH, PIECE, GLASS, BOWL), stored by name;
  - `MenuItem.portion` is not null, default `PLATE`;
  - display "per plate", etc.;
  - staff pages don't edit it (F5 unchanged).
- **H2 / local**: `ddl-auto=create-drop` creates the column; `data.sql` sets it for every dish.
- **MySQL**: `schema.sql` gets the column and a check constraint for new databases, plus a
  commented "upgrade an existing database" block:
  `ALTER TABLE menu_item ADD COLUMN portion VARCHAR(10) NOT NULL DEFAULT 'PLATE', ADD CONSTRAINT chk_menu_item_portion CHECK (portion IN ('PLATE','SANDWICH','PIECE','GLASS','BOWL'));`
  It also gets the rollback (`ALTER TABLE menu_item DROP CHECK chk_menu_item_portion, DROP COLUMN portion;`),
  per REL-3. `MySqlSchemaFileTest` checks that the file and the entity agree.
- **Sample dishes**: 28, listed in [data-model.md](data-model.md#sample-dishes). Fake stock and
  prices, AED; Koshari 65.00 and Basbousa 30.00 kept for the F1/F2 examples; Fatta hidden,
  Hawawshi sold out. The F8 sample orders keep their dish names, so they still resolve.

**Rationale**: the portion text is shown on every card (UI-6), so it is data, not template logic.
A default keeps old rows valid.
