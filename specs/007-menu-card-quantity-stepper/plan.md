# Implementation Plan: Quantity Buttons on the Dish Card after Add

**Branch**: `007-menu-card-quantity-stepper` (spec directory name; no git branch created, work is on
`ui-polish`) | **Date**: 2026-12-21 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/007-menu-card-quantity-stepper/spec.md`, with
`docs/REQUIREMENTS.md` updated on 2026-12-21 (F2, UI-6, UI-7; changes C-1 and C-2 approved).

## Summary

After "+ Add" succeeds on a menu card, the button turns into a quantity control `− [n] +`. The
visitor changes the cart from the card without opening the cart page; `−` at 1 takes the dish out.
This is one feature, F2 (cart) shown on F1's card, shipped as one change.

- **The server draws the right control.**
  - `MenuController` reads the existing cart.
  - `CartService` works out each line's `maxQuantity` (`min(20, stock)`).
  - `MenuService` copies quantity and max into each card.
  - Both controls are in the page and the one that does not apply is `hidden`
    ([R1](research.md#r1-the-page-draws-the-right-control-the-cart-decides-the-numbers),
    [R4](research.md#r4-both-controls-are-in-the-page-the-script-only-shows-one)).
- **The same rules and endpoints as today.**
  - `+` and `−` post the **whole new quantity** to `/cart/update`, or go to `/cart/remove` at 0.
  - Without JavaScript, the new `returnTo=menu` brings the visitor back to the same filtered menu,
    with 303 and no anchor ([R3](research.md#r3-without-javascript-two-small-forms-that-go-back-to-the-menu)).
- **Every tap counts** (clarification Q1).
  - `cart.js` updates the number at once.
  - It sends one request per tap, one after another.
  - After a refusal it drops the waiting taps and shows the real quantity
    ([R2](research.md#r2-every-tap-counts-one-request-per-tap-sent-one-after-another)).
- **`+` is greyed out** at the stock left or 20 (clarification Q2). The JSON answer carries
  `maxQuantity` ([R5](research.md#r5-the-json-answer-says-how-far--may-go)).
- **Screen readers.** Buttons are named like the cart page. The number reads "[item] in cart: [n]"
  and each change is announced once (clarification Q3,
  [R6](research.md#r6-what-screen-readers-hear)).
- **"Added ✓" is removed**, along with its timer and CSS (C-2).
  - **Before any code**: CLAUDE.md gets its new wording (after the owner's OK), and the
    constitution gets a PATCH amendment as its own change. Until then, the three documents
    disagree and the constitution says work stops.
  - **In Polish**: specs 001 and 006 get "Changed by 007" notes
    ([R9](research.md#r9-documents-that-still-say-added-)).
- **Names**: the spec's "quantity control" is built as the `card-stepper` (markup, CSS and
  script).

## Technical Context

**Language/Version**: Java 21 (`--release 21`), plain JavaScript (ES2017, no modules), hand-written
CSS.

**Primary Dependencies**: Spring Boot 4 starters already in `pom.xml` (`webmvc`, `thymeleaf`,
`data-jpa`, `security`, test starters). **No new library**, back end or front end (SEC-8).

**Storage**: none changed. The cart stays in the session as dish id → quantity. No table, column,
`data.sql` or MySQL schema change ([data-model.md](data-model.md)).

**Testing**:
- JUnit 5, Spring Boot tests and MockMvc, as in features 001-006. Every test has a plain-language
  `@DisplayName`.
- Script behaviour is checked by reading `cart.js` as text, like `CartScriptTest` and
  `MenuScriptTest`. The timing of quick taps and the screen-reader checks are done by hand
  ([R8](research.md#r8-how-it-is-tested), [quickstart.md](quickstart.md)).

**Target Platform**: server-rendered web site; current evergreen browsers on phones (375 px) and
desktops (1280 px).

**Project Type**: web application (single Spring Boot project, Thymeleaf pages, static JS/CSS).

**Performance Goals**:
- PERF-1: the menu still loads in under 2 s with 50 shoppers. The menu page now does one extra
  look-up of only the dishes already in the cart.
- SC-003: the card and header show each change within 1 s. The number on the card changes at once
  when tapped.

**Constraints**:
- Works with JavaScript off.
- Tokens only: no inline styles.
- 44 px buttons and no sideways scrolling at 375 px.
- Reduced motion respected.

**Scale/Scope**:
- Templates: one card fragment changed (`menu.html`) and one line in `layout.html`.
- Java: 2 controllers, 2 services and 4 records touched; 1 new record.
- `cart.js`: about 120 lines added and the "Added ✓" code removed.
- `site.css`: about 40 lines.
- 4 documents updated.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design (below).*

| Principle | Check | Result |
|---|---|---|
| I. Security and privacy | No new endpoint. `+` and `−` use `/cart/update` and `/cart/remove`, which already check 1-20, the stock left and visibility on the server, so the browser's quantity stays untrusted. `returnTo` accepts the single word `menu`, so it cannot be turned into a redirect elsewhere. CSRF tokens are in every new form. No new personal data. The stock number is not shown. | Pass |
| II. Tested quality | Tests cover the happy path (Add → `− 1 +`, `+`, `−`, `−` at 1), every rule (20 cap, stock cap, sold out, hidden), every "When it goes wrong" line ("Choose 1 to 20.", "Sorry, only N left.", "Sorry, [item] is not available right now."), edge cases (line above stock, dish not in the cart, `returnTo` of any other value, no CSRF) and wrong input (`quantity=21`, `abc`, `-1`). `mvnw verify` with the real summary line. No test is deleted or weakened. | Pass |
| III. Simplicity, fixed stack | No new library or tool; no JavaScript test runner added ([R8](research.md#r8-how-it-is-tested)). Rules stay in `CartService`; `MenuService` and the controllers only pass values on. Only what F2, UI-6 and UI-7 now say is built. | Pass |
| IV. Dubai, UAE locale | AED unchanged, English only, 375 px with 44 px round buttons, each button named. | Pass |
| V. Order and payment integrity | Not touched: the cart is still only ids and quantities, and prices still come from the database. | Pass |
| VI. Look and feel | Fetch with the no-JavaScript fallback, no anchors, the page never scrolls (`focus({preventScroll: true})`), the header pulse kept, reduced motion respected, tokens only, screenshots at 375 and 1280 px. **The constitution's VI text still gives "Added ✓" as the example of immediate feedback**, which approved C-2 removes. This is a wording conflict, not a principle conflict: the feedback is still immediate (the card number and the header pulse). It is fixed by a PATCH amendment through `/speckit-constitution`, **as its own change, before any feature code** (Governance: amendments in their own change; conflicting documents stop work until they agree), tasks T003-T004 ([R9](research.md#r9-documents-that-still-say-added-)). | Pass, once T004 is done |

**Documents that must follow**:
- **before any feature code** (Phase 1):
  - `CLAUDE.md` line 32 ("show 'Added ✓' and a toast"), after the owner's OK on the wording (T003);
  - the constitution, principle VI line 122: PATCH 1.1.0 → 1.1.1 via `/speckit-constitution`, as
    its own change (T004);
- **in Polish**: `specs/001-menu-and-cart/spec.md` and
  `specs/006-menu-search-and-login-checkout/spec.md` get short "Changed by 007" notes (T030).

## Project Structure

### Documentation (this feature)

```text
specs/007-menu-card-quantity-stepper/
├── plan.md              # This file
├── research.md          # Phase 0: decisions R1-R9
├── data-model.md        # Phase 1: maxQuantity, CartQuantity, card states, script state
├── quickstart.md        # Phase 1: how to check each story by hand
├── contracts/
│   └── ui-routes.md     # Phase 1: card markup, returnTo, JSON maxQuantity, announce region
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
src/main/java/com/freshbite/
├── cart/
│   ├── CartService.java          # + maxQuantity per line: min(20, stock), 0 when hidden or sold out
│   ├── CartLineView.java         # + maxQuantity
│   ├── CartQuantity.java         # NEW plain record (quantity, maxQuantity), no rules
│   ├── CartActionResponse.java   # Line + maxQuantity
│   └── CartController.java       # no-JS update/remove: returnTo=menu -> 303 to the same filtered menu
└── menu/
    ├── MenuController.java       # reads the existing cart, passes dish id -> CartQuantity to MenuService
    ├── MenuService.java          # menu(filter, inCart): copies quantity and max into each card (no rule)
    └── MenuDishView.java         # + cartQuantity, maxQuantity

