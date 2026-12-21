---

description: "Task list for feature 007: quantity buttons on the dish card after Add"
---

# Tasks: Quantity Buttons on the Dish Card after Add

**Input**: Design documents from `specs/007-menu-card-quantity-stepper/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/ui-routes.md](contracts/ui-routes.md),
[quickstart.md](quickstart.md)

**Tests**: required. The constitution (Principle II) and CLAUDE.md ask for tests of the happy
path, every rule, every "When it goes wrong" line, edge cases and wrong input.
- Each test has a plain-language `@DisplayName`.
- Write each story's tests first and see them fail before writing the code.
- No existing test asserts "Added ✓" (checked in the plan), so C-2 rewrites no test.
- Existing tests are never deleted, skipped or weakened.

**Organization**: one feature (F2 shown on F1's card), one change, in story order.
- US1 and US2 both change `menu.html`, `cart.js` and `site.css`, so tasks on those files are never
  marked [P] against each other.
- US3 adds the no-JavaScript return to the menu and the screen-reader parts on top.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (a different file, no dependency on an unfinished task)
- **[Story]**: the user story from spec.md (US1-US3)
- Paths are from the repository root. Main code is in `src/main/java/com/freshbite/`, resources in
  `src/main/resources/`, tests in `src/test/java/com/freshbite/`.
- Commands in your own Bash shell use `./mvnw`; commands given to the user use `mvnw` for cmd.

---

## Phase 1: Setup (starting point)

**Purpose**: a known, green starting point, and `docs/REQUIREMENTS.md`, `CLAUDE.md` and the
constitution agreeing again before any code (constitution Governance: when they conflict, work
stops until they are updated together). No feature code yet.

- [X] T001 Run `./mvnw verify` on the current `ui-polish` commit (`cc64bea`, with the uncommitted 007 docs). Write the real summary line under "Baseline" at the end of `specs/007-menu-card-quantity-stepper/tasks.md`
- [X] T002 Check that `docs/REQUIREMENTS.md` F2, UI-6 and UI-7 hold the approved C-1 and C-2 text, the greyed `+` at the stock left or 20, and "[item] in cart: [n]". Then ask the user two things:
  - whether to commit the 007 docs (spec, plan, research, data model, contract, quickstart, tasks, `REQUIREMENTS.md`) before any code; commit only if asked;
  - whether the existing error toast text for a failed cart request ("Something went wrong. Please try again.", today only in `cart.js`) should be added to `docs/REQUIREMENTS.md` (spec Edge Cases, network error)
- [X] T003 Ask the user to OK the new wording for `CLAUDE.md` line 32: "show 'Added ✓' and a toast" becomes "the card shows `− [n] +` and a toast". Change it only after the OK
- [X] T004 Run `/speckit-constitution` for a PATCH amendment, 1.1.0 → 1.1.1, **as its own change, before any feature code** (constitution Governance). Principle VI's feedback example becomes "the card shows `− [n] +`, a toast with the exact message", with the written reason "approved C-2 (feature 007)", a Sync Impact Report and the owner's approval. Commit it on its own only if the user asks

---

## Phase 2: Foundational (cart numbers every story needs)

**Purpose**: the server knows how far each dish in the cart may go, and the menu receives the cart
quantities.

**⚠️ CRITICAL**: no user story work can begin until this phase is complete.

- [X] T005 [P] Add tests to `src/test/java/com/freshbite/cart/CartServiceTest.java` for `data-model.md` `CartLineView.maxQuantity`. Cases:
  - stock 30 gives 20;
  - stock 3 gives 3;
  - stock 20 gives 20;
  - a hidden dish gives 0;
  - stock 0 gives 0;
  - a line above the stock (status `NOT_ENOUGH_STOCK`) gives the stock.

  Run them and see them fail
- [X] T006 [P] Add tests to `src/test/java/com/freshbite/menu/MenuServiceTest.java`. `menu(filter, inCart)` copies `CartQuantity.quantity` and `CartQuantity.maxQuantity` into `data-model.md` `MenuDishView.cartQuantity` and `MenuDishView.maxQuantity`; a dish not in the map gets 0 and 0; the existing `menu(filter)` still works (empty map). Run them and see them fail
- [X] T007 Add `maxQuantity` (last component) to `src/main/java/com/freshbite/cart/CartLineView.java` and fill it in `CartService.view` (`data-model.md` `CartLineView.maxQuantity`). The menu package never reads the 1-20 rule itself
- [X] T008 [P] Create the plain record `src/main/java/com/freshbite/cart/CartQuantity.java` (`data-model.md` `CartQuantity.quantity`, `CartQuantity.maxQuantity`), with no rules
- [X] T009 Add `cartQuantity` and `maxQuantity` to `src/main/java/com/freshbite/menu/MenuDishView.java` (`data-model.md` `MenuDishView.cartQuantity`, `MenuDishView.maxQuantity`). Add `menu(MenuFilter, Map<Long, CartQuantity>)` to `src/main/java/com/freshbite/menu/MenuService.java`, which only copies values; keep `menu(MenuFilter)` as `menu(filter, Map.of())`
- [X] T010 In `src/main/java/com/freshbite/menu/MenuController.java`:
  - read the existing cart with `CartController.existingCart(request)`, which never creates a session;
  - build `Map<Long, CartQuantity>` from `CartService.view(cart).lines()`;
  - pass the map to `MenuService.menu`.

  Inject `CartService` into the controller
- [X] T011 Add `maxQuantity` to `CartActionResponse.Line` in `src/main/java/com/freshbite/cart/CartActionResponse.java` (`data-model.md` `CartActionResponse.Line.maxQuantity`). Add a test to `src/test/java/com/freshbite/cart/CartPageTest.java`: the background add, update and remove answers carry `line.maxQuantity` (20, or 3 with stock 3), and `line` is null after remove
- [X] T012 Run `./mvnw test -Dtest=CartServiceTest,MenuServiceTest,CartPageTest` until green

**Checkpoint**: every page still looks the same; the numbers are ready.

---

## Phase 3: User Story 1: Add a dish and see its quantity on the card (Priority: P1) 🎯 MVP

**Goal**: after a successful Add the card shows `− 1 +` instead of "+ Add". The card shows the
right control after a reload, a search or a category choice.

**Independent Test**: [quickstart §1](quickstart.md#1-add-turns-into--1--user-story-1).

### Tests for User Story 1 (write first, see them fail)

- [X] T013 [P] [US1] Create `src/test/java/com/freshbite/cart/MenuCardStepperTest.java`, following [contracts/ui-routes.md "GET /"](contracts/ui-routes.md#get--menu-the-dish-cards-bottom-row). Cases:
  - **empty cart**: Koshari's Add form is shown, and its `data-card-stepper` is present with `hidden`;
  - **after adding Koshari once** (same session): the stepper is shown with `data-quantity="1"` and `data-max="20"`, the Add form has `hidden`, and every other card is unchanged;
  - **the same state** after `GET /?q=kosh` and `GET /?category=mains`;
  - **a sold-out dish in the cart** (Hawawshi, put in the session cart directly): "Sold out", with no Add form and no stepper (FR-013);
  - **a hidden dish in the cart**: no card at all;
  - **the background add answer**: `line.quantity` 1 and `confirmation` "Koshari added to your cart.";
  - **no `style="`** and no `#` in any action
