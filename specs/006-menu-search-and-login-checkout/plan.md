# Implementation Plan: Richer Menu with Search, and Checkout for Logged-in Customers

**Branch**: `006-menu-search-and-login-checkout` (spec directory name; no git branch created, work
is on `ui-polish`) | **Date**: 2026-12-20 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/006-menu-search-and-login-checkout/spec.md`, with
`docs/REQUIREMENTS.md` updated on 2026-12-20 (F1, F3, F6, section 2, UI-1, UI-5, UI-6, UI-8, UI-9,
UI-11, section 7).

## Summary

Three changes, shipped in this order (CLAUDE.md: one feature per change):

1. **F1: menu, search, more dishes, new photos** (User Stories 1-3).
   - The menu page gets a photo-led welcome banner with a search box, a strip of three
     reassurance points, the chips "All · Mains · Sandwiches · Desserts · Drinks", and a heading
     plus its own grid of square photo cards for each category.
   - **Search and chips work on the server** through `GET /?q=…&category=…`. `MenuService` filters
     visible dishes: name or description contains the text, ignoring case, at most 100
     characters. That is the no-JavaScript path and the only place the rule lives.
   - **With JavaScript on**, `menu.js` filters the cards already on the page as the visitor types
     or taps, using the same matching rule. There is no reload, no scrolling, and the address is
     kept in step with `history.replaceState` ([R1](research.md#r1-search-server-rule-plus-in-page-filtering)).
   - **Add with JavaScript off** posts the current `q` and `category` too. The cart sends the
     visitor back to the same filtered menu: no `#anchor`, no scrolling
     ([R2](research.md#r2-add-without-javascript-keeps-the-view)).
   - **Dishes**: `menu_item` gets a `portion` column ("per plate"). The sample data grows to 28
     dishes, 27 of them visible (7 per category, including the existing hidden Fatta and sold-out
     Hawawshi).
   - **Photos**: every dish gets a free-licence stock photo, 800 × 800, at most 150 KB, with its
     credits ([R5](research.md#r5-free-licence-stock-photos)).
   - **Look**: green design tokens (UI-1) and the new card and banner styles, using tokens only.
2. **F3/F6: checkout needs a customer login** (User Stories 4-5).
   - `/checkout` (GET and POST) requires `ROLE_CUSTOMER`:
     - a visitor goes to `/login?from=/checkout`, which shows "Log in to place your order." and
       "New here? Create an account";
     - a background request gets 401 and `checkout.js` goes to that login page;
     - staff get the 403 page.
   - **In the service too**: `OrderService.placeOrder` refuses an order without an account. It
     takes name and mobile from the account, read inside the order transaction; the browser no
     longer sends them.
   - **Saving the address**: when the account has no default address and "Save as my default
     address" is ticked, the address is saved in the same transaction as the order
     ([R3](research.md#r3-login-required-at-checkout-two-layers),
     [R4](research.md#r4-name-and-mobile-from-the-account-address-saved-once)).
3. **F2/F3 look: cart and checkout pages** (User Story 6). "Your cart" with rounded line cards, a
   bin-icon remove button and the "Order summary" card. Checkout shows a "Delivering to" card and
   no name or mobile inputs. No delivery fee.

**No JavaScript framework.** The owner allowed one if needed. Plain JavaScript covers every
interaction in about 150 lines, keeps the no-JavaScript path simple, and needs no build step, CDN
or constitution amendment ([R6](research.md#r6-no-javascript-framework)).

## Technical Context

**Language/Version**: Java 21 (`--release 21`), plain JavaScript (ES2017, no modules needed),
hand-written CSS.

**Primary Dependencies**: Spring Boot 4 starters already in `pom.xml` (`webmvc`, `thymeleaf`,
`data-jpa`, `security`, test starters), `stripe-java`.
- **No new library**, back end or front end (SEC-8).
- Image resizing for the sample photos is a one-off developer step done outside the build, not a
  project dependency ([R5](research.md#r5-free-licence-stock-photos)).

**Storage**: H2 (default, local runs and tests) and MySQL 8.4 (`mysql` profile).
- **One new column**: `menu_item.portion VARCHAR(10) NOT NULL DEFAULT 'PLATE'`, with a check
  constraint.
- `customer_order.customer_id` stays nullable: old guest orders keep no link. The service now
  refuses any new order without one.
- No new table or index.

See [data-model.md](data-model.md).

**Testing**: JUnit 5 with Spring Boot test slices and MockMvc (`spring-security-test` for logged-in
customers and staff), as in features 001-005. Every test has a plain-language `@DisplayName`.
Existing tests that relied on guest checkout are changed to log in first. Their assertions stay
as strict, and tests of the removed guest rule are replaced by tests of the new rule (see
"Existing tests affected").

**Target Platform**: server-rendered web site; current evergreen browsers on phones (375 px) and
desktops (1280 px).

**Project Type**: web application (single Spring Boot project, Thymeleaf pages, static JS/CSS).

**Performance Goals**:
- PERF-1: the menu loads in under 2 s with 50 shoppers, with 27 visible dishes.
- SC-002: in-page search results appear within 0.5 s of the visitor stopping typing (filtering is
  local, with a 150 ms pause after the last key).

**Constraints**:
- Every action works with JavaScript off (UI-7).
- No `#anchor` redirects and no page movement (UI-9).
- Tokens only: no inline styles, no new colours outside the tokens.
- Photos at most 150 KB each.
- No CDN.

**Scale/Scope**: 28 sample dishes (27 visible), about 4 pages changed (menu, cart, checkout,
login), 1 column added, 2 JavaScript files changed (`menu.js` rewritten, `checkout.js` small
change; `cart.js` unchanged unless the bin-button selector needs it), 28 photo files.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design (below).*

| Principle | Check | Result |
|---|---|---|
| I. Security and privacy | Checkout now needs `ROLE_CUSTOMER`, enforced in the security chain and again in `OrderService` (deny by default kept). Name and mobile come from the account, never the browser. The search text is validated (≤ 100 characters), matched as plain text in memory (no SQL built from it) and escaped by Thymeleaf. CSRF stays on for all forms. No new personal data; reports and CSV untouched. | Pass |
| II. Tested quality | Each change ships with tests for the happy path, every rule and message, the edge cases in the spec, and wrong input (`?q=` of 101 characters, `?category=PIZZA`, special characters, a post without login, a post as staff, a name or mobile sent by the browser). `mvnw verify` with the real summary line before "done". No test is deleted or weakened; guest-checkout tests are rewritten for the approved rule C-4. | Pass |
| III. Simplicity, fixed stack | No new library. The owner's permission for a JavaScript framework is **not used** ([R6](research.md#r6-no-javascript-framework)). Rules stay in `MenuService`, `CheckoutService` and `OrderService`. Only what `docs/REQUIREMENTS.md` now lists is built. | Pass |
| IV. Dubai, UAE locale | AED prices unchanged (no EGP, no delivery fee), English only, 375 px with 44 px tap targets, labels on the search box and the new checkbox. | Pass |
| V. Order and payment integrity | Placing an order stays one transaction; saving the default address joins the same transaction. Stock lock, copied prices, card confirmation and status rules are unchanged. | Pass |
| VI. Look and feel | Green tokens from the updated UI-1 (contrast checked: white on `#166534` is 7.13:1). New layout follows UI-5, UI-6 and UI-8. Fetch with the no-JavaScript fallback, no anchors, no movement, reduced motion respected. Screenshots at 375 and 1280 px for menu (all, search, no match), cart, login from checkout and checkout. | Pass |

**Documents that must follow** (no conflict, but now out of date):
- `specs/001-menu-and-cart` (chips that jump to `#cat-…`);
- `specs/002-checkout-and-payment` (guest checkout);
- `specs/004-customer-accounts` (FR-024a "Have an account? Log in").

Each gets a short "Changed by 006" note in the change that alters its behaviour. CLAUDE.md and the
constitution need no change because no framework is added.

## Project Structure

### Documentation (this feature)

```text
specs/006-menu-search-and-login-checkout/
├── plan.md              # This file
├── research.md          # Phase 0: decisions R1-R8
├── data-model.md        # Phase 1: portion column, MenuFilter, checkout form, sample dishes
├── quickstart.md        # Phase 1: how to check each story by hand
├── contracts/
│   └── ui-routes.md     # Phase 1: changed routes, parameters, JSON and page texts
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
src/main/java/com/freshbite/
├── menu/
│   ├── MenuController.java       # GET / reads q and category, passes them to MenuService
│   ├── MenuService.java          # + filter(q, category) and menu(MenuFilter): all search and category rules (FR-002 to FR-009)
│   ├── MenuFilter.java           # NEW plain record (no rules): checked search text + category, or the error message
│   ├── MenuView.java             # + filter, shown count, "no match" state
│   ├── MenuSection.java          # + key ("mains") for chips and data attributes
│   ├── MenuDishView.java         # + category key, portion text ("per plate")
│   ├── MenuItem.java             # + portion field
│   └── Portion.java              # NEW enum: PLATE, SANDWICH, PIECE, GLASS, BOWL
├── cart/
│   └── CartController.java       # no-JS add: redirect to "/" with the same q and category
├── order/
│   ├── CheckoutController.java   # account required; reads only address, paymentMethod, saveAddress, token
│   ├── CheckoutForm.java         # name and mobile removed; + saveAddress
│   ├── CheckoutService.java      # validate(form, CustomerAccount): address + payment; name/mobile from the account
│   ├── OrderService.java         # refuses without account; saves default address in the same transaction
│   └── PlaceOrderResult.java     # + LoginRequired
├── account/
│   └── CustomerAccount.java      # + setDefaultAddressIfMissing (used only by OrderService)
├── common/
│   └── UserMessages.java         # + NO_DISH_MATCH, SEARCH_TOO_LONG, LOGIN_TO_ORDER
└── config/
    └── SecurityConfig.java       # /checkout -> ROLE_CUSTOMER; entry point sends visitors to /login?from=/checkout

src/main/resources/
├── data.sql                      # 28 sample dishes with portion; sample orders unchanged
├── db/mysql/schema.sql           # + portion column and check; upgrade and rollback statements
├── static/css/site.css           # green tokens; banner, strip, chips, card, cart, checkout styles
├── static/js/menu.js             # rewritten: in-page search and chips (no scrolling)
├── static/js/checkout.js         # 401 -> go to /login?from=/checkout
├── static/images/dishes/         # 28 photos (800×800, ≤150 KB) + CREDITS.md
├── static/images/icons/          # 3 small SVG icons for the reassurance strip (hand-drawn, no library)
└── templates/
    ├── menu.html                 # banner + search form, strip, chips as links, sections with grids
    ├── cart.html                 # line cards, bin button, "Order summary"
    ├── checkout.html             # "Delivering to" card, address, save checkbox, payment
    └── account/login.html        # "Log in to place your order." + "New here? Create an account"

src/test/java/com/freshbite/
├── menu/   MenuServiceTest, MenuServiceFilterTest (new), MenuPageTest, MenuSearchTest (new), SampleDataTest,
│           SamplePhotosTest (new), MenuLoadTest
├── cart/   CartPageTest (no-JS add keeps q and category)
├── order/  CheckoutLoginRequiredTest (new), CheckoutAccountTest, CheckoutPageTest, CheckoutFetchTest,
│           CheckoutValidationTest, OrderServiceTest, OrderConcurrencyTest, CheckoutLoadTest
├── payment/ PaymentPageTest, SimulatedPaymentPageTest, Stripe*Test (log in before checkout)
└── web/    DesignTokensTest, LookAndFeelMarkupTest, AccessibilityMarkupTest, PageStatesTest, CartScriptTest,
            MenuScriptTest (new: menu.js never scrolls, matches the server rule), CheckoutScriptTest (new)
```

**Structure Decision**: the existing single Spring Boot project and its feature packages (`menu`,
`cart`, `order`, `account`, `config`) are kept. New code goes into the package that owns the rule.
No new module or folder besides `static/images/icons/`.

### Existing tests affected (approved behaviour changes only)

| Test area | Why it changes | How |
|---|---|---|
| Checkout, payment and Stripe page tests that post `/checkout` as a guest | C-4: guests can't order | Same assertions, run as a logged-in customer (`with(user(...))` / fixture login) |
| `CheckoutAccountTest` "Have an account? Log in" | C-4/C-6: line removed | Replaced by tests for the login page note and the redirect |
| `CheckoutValidationTest` name/mobile cases | C-5: name and mobile no longer on the form | Replaced by "browser-sent name/mobile are ignored"; the rules stay covered by `ContactDetailsRulesTest` and the sign-up/account tests |
| `LookAndFeelMarkupTest`, `MenuPageTest` chip `#cat-` links | C-2: chips filter instead of jumping | Assert chip links `/?category=…`, no `#` link, `aria-current` on the chosen chip |
| `DesignTokensTest` token values | C-7: green tokens | Assert the new UI-1 values and contrast pairs |
| `SampleDataTest` | FR-015: 24+ visible, 5+ per category, every dish has a photo | New counts; existing Koshari/Basbousa/Hawawshi/Fatta checks kept |

## Phase 0 and Phase 1 outputs

- [research.md](research.md): R1-R8.
- [data-model.md](data-model.md)
- [contracts/ui-routes.md](contracts/ui-routes.md)
- [quickstart.md](quickstart.md)

## Constitution Check: after design

Re-checked against [data-model.md](data-model.md) and [contracts/ui-routes.md](contracts/ui-routes.md):

- **I. Security and privacy**: still passes.
  - The checkout POST binder allows only `address`, `paymentMethod`, `saveAddress` and
    `checkoutToken`.
  - `OrderService` re-checks the account, so the security chain is not the only guard.
  - The new login note is chosen from a whitelisted `from` value (no reflected text).
- **II-VI**: unchanged, still pass. No framework and no library, so nothing goes into the
  Complexity Tracking table.

## Complexity Tracking

No constitution violations. Nothing to justify.