src/main/resources/
├── templates/menu.html           # card: Add form + card-stepper (one hidden), names, "[item] in cart: " text
├── templates/layout.html         # + visually hidden aria-live region data-cart-announce (customer pages only)
├── static/js/cart.js             # card stepper: queue, one request at a time, whole quantity; "Added ✓" removed
└── static/css/site.css           # .card-stepper (round 44 px buttons, greyed state); .btn--add.is-added removed

src/test/java/com/freshbite/
├── cart/   CartServiceTest (maxQuantity), CartPageTest (no-JS update/remove still go to /cart),
│           MenuCardStepperTest (NEW: card states, no-JS +/−/remove back to the menu, returnTo,
│           flashed refusals, JSON maxQuantity)
├── menu/   MenuServiceTest (cartQuantity and maxQuantity copied; not in cart -> 0)
└── web/    CardStepperScriptTest (NEW: cart.js text checks), AccessibilityMarkupTest (names, "in cart"),
            LookAndFeelMarkupTest / DesignTokensTest (tokens, 44 px), PageStatesTest (reduced motion)

docs/REQUIREMENTS.md              # already updated (F2, UI-6, UI-7)
CLAUDE.md                         # line 32 wording (after OK)
.specify/memory/constitution.md   # PATCH 1.1.1 via /speckit-constitution
specs/001-menu-and-cart/spec.md, specs/006-menu-search-and-login-checkout/spec.md  # "Changed by 007" notes
```

**Structure Decision**: the existing single Spring Boot project and its feature packages are kept.
The 1-20 and stock rules stay in `cart/CartService`. The new `CartQuantity` record lives in `cart`
because it carries cart numbers; `menu` only displays them. No new folder.

### Existing tests affected (approved behaviour changes only)

| Test area | Why it changes | How |
|---|---|---|
| None assert "Added ✓" today (checked with a search of `src/test`) | — | No test is rewritten for C-2 |
| `AccessibilityMarkupTest`, `PageStatesTest` (Add button markup and `.btn--add.is-busy`) | Add stays as it is when the dish is not in the cart | Unchanged; they must still pass |
| Records `MenuDishView`, `CartLineView`, `CartActionResponse.Line` | New values | Built only in main code (`MenuService`, `CartService`, `CartController`); no test constructs them, so no test changes for this |

## Complexity Tracking

No constitution violation needs justifying. The constitution's "Added ✓" example is reworded by a
PATCH amendment, made as its own change before any feature code (see the Constitution Check,
principle VI); no principle changes.

## Constitution Check (after Phase 1 design)

Re-checked against [research.md](research.md), [data-model.md](data-model.md) and
[contracts/ui-routes.md](contracts/ui-routes.md):

- **I. Security and privacy**: Pass.
  - No new endpoint.
  - `returnTo` accepts only `menu`.
  - The whole quantity is checked on the server.
  - The stock number is not shown.
- **II. Tested quality**: Pass. Every FR (FR-001 to FR-014) and every F2 message maps to a server
  test or a script text check. The quick-tap timing and the screen reader are checked by hand
  ([quickstart.md](quickstart.md)) and not claimed as automated.
- **III. Simplicity, fixed stack**: Pass. Nothing new is stored; no library and no new tool.
- **IV. Dubai, UAE locale**: Pass.
- **V. Order and payment integrity**: Pass (untouched).
- **VI. Look and feel**: Pass, once the PATCH amendment (T004) is in place, before any code.
  - The page never scrolls.
  - The markup is the same with or without JavaScript.
  - Tokens only.
  - Reduced motion respected.