- [X] T014 [P] [US1] Create `src/test/java/com/freshbite/web/CardStepperScriptTest.java` (reads `static/js/cart.js` as text). Checks:
  - "Added ✓" and `ADDED_MS` are gone;
  - "Adding…" and the `aria-disabled` guard against a second press are still there (Story 1 scenario 3);
  - on a successful add, the script sets `hidden` on the add form, shows `[data-card-stepper]` and focuses its `+` with `preventScroll: true`;
  - there is no `scrollIntoView`;
  - text is written with `textContent`, never `innerHTML`

### Implementation for User Story 1

- [X] T015 [US1] Update the dish card in `src/main/resources/templates/menu.html` as in [contracts/ui-routes.md](contracts/ui-routes.md#get--menu-the-dish-cards-bottom-row):
  - the Add form gets `th:hidden` when `cartQuantity > 0`;
  - add the `card-stepper` block (hidden when `cartQuantity == 0`), containing:
    - the `−` form (to `/cart/remove` at 1, otherwise `/cart/update` with `quantity` n − 1);
    - the count with `<span class="visually-hidden">[item] in cart: </span>n`;
    - the `+` form (`/cart/update`, `quantity` n + 1, `disabled` when n ≥ max);
  - every form carries `dishId`, `q`, `category` and `returnTo=menu`;
  - sold-out cards get neither control
- [X] T016 [US1] In `src/main/resources/static/js/cart.js`, change `handleAdd`:
  - remove the "Added ✓" timer (`addedTimers`, `ADDED_MS`, `is-added`);
  - on success, hide the add form, show the card's stepper with 1 and the answer's `line.maxQuantity`, and focus its `+` with `{ preventScroll: true }`;
  - keep `updateHeader` and the toast;
  - leave refusals and errors as today
- [X] T017 [US1] In `src/main/resources/static/css/site.css` (tokens only, file kept LF):
  - add `.card-stepper` in the card's bottom row: a pill like the cart stepper, round `.card-stepper__btn` at `var(--fb-tap)`, a tabular-figure count, hover, focus-visible and pressed states;
  - remove the now-unused `.btn--add.is-added` rules;
  - keep any swap animation within 150-300 ms, off under reduced motion
- [X] T018 [US1] Run `./mvnw test -Dtest=MenuCardStepperTest,CardStepperScriptTest,AccessibilityMarkupTest,PageStatesTest,LookAndFeelMarkupTest,DesignTokensTest` until green, and check [quickstart §1](quickstart.md#1-add-turns-into--1--user-story-1)

**Checkpoint**: Add turns into `− 1 +` with JavaScript on. The card is drawn correctly from the
server every time.

---

## Phase 4: User Story 2: Change the quantity from the dish card (Priority: P1)

**Goal**: `+` and `−` change the cart from the card. Every tap counts, one request at a time. `−`
at 1 removes the dish. `+` is greyed out at the stock left or 20. A refusal shows the F2 message
and the real quantity.

**Independent Test**: [quickstart §2](quickstart.md#2-change-the-quantity-on-the-card-user-story-2).

### Tests for User Story 2 (write first, see them fail)

- [X] T019 [P] [US2] Add to `src/test/java/com/freshbite/cart/MenuCardStepperTest.java`:
  - **background update** to 2 from the card's form: 200, `line.quantity` 2, header `2 items · 130.00 AED`, no `confirmation`;
  - **background remove** at 1: `line` null;
  - **refusals and wrong input**:
    - `quantity=21`: 422 with "Choose 1 to 20.";
    - stock 5 and `quantity=6`: 422 with "Sorry, only 5 left.";
    - hidden dish: 422 with "Sorry, Koshari is not available right now.";
    - `quantity=abc` or `-1`: "Choose 1 to 20.";
    - in every refusal the cart is unchanged;
  - **the card's `+`** is drawn `disabled` at 20 (stock 30) and at 3 (stock 3);
  - **a line above the stock** (cart 5, stock 3): drawn with n 5 and `+` disabled;
  - **a refused answer still carries the line**: stock 10 at add, then stock set to 4, then `quantity=5`. The answer is 422 with "Sorry, only 4 left.", `line.quantity` 4 and `line.maxQuantity` 4 (Story 2 scenario 6);
  - **a dish no longer in the cart**: background update with `quantity=2`. The answer is 200 with `line` null and the cart unchanged (spec Edge Cases)
- [X] T020 [P] [US2] Add to `src/test/java/com/freshbite/web/CardStepperScriptTest.java`:
  - **wiring**: a `card-step` submit is intercepted, and taps are queued as +1/−1;
  - **sending**:
    - only one request per card is on its way at a time;
    - the request sends the whole quantity (`confirmed ± 1`), never "+1";
    - it goes to `/cart/remove` at 0 and `/cart/add` when `confirmed` is 0;
  - **refusals**: after a 422 the queue is emptied and the card shows `line.quantity` (or "+ Add" when `line` is null);
  - **errors**: a network error, or an answer that is not JSON (for example a 403 when the session ran out and the security token is refused), empties the queue, shows `confirmed` again and opens the existing error toast;
  - **greyed `+`**: it is ignored at or above `max`, and greyed with `aria-disabled`;
  - **no toast** on `+` or `−` (only the add answer's `confirmation` opens one)

### Implementation for User Story 2

- [X] T021 [US2] In `src/main/resources/static/js/cart.js`, add the card stepper section ([research R2](research.md#r2-every-tap-counts-one-request-per-tap-sent-one-after-another), [data-model "Card state"](data-model.md#card-state-in-the-page-script-not-stored-on-the-server)):
  - **On load**: read `data-quantity` and `data-max`, and swap the server's `disabled` for `aria-disabled`.
  - **On a tap**: queue it and show the new number at once.
  - **Sending**: send one request at a time with the CSRF token from the form and the whole quantity. Each answer sets `confirmed`, `max`, the header (pulse) and the card.
  - **At 0**: show "+ Add" and focus it with `{ preventScroll: true }`.
  - **On a refusal**: `showInlineAlert` with the F2 message, empty the queue, show the real quantity.
  - **On a network error**: the same, with the existing fallback text.
  - **Focus**: stays on the pressed button.
- [X] T022 [US2] In `src/main/resources/static/css/site.css`, add the greyed `+` state (`[aria-disabled="true"]` and `:disabled`), using existing tokens (`--fb-busy-opacity`, `--fb-border-strong`), with `cursor: not-allowed`
- [X] T023 [US2] Run `./mvnw test -Dtest=MenuCardStepperTest,CardStepperScriptTest,CartPageTest,CartScriptTest` until green, and check [quickstart §2](quickstart.md#2-change-the-quantity-on-the-card-user-story-2) steps 1-7 by hand

**Checkpoint**: with JavaScript on, the card changes the cart in both directions and agrees with
the cart page.

---

## Phase 5: User Story 3: Same buttons without JavaScript and with a screen reader (Priority: P2)

**Goal**: everything in US1 and US2 works as plain forms that return to the same filtered menu.
Every button is named, and each change is announced once.

**Independent Test**: [quickstart §3](quickstart.md#3-without-javascript-keyboard-and-screen-reader-user-story-3).

### Tests for User Story 3 (write first, see them fail)

- [X] T024 [P] [US3] Add to `src/test/java/com/freshbite/cart/MenuCardStepperTest.java`, following [contracts/ui-routes.md "POST /cart/update and POST /cart/remove"](contracts/ui-routes.md#post-cartupdate-and-post-cartremove-plain-form-no-javascript). Plain-form posts (no fetch header):
  - **update** with `returnTo=menu&q=kosh&quantity=2`: 303 to `/?q=kosh`, with no `#`;
  - **update** with `returnTo=menu&category=mains`: 303 to `/?category=mains`;
  - **remove** with `returnTo=menu`: 303 to `/`;
  - **a refusal** with `returnTo=menu` (`quantity=21`): back on the menu, "Choose 1 to 20." is shown under that card (`role="alert"`);
  - **`returnTo` absent or `returnTo=https://evil.example`**: 303 `/cart`, as today;
  - **no CSRF token**: 403;
  - **a dish not in the cart** with `returnTo=menu`: the menu shows "+ Add"
- [X] T025 [P] [US3] Add to `src/test/java/com/freshbite/web/AccessibilityMarkupTest.java`:
  - the card buttons are named `aria-label="Decrease quantity of Koshari"` and `aria-label="Increase quantity of Koshari"`;
  - the count holds `<span class="visually-hidden">Koshari in cart: </span>`;
  - the `−` and `+` signs are `aria-hidden`;
  - the menu has exactly one `aria-live="polite"` element `data-cart-announce`, and a staff page (`/admin/orders`) has none
- [X] T026 [P] [US3] Add to `src/test/java/com/freshbite/web/CardStepperScriptTest.java`: after each saved `+` or `−` the script writes "[item] in cart: [n]" once into `[data-cart-announce]` with `textContent` (0 after a removal)

### Implementation for User Story 3

- [X] T027 [US3] In `src/main/java/com/freshbite/cart/CartController.java`, have the plain-form `update` and `remove` read the optional `returnTo`, `q` and `category`. When `returnTo` equals `menu`, return `seeOther(menuAddress(menuService.filter(q, category)))`; otherwise keep `redirect:/cart`. The background routes ignore `returnTo` ([research R3](research.md#r3-without-javascript-two-small-forms-that-go-back-to-the-menu))
- [X] T028 [US3] Add `<p th:unless="${staffPage}" class="visually-hidden" aria-live="polite" data-cart-announce></p>` next to the toast region in `src/main/resources/templates/layout.html` (customer pages only, like `cart.js`), and have `cart.js` write the announcement after each saved card change
- [X] T029 [US3] Run `./mvnw test -Dtest=MenuCardStepperTest,AccessibilityMarkupTest,CardStepperScriptTest,CartPageTest` until green. Check [quickstart §3](quickstart.md#3-without-javascript-keyboard-and-screen-reader-user-story-3) with JavaScript off, with the keyboard and with a screen reader

**Checkpoint**: every flow works without JavaScript and with assistive technology.

---

## Phase 6: Polish and cross-cutting checks

- [X] T030 [P] Add a "Changed by 007" note under the status of `specs/001-menu-and-cart/spec.md` and `specs/006-menu-search-and-login-checkout/spec.md`: Add turns into `− [n] +`, no "Added ✓"
- [X] T031 Search for leftovers:
  - no "Added ✓", `is-added` or `ADDED_MS` in `src/main`;
  - no `style="` in `menu.html`;
  - no `scrollIntoView`;
  - `cart.js` writes no text with `innerHTML`
- [X] T032 Take or ask for the `menu-card-stepper` screenshots (375 and 1280 px) in `docs/screenshots/`. Check that nothing scrolls sideways and the 44 px buttons fit next to the price ([quickstart §4](quickstart.md#4-layout)). Use the browser tool if one is available; never claim a check that was not done
- [ ] T033 Run the Chrome Lighthouse Accessibility check on the menu: once with an empty cart, and once with a dish in the cart so the quantity control shows. The score must be at least 90 (UI-12, spec SC-006). Record the measured scores in [quickstart §5](quickstart.md#5-results-fill-in-by-hand). Run it by hand or with the browser tool if one is available; never claim a score that was not measured
- [X] T034 Run `./mvnw verify` and report the real summary line (tests run, failures, errors) and how it compares with the T001 baseline. Fill in the results table in [quickstart §5](quickstart.md#5-results-fill-in-by-hand) only with checks that were really done

---

## Dependencies and execution order

### Phase dependencies

- **Setup (Phase 1)**: none. T002 and T003 need the user's answer; T004 is its own change. **No
  feature code starts until T003 and T004 are done**, so the three documents agree again.
- **Foundational (Phase 2)**: after Setup. **Blocks every story.**
- **US1 (Phase 3)**: after Foundational.
- **US2 (Phase 4)**: after US1. It extends the same card markup, `cart.js` and `site.css` (T021 needs T015 and T016).
- **US3 (Phase 5)**: after US1, because the forms come from T015. T027 (controller) can run alongside US2; T028 needs T021.
- **Polish (Phase 6)**: after US3.

### Within each story

Tests first and seen failing → records and services → template → script → CSS → targeted test run.

### Parallel opportunities

- **Foundational**: T005 and T006 together; T008 alongside T007.
- **US1**: T013 and T014 together.
- **US2**: T019 and T020 together.
- **US3**: T024, T025 and T026 together; T027 alongside US2's T021-T022 (different file).
- **Polish**: T030 alongside T031.

### Parallel example: User Story 2

```text
Task: "T019 [US2] MenuCardStepperTest: background update/remove, refusals, disabled + at 20 and at stock"
Task: "T020 [US2] CardStepperScriptTest: queue, one request at a time, whole quantity, drop on refusal"
```

## Implementation strategy

### MVP first (US1)

1. Phase 1: baseline, `CLAUDE.md` wording and the constitution amendment (its own change).
   Phase 2: green tests; the menu receives the cart numbers.
2. US1: Add turns into `− 1 +` and the card is always drawn right. Stop and check quickstart §1.

### Incremental delivery

3. US2: `+` and `−` work with JavaScript, with every tap counted and the stock limit greyed out.
4. US3: the no-JavaScript return to the menu and the screen-reader announcements.
5. Polish: notes on specs 001 and 006, leftovers, screenshots, Lighthouse, full `./mvnw verify`.

The feature ships after US3 as one change: US1 and US2 alone would leave `+` and `−` without the
no-JavaScript return to the menu that F2 requires.

---

## Baseline

- **T001** baseline on `cc64bea` plus the uncommitted 007 docs, `./mvnw verify` with JDK 23
  (`--release 21`): `Tests run: 1263, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS.
- **T002** (2026-12-21): `docs/REQUIREMENTS.md` F2, UI-6 and UI-7 hold C-1, C-2, the greyed `+` and
  "[item] in cart: [n]". The user chose to commit the docs before code, and to add the error toast
  to F2 "When it goes wrong": "The request fails (no connection, server error, or the session has
  expired) | "Something went wrong. Please try again." | Cart unchanged".
- **T003** (2026-12-21): the user approved the wording; `CLAUDE.md` line 32 now reads "the dish card
  shows "− [n] +" and a toast".
- **T004** (2026-12-21): constitution amended 1.1.0 → 1.1.1 with `/speckit-constitution` and committed
  on its own (`8335dfc`), after the docs commit `3d5ec95`. The three documents agree again.
- **T005-T006** (2026-12-21): the new tests were run before the code and failed to compile
  (`cannot find symbol`: `CartQuantity`, `maxQuantity`, `menu(filter, map)`), as expected.
- **T012** (2026-12-21): `CartServiceTest` 52, `MenuServiceTest` 27, `CartPageTest` 48 tests;
  0 failures, 0 errors (surefire reports).
- **T013-T014** (2026-12-21): run before the code: 8 of 14 failed as expected; the 6 that passed
  check existing behaviour (sold out, hidden dish, add answer, no inline style, waiting guard,
  no scrolling).
- **T016** also guards the cart page's `[data-step]` click handler: the card's forms carry
  `data-step` too, and without the guard the handler would look for a quantity box that is not there.
- **T018** (2026-12-21): `MenuCardStepperTest` 9, `CardStepperScriptTest` 5,
  `AccessibilityMarkupTest` 11, `PageStatesTest` 10, `LookAndFeelMarkupTest` 25,
  `DesignTokensTest` 11; 0 failures, 0 errors. The by-hand check of quickstart §1 is done with
  the screenshots in T032, once the whole feature is in.
- **T019** (2026-12-21): the 9 new server tests passed on their first run. The server work they
  check was already done in Phase 2 (`maxQuantity`) and T015 (the card markup), so they confirm
  that work and could not fail first.
- **T020** (2026-12-21): run before the code: 8 of 13 script tests failed as expected.
- **T021** also lets "+ Add" join the card's queue while a `−` to 0 is still on its way, so the
  server always gets the remove before the new add.
- **T023** (2026-12-21): `MenuCardStepperTest` 18, `CardStepperScriptTest` 13, `CartPageTest` 48,
  `CartScriptTest` 2, `DesignTokensTest` 11; 0 failures, 0 errors.
- **T024-T026** (2026-12-21): run before the code: 7 failed as expected (302 instead of 303, no
  announcement region, no `announce` in the script).
- **Browser check** (2026-12-21, headless Chrome 375 px and 1280 px, app on port 8081, a new
  visitor each run): quickstart §1 and §2 steps 1-5 pass (Add → `− 1 +` with focus on `+`; four
  quick `+` → 5 and `5 items · 325.00 AED`; reload still 5; `−` to 0 → "+ Add" with focus on it and
  "Koshari in cart: 0" announced; `+` stops greyed at 20; the page never moved). With JavaScript
  off, Add, `+`, `−`, `−` after searching "kosh" each reload `/?q=kosh` with no `#` and the
  card shows 1, 2, 1, "+ Add". Steps §2.6-7 (staff changing stock) are covered by
  `MenuCardStepperTest` (`plusDisabledAtTheLimit`, `refusalCarriesTheLine`), not repeated by hand.
  A screen reader (§3.4) was not tried; the names and the announcement text are checked in
  `AccessibilityMarkupTest` and `CardStepperScriptTest`.
- **T029** (2026-12-21): the four classes ran green together with `CartScriptTest`,
  `StaffPagesMarkupTest` and `PageStatesTest` (exit 0). Quickstart §3: JavaScript off checked in
  Chrome (see Browser check); focus moves checked by the browser driver, not by pressing Tab by
  hand; the screen reader step is still to be done by hand (quickstart §5).
- **T031** (2026-12-21): no "Added ✓", `is-added`, `ADDED_MS` or `scrollIntoView` in `src/main`;
  no `style="` in `menu.html`; no `innerHTML` in `cart.js`.
- **T032** (2026-12-21): `docs/screenshots/menu-card-stepper-375.png`, `-1280.png` and
  `menu-card-stepper-limit-375.png`, `-1280.png` (headless Chrome, true 375 px viewport). At 375 px
  `scrollWidth` is 375: nothing scrolls sideways; the pill sits next to the price.
- **T033** open: Lighthouse is not installed here and was not downloaded; no score is claimed.
  Run it by hand (empty cart, then a dish in the cart) and record both scores in quickstart §5.
- **T034** (2026-12-21): `./mvnw verify`: `Tests run: 1315, Failures: 0, Errors: 0, Skipped: 0`,
  BUILD SUCCESS. Baseline T001 was 1263; the 52 new tests are CartServiceTest 6, MenuServiceTest 4,
  CartPageTest 1, MenuCardStepperTest 25, CardStepperScriptTest 14, AccessibilityMarkupTest 2.
