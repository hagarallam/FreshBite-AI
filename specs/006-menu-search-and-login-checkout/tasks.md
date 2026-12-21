---

description: "Task list for feature 006: richer menu with search, and checkout for logged-in customers"
---

# Tasks: Richer Menu with Search, and Checkout for Logged-in Customers

**Input**: Design documents from `specs/006-menu-search-and-login-checkout/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/ui-routes.md](contracts/ui-routes.md),
[quickstart.md](quickstart.md)

**Tests**: required. The constitution (Principle II) and CLAUDE.md ask for tests of the happy
path, every rule, every "When it goes wrong" line, edge cases and wrong input.
- Each test has a plain-language `@DisplayName`.
- Write each story's tests first and see them fail before writing the code.
- Existing tests change only where an approved requirement change (C-1 to C-8) changes the
  expected behaviour. They are never deleted, skipped or weakened.

**Organization**: by user story, in delivery order. Each change is shipped and verified before the
next one starts (CLAUDE.md: one feature per change).

| Change | Stories |
|---|---|
| **Change 1, F1** | US1 (P1) search, US2 (P1) look and chips, US3 (P2) dishes and photos |
| **Change 2, F3/F6** | US4 (P1) login required, US5 (P1) checkout without retyping |
| **Change 3, F2/F3 look** | US6 (P3) cart and checkout look |

US1 and US2 share `menu.html`, `menu.js` and `site.css`, so their tasks on those files are never
marked [P] against each other.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (a different file, no dependency on an unfinished task)
- **[Story]**: the user story from spec.md (US1-US6)
- Paths are from the repository root. Main code is in `src/main/java/com/freshbite/`, resources in
  `src/main/resources/`, tests in `src/test/java/com/freshbite/`.
- Commands in your own Bash shell use `./mvnw`; commands given to the user use `mvnw` for cmd.

---

## Phase 1: Setup (starting point and approvals)

**Purpose**: a clean, known starting point. No feature code yet.

- [X] T001 Ask the user what to do with the uncommitted `ui-polish` work in the working tree (screenshots, photos, `site.css`, `menu.html`, error pages, `MenuController.java`, two tests). Commit it only if they ask, so the 006 changes are reviewed on their own. Record the answer at the top of `specs/006-menu-search-and-login-checkout/tasks.md`
- [X] T002 Commit `docs/REQUIREMENTS.md` (changes C-1 to C-8 and the clarified rules) together with `specs/006-menu-search-and-login-checkout/`, only when the user asks for the commit. This is the approved requirements change the code will follow
- [X] T003 Run `./mvnw verify` before any change and write its real summary line (tests run, failures, errors) under "Baseline" at the end of `specs/006-menu-search-and-login-checkout/tasks.md`. Later runs are compared with this line

---

## Phase 2: Foundational (blocks every story)

**Purpose**: the portion data, the green tokens and the new messages that several stories use.

- [X] T004 [P] Write `src/test/java/com/freshbite/web/DesignTokensTest.java` changes: assert the updated UI-1 values (`--fb-primary #166534`, `--fb-primary-dark #14532D`, `--fb-primary-soft #E8F3EC`, `--fb-accent #F97316`) and that no other orange value is left in the tokens ([research R7](research.md#r7-green-tokens-and-the-new-look)). Approved change C-7; keep every other existing assertion
- [X] T005 [P] Write `src/test/java/com/freshbite/menu/MenuItemRepositoryTest.java` additions: a dish saved without a portion gets `PLATE`, and the portion is read back by name (`data-model.md` `MenuItem.portion`)
- [X] T006 [P] Write `src/test/java/com/freshbite/web/MySqlSchemaFileTest.java` additions: `db/mysql/schema.sql` has `menu_item.portion` with the check constraint `chk_menu_item_portion`, plus the commented upgrade and rollback statements (`data-model.md` `MenuItem.portion`, [research R8](research.md#r8-portion-column-sample-dishes-and-the-mysql-upgrade))
- [X] T007 [P] Create `src/main/java/com/freshbite/menu/Portion.java`: an enum of the five portions with `text()` returning "per plate", "per sandwich", "per piece", "per glass", "per bowl" (`data-model.md` `MenuItem.portion`)
- [X] T008 Add the `portion` field to `src/main/java/com/freshbite/menu/MenuItem.java`: stored by name as VARCHAR(10), not null, default `PLATE`, with a constructor overload that keeps the existing constructor working. Use `data-model.md` `MenuItem.portion` (depends on T007)
- [X] T009 [P] Update `src/main/resources/db/mysql/schema.sql`: add the `portion` column and `chk_menu_item_portion`, plus the commented "upgrade an existing database" and "rollback" blocks from [research R8](research.md#r8-portion-column-sample-dishes-and-the-mysql-upgrade)
- [X] T010 [P] Change the colour tokens at the top of `src/main/resources/static/css/site.css` to the updated UI-1 values. Re-point any derived token (for example `--fb-accent-soft`) to green or neutral, so orange remains only on the cart-count badge. Check the contrast pairs in R7
- [X] T011 [P] Add the exact messages to `src/main/java/com/freshbite/common/UserMessages.java`, word for word from `docs/REQUIREMENTS.md`: `NO_DISH_MATCH` = `No dishes match "%s".`, `SEARCH_TOO_LONG` = "Use up to 100 characters.", `LOGIN_TO_ORDER` = "Log in to place your order."
- [X] T012 Run `./mvnw verify`: T004-T006 now pass and nothing else broke

**Checkpoint**: foundation ready. The site is green and dishes have a portion.

---

## Phase 3: User Story 1: Find a dish by typing its name (Priority: P1), Change 1

**Goal**: search by name or description, on the server and in the page, with the no-JavaScript
path keeping the view.

**Independent Test**: [quickstart §2](quickstart.md#2-search-and-chips-user-story-1): type
`kosh`, `pizza`, 101 characters; repeat with JavaScript off.

### Tests for User Story 1 (write first, see them fail)

- [X] T013 [P] [US1] Create `src/test/java/com/freshbite/menu/MenuServiceFilterTest.java` for `MenuService.filter(q, category)`, covering `data-model.md` `MenuFilter.query`, `MenuFilter.typed`, `MenuFilter.category` and `MenuFilter.error`:
  - trims spaces; only spaces counts as empty;
  - exactly 100 characters is accepted; 101 gives "Use up to 100 characters." with an empty query;
  - `mains`/`sandwiches`/`desserts`/`drinks` map to their category; `PIZZA`, `""`, `null` and `MAINS ` map to "All";
  - `%`, `_`, `'` and `<script>` stay plain text
- [X] T014 [P] [US1] Add search cases to `src/test/java/com/freshbite/menu/MenuServiceTest.java`, covering `data-model.md` `MenuView.shownCount`, `MenuView.noMatch`, `MenuView.empty` and `MenuDishView.shown`:
  - matches in the name and in the description, ignoring case and with part of a word ("kosh");
  - hidden dishes never match; sold-out dishes match and stay sold out;
  - search and category combine;
  - `noMatch` is set; `empty` wins over `noMatch`;
  - `shownCount`, and `MenuSection.shown` false when nothing in it matches
- [X] T015 [P] [US1] Create `src/test/java/com/freshbite/menu/MenuSearchTest.java` (MockMvc, page level), following [contracts/ui-routes.md "GET /"](contracts/ui-routes.md#get--menu-with-search-and-category-f1):
  - the search form has `role="search"`, the label "Search dishes", the hint text, `maxlength="100"` and a Search button;
  - `/?q=kosh` shows "1 dish" with the other cards `hidden`;
  - `/?q=pizza` shows `No dishes match "pizza".` and a "Clear search" link to `/`;
  - a 101-character `q` shows "Use up to 100 characters." with every dish shown;
  - `/?q=%3Cscript%3E` is escaped;
  - `/?category=PIZZA` shows every dish;
  - each Add form carries the hidden `q` and `category`
- [X] T016 [P] [US1] Add no-JavaScript Add cases to `src/test/java/com/freshbite/cart/CartPageTest.java`:
  - `POST /cart/add` with `q=basbousa&category=desserts` answers 303 to `/?q=basbousa&category=desserts` (encoded);
  - an over-long `q` or an unknown category is dropped from the address;
  - the address never contains `#`;
  - the fetch path ignores both fields
- [X] T017 [P] [US1] Create `src/test/java/com/freshbite/web/MenuScriptTest.java`, in the same way `CartScriptTest` checks `cart.js`:
  - `static/js/menu.js` never calls `scrollTo`, `scrollIntoView`, `scrollBy` or `.focus(`;
  - it uses `history.replaceState`, not `pushState`;
  - it reads `data-search` and `data-category`, and waits 150 ms after typing;
  - it uses a polite live region for the count

### Implementation for User Story 1

- [X] T018 [P] [US1] Create `src/main/java/com/freshbite/menu/MenuFilter.java`: a plain record with `isEmpty()` and no rules in it (`data-model.md` `MenuFilter.query`, `MenuFilter.typed`, `MenuFilter.category`, `MenuFilter.error`)
- [X] T019 [US1] Update `src/main/java/com/freshbite/menu/MenuView.java`, `MenuSection.java` and `MenuDishView.java`:
  - `MenuView`: `filter`, `shownCount`, `noMatch`, `empty`;
  - `MenuSection`: `key`, `shown`;
  - `MenuDishView`: `categoryKey`, `searchText`, `shown`.

  Use `data-model.md` `MenuView.sections`, `MenuView.filter`, `MenuView.shownCount`, `MenuView.noMatch`, `MenuView.empty`; `MenuSection.key`, `MenuSection.name`, `MenuSection.dishes`, `MenuSection.shown`; `MenuDishView.categoryKey`, `MenuDishView.searchText`, `MenuDishView.shown` (depends on T018)
- [X] T020 [US1] Add `filter(String q, String category)` and `menu(MenuFilter)` to `src/main/java/com/freshbite/menu/MenuService.java`. `filter` holds the trim, 100-character and category rules (`data-model.md` `MenuFilter.query`, `MenuFilter.typed`, `MenuFilter.category`, `MenuFilter.error`); `menu` applies the matching rule from `data-model.md` "Matching" (`Locale.ROOT`, in memory, visible dishes only). Keep `menu()` as `menu(filter(null, null))` (depends on T019)
- [X] T021 [US1] Update `src/main/java/com/freshbite/menu/MenuController.java`: read optional `q` and `category`, call `menuService.filter(q, category)`, pass the result to the model. No rule in the controller (depends on T020)
- [X] T022 [US1] Update `src/main/java/com/freshbite/cart/CartController.java` (no-JS `POST /cart/add`): read optional `q`/`category`, check them with `menuService.filter(q, category)`, and redirect 303 to `/` with the checked values built by `UriComponentsBuilder`. Leave the fetch path unchanged ([research R2](research.md#r2-add-without-javascript-keeps-the-view))
- [X] T023 [US1] Update `src/main/resources/templates/menu.html` search parts:
  - a GET search form in the banner (label, hint, `maxlength="100"`, Search button, hidden `category` when one is chosen);
  - "[n] dishes" / "1 dish";
  - the no-match block with "Clear search";
  - the too-long message under the box;
  - `hidden` on non-matching cards and sections;
  - `data-search` and `data-category` on cards;
  - hidden `q`/`category` in each Add form
- [X] T024 [US1] Rewrite the search part of `src/main/resources/static/js/menu.js`:
  - filter cards and sections 150 ms after typing, with the same contains rule as the server;
  - update the count, the no-match block (text built with `textContent`, never `innerHTML`) and the too-long message;
  - update the address with `history.replaceState`; keep the Search button working;
  - no scrolling, no focus moves; a polite live region for the count.

  Remove the old `IntersectionObserver` chip marking (chips no longer jump)
- [X] T025 [US1] Add styles for the search box (pill, 48 px, visible focus), the no-match block and the too-long message to `src/main/resources/static/css/site.css`, tokens only
- [X] T026 [US1] Run `./mvnw test -Dtest=MenuServiceFilterTest,MenuServiceTest,MenuSearchTest,CartPageTest,MenuScriptTest` until green, then check [quickstart §2](quickstart.md#2-search-and-chips-user-story-1) items 1, 2, 6, 7, 8 and 9 in the browser

**Checkpoint**: search works with and without JavaScript, and the page never moves.

**Implementation notes (US1)**:
- The old `IntersectionObserver` chip marking stays in `menu.js` until T033: the chips are still
  `#cat-` links until T032, and `LookAndFeelMarkupTest` (updated in T027) still checks it.
- The no-JavaScript Add now answers 303 (contract). The 14 existing setup posts to `/cart/add` in
  other test classes now expect 303 (`isSeeOther()` / `303`) instead of 302.
- `AccessibilityMarkupTest` "the menu has no visible inputs" became "the menu's only visible input is
  the search box, with its Search dishes label" (F1; part of T029 done early). The Search button has
  `aria-label="Search dishes"`.
- T026: the test run is green (full `./mvnw verify`: 1205 run, 0 failures, 0 errors). The browser
  check of quickstart §2 is left for the Change 1 checkpoint (no browser tool in this session).

---

## Phase 4: User Story 2: Browse a richer menu by category (Priority: P1), Change 1

**Goal**: the reference-style banner, reassurance strip, chips that filter, a heading and grid for
each category, and square photo cards with price, portion and a pill Add.

**Independent Test**: [quickstart §1](quickstart.md#1-menu-look-and-dishes-user-stories-2-and-3)
items 1 and 3-6 and [quickstart §2](quickstart.md#2-search-and-chips-user-story-1) items 3-4, at
375 and 1280 px.

### Tests for User Story 2 (write first, see them fail)

- [X] T027 [P] [US2] Update `src/test/java/com/freshbite/web/LookAndFeelMarkupTest.java` for approved changes C-2/C-3:
  - the banner has "Fresh every day", the UI-5 heading word for word, and the search box;
  - the strip has "Delivery within Dubai", "Cash on delivery or card", "Cooked fresh every day";
  - "Our menu" is the heading;
  - the chips "All", "Mains", "Sandwiches", "Desserts", "Drinks" are links to `/` and `/?category=…` (keeping `q`), and the chosen one has `aria-current="page"`;
  - no `href="#…"` on the page;
  - each card's footer holds the price, the portion text and the "Add" button.

  Replace only the old `#cat-` chip assertions
- [X] T028 [P] [US2] Update `src/test/java/com/freshbite/menu/MenuPageTest.java`:
  - with "All", the `h2` headings appear in the order Mains, Sandwiches, Desserts, Drinks, each followed by its own grid;
  - `/?category=desserts` shows only the Desserts section (the others `hidden`) and the right count;
  - `/?category=desserts&q=om` shows only Om Ali;
  - a category with no match has no visible heading;
  - every card shows "per plate" (or its portion), from `data-model.md` `MenuDishView.portionText`;
  - there is no dish count under each category heading, only the total next to "Our menu" (FR-007)
- [X] T029 [P] [US2] Update `src/test/java/com/freshbite/web/AccessibilityMarkupTest.java`:
  - the search input has a label;
  - chips and Add buttons are real links or buttons with accessible names;
  - the strip icons are `aria-hidden`;
  - card photos keep the dish name as `alt`, and photos after the first row are `loading="lazy"`

### Implementation for User Story 2

- [X] T030 [US2] Add `portionText` to `src/main/java/com/freshbite/menu/MenuDishView.java` and fill it in `MenuService.toView` from `MenuItem.portion` (`data-model.md` `MenuDishView.portionText`, `MenuItem.portion`) (depends on T008, T019)
- [X] T031 [P] [US2] Create three hand-drawn inline-friendly SVG icons (truck, cash/card, leaf) in `src/main/resources/static/images/icons/` (`delivery.svg`, `payment.svg`, `fresh.svg`). No icon library ([research R7](research.md#r7-green-tokens-and-the-new-look))
- [X] T032 [US2] Restructure `src/main/resources/templates/menu.html`:
  - banner: "Fresh every day" label, the UI-5 heading with part in the primary green, a supporting line, the search form from T023, and a large softened dish photo;
  - the reassurance strip;
  - "Our menu" with the count;
  - the chip links (`aria-current="page"` on the chosen one, `q` kept);
  - each category's `h2` and its own grid (remove the old per-section "[n] dishes" line; FR-007 has one total count);
  - cards with a square photo, name, two-line description, and a footer row with price, portion and a pill "+ Add".

  Keep every `data-cart-form`, CSRF and sold-out behaviour (depends on T023, T030, T031)
- [X] T033 [US2] Add the chip part to `src/main/resources/static/js/menu.js`: a chip click filters at once (`preventDefault`), moves `aria-current` and updates the address with `replaceState`, without scrolling (the chip row may scroll sideways itself on phones) (depends on T024)
- [X] T034 [US2] Style the new menu in `src/main/resources/static/css/site.css`, tokens only:
  - banner with a cream gradient over the photo (text contrast per UI-1);
  - "Fresh every day" pill on `--fb-primary-soft`;
  - strip with pale-green icon circles;
  - chips (selected = primary green), scrolling sideways inside their row below 640 px;
  - grid of 1/2/3/4 columns at <640/640/1024/1200 px, max width 1280 px;
  - square card photo with rounded top corners; hover lift plus `scale(1.04)` zoom in 150-300 ms;
  - everything off under `prefers-reduced-motion: reduce`;
  - 44 px pill Add
- [X] T035 [US2] Run `./mvnw test -Dtest=LookAndFeelMarkupTest,MenuPageTest,AccessibilityMarkupTest,PageStatesTest` until green, then check the menu at 375 and 1280 px against [quickstart §1](quickstart.md#1-menu-look-and-dishes-user-stories-2-and-3)

**Checkpoint**: the menu looks like the reference, in FreshBite's content, and works with
JavaScript off.

**Implementation notes (US2)**:
- `LookAndFeelMarkupTest`: besides the `#cat-` chip assertions, three older assertions contradicted
  the approved UI-5/UI-6 and were replaced, not removed: the full-width Add button (now price and
  portion left, pill Add right), the `IntersectionObserver` chip marking (now `aria-current="page"`
  on the chosen chip), and the 3-column grid check (now also 4 columns from 1200 px and
  `--fb-content: 80rem`, 1280 px). New checks: square photo, `--fb-zoom: 1.04`, theme colour green.
- Leftover orange removed (SC-010): `<meta name="theme-color">` in `layout.html` was `#C2410C`, now
  `#166534`. The logo mark, `cloche.svg`, `empty-cart.svg` and `error-plate.svg` were recoloured to
  the greens; the four category placeholders got a green background (the food drawings keep their
  own colours). `hero-bowl.svg` is not shown on any page and was left as it was.
- Bug found by `MenuLoadTest` (real server): the first Add form now comes after the banner, strip and
  chips, so its CSRF token was first asked for after the response had started; no session could be
  created and the page broke off. `MenuController` now loads the token before drawing the page.
  Regression test: `MenuLoadTest` "Over a real connection the whole menu arrives…" (seen failing
  without the fix).
- T035: tests green (full `./mvnw verify`: 1223 run, 0 failures, 0 errors). The 375/1280 px browser
  check is left for the Change 1 checkpoint (no browser tool in this session).

---

## Phase 5: User Story 3: More dishes with better photos (Priority: P2), Change 1

**Goal**: 28 sample dishes (27 visible), each with its own free-licence square photo and credits.

**Independent Test**: [quickstart §1](quickstart.md#1-menu-look-and-dishes-user-stories-2-and-3)
item 2 and [quickstart §6](quickstart.md#6-data-and-photos).

### Tests for User Story 3 (write first, see them fail)

- [X] T036 [P] [US3] Update `src/test/java/com/freshbite/menu/SampleDataTest.java`:
  - at least 24 visible dishes and at least 5 per category;
  - every dish has a portion (`data-model.md` `MenuItem.portion`);
  - Koshari 65.00 and Basbousa 30.00 kept, Fatta hidden, Hawawshi sold out;
  - the F8 sample orders still resolve to existing dishes.

  Keep every existing assertion
- [X] T037 [P] [US3] Create `src/test/java/com/freshbite/menu/SamplePhotosTest.java`:
  - every dish in `data.sql` has a file in `static/images/dishes/` under the `DishPhotos.slug` name;
  - each file is at most 150 KB and exactly 800 × 800 px (read with the JDK's `javax.imageio`, so no library is added);
  - `static/images/dishes/CREDITS.md` has a row naming every file, with a source URL, licence, download date and a non-empty owner OK date (UI-11)
- [X] T038 [P] [US3] Check that `src/test/java/com/freshbite/menu/MenuLoadTest.java` still runs against the full sample menu (27 visible dishes) within its PERF-1 limit. Raise its data size if it used fewer dishes

### Implementation for User Story 3

- [X] T039 [US3] Rewrite the menu part of `src/main/resources/data.sql` with the 28 dishes in [data-model.md "Sample dishes"](data-model.md#sample-dishes), including `portion` (`data-model.md` `MenuItem.portion`). Leave the F8 sample orders and lines unchanged
- [X] T040 [US3] Find one free-licence photo for each of the 28 dishes, following [research R5](research.md#r5-free-licence-stock-photos):
  - sources: Unsplash or Pexels first, then Wikimedia Commons CC0/CC BY/CC BY-SA;
  - style: dish centred, plain light background, soft light.

  Record source page, photographer and licence in a working list in `specs/006-menu-search-and-login-checkout/research.md` under R5. If a dish has no suitable photo, swap it for another Egyptian dish that has one and update `data.sql` and `data-model.md` to match
- [X] T041 [US3] Crop each photo square, resize it to exactly 800 × 800, and save it as `.jpg` (or `.webp`) of at most 150 KB in `src/main/resources/static/images/dishes/`, named with the `DishPhotos.slug` rule. Replace the 9 existing photos with the new matching style. Use any image tool on the developer machine; nothing is added to `pom.xml`
- [X] T042 [US3] Rewrite `src/main/resources/static/images/dishes/CREDITS.md`: one row per file with dish, file, source page URL, photographer or author, licence (with the attribution text CC BY/CC BY-SA requires), download date and owner OK date. The owner approved free-licence stock photos for the whole set on 2026-12-20 (UI-11), so every row's owner OK date is 2026-12-20 unless the owner later replaces a photo
- [X] T043 [US3] Point the banner photo in `src/main/resources/templates/menu.html` at the new Koshari photo (or the best wide dish photo), with `fetchpriority="high"` and correct `width`/`height`
- [X] T044 [US3] Run `./mvnw test -Dtest=SampleDataTest,SamplePhotosTest,MenuLoadTest,MenuServiceTest` until green, then look at every card in the browser: no placeholders, no broken images, and a consistent look

**Implementation notes (US3)**:
- Photo source: Unsplash and Pexels had no consistent set for Egyptian dishes, so all 28 photos come
  from Wikimedia Commons (CC0, CC BY or CC BY-SA). The author and licence in each `CREDITS.md` row are
  copied from the file's Commons page. The working list is in research.md R5.
- Swap (allowed by T040): no usable free photo of Sobia was found, so it was replaced by
  "Lemon Mint Juice" (15.00 AED, stock 30, per glass). data.sql, data-model.md and the spec examples
  were updated to match.
- Every photo was centre-cropped to a square, resized to 800 × 800 and graded gently so the set looks
  alike. The Tamr Hindi photo is the weakest match (a tight crop of a glass) but has no brand or
  person in it; replace it when the owner supplies a better one.
- `SelfHostedAssetsTest` (UI-11) still checked the old rules: 9 dishes, 800 × 600 (4:3) and the old
  4-column `CREDITS.md`. Its three assertions were brought up to the approved UI-11, not removed or
  loosened: all 28 dishes, exactly 800 × 800 and at most 150 KB, and a full row per photo with dish,
  file, Commons source page, author, licence, download date and owner OK date.
- T044: `SampleDataTest`, `SamplePhotosTest`, `MenuLoadTest` and `MenuServiceTest` pass (39 run,
  0 failures, 0 errors). The whole set was checked on a contact sheet: no placeholders, no broken
  images, and the photos look alike. The in-browser look at 375/1280 px is part of the Change 1
  checkpoint below.
- Full `./mvnw verify` after US3: 1231 run, 0 failures, 0 errors, BUILD SUCCESS.

**Checkpoint (end of Change 1)**: run `./mvnw verify` and report the real summary line. Save the
screenshots `menu`, `menu-search`, `menu-no-match` and `menu-added` at 375 and 1280 px in
`docs/screenshots/`. Change 1 can ship.

---

## Phase 6: User Story 4: Log in before placing an order (Priority: P1), Change 2

**Goal**: only a logged-in customer can open checkout or place an order. Visitors go to login and
come back with the cart; staff get 403.

**Independent Test**: [quickstart §3](quickstart.md#3-checkout-needs-a-login-user-story-4).

### Tests for User Story 4 (write first, see them fail)

- [X] T045 [P] [US4] Create `src/test/java/com/freshbite/order/CheckoutLoginRequiredTest.java`:
  - visitor: `GET /checkout` → 303 `/login?from=/checkout`; normal `POST /checkout` → 303 to the same page, no order, stock and cart unchanged; background `POST` → 401 with an empty body;
  - staff session: `GET` and `POST` → 403 page, no order;
  - after a correct login with `from=/checkout` → 303 `/checkout` and the cart is unchanged;
  - sign-up with `from=/checkout` → checkout with the cart kept;
  - a customer forced to choose a new password returns to checkout afterwards;
  - a session that ended before "Place order" → login redirect, no order;
  - a visitor whose account is locked tries to log in from checkout → "Too many attempts. Try again in 15 minutes.", still on the login page, and the cart is unchanged
- [X] T046 [P] [US4] Add to `src/test/java/com/freshbite/account/CustomerLoginPageTest.java`:
  - `/login?from=/checkout` shows "Log in to place your order." and the link "New here? Create an account" → `/signup?from=/checkout`;
  - `/login` and `/login?from=/cart` show neither;
  - `from=https://evil.example` still falls back to the menu
- [X] T047 [P] [US4] Add to `src/test/java/com/freshbite/order/OrderServiceTest.java`:
  - `placeOrder` with `customerId == null` returns `LoginRequired`, and nothing is locked, written or emptied;
  - an id of a deleted account returns `LoginRequired`.

  Covers `data-model.md` `PlaceOrderResult.LoginRequired` and `customer_order.customer_id` (new orders always linked)
- [X] T048 [P] [US4] Create `src/test/java/com/freshbite/web/CheckoutScriptTest.java` (same approach as `CartScriptTest`): `static/js/checkout.js` handles a 401 by going to `/login?from=/checkout`

### Implementation for User Story 4

- [X] T049 [US4] Add `LoginRequired` to `src/main/java/com/freshbite/order/PlaceOrderResult.java` (`data-model.md` `PlaceOrderResult.LoginRequired`)
- [X] T050 [US4] In `src/main/java/com/freshbite/order/OrderService.java`, return `LoginRequired` from `placeOrder` before any lock or write when `customerId` is null or the account no longer exists ([research R3](research.md#r3-login-required-at-checkout-two-layers)). Every new order is linked to the account (`data-model.md` `customer_order.customer_id`) (depends on T049)
- [X] T051 [US4] Update `src/main/java/com/freshbite/config/SecurityConfig.java`:
  - move `GET /checkout` and `POST /checkout` from `permitAll` to `hasRole("CUSTOMER")`;
  - in `siteEntryPoint`, send a non-background request to `/checkout` with 303 to `/login?from=/checkout`; a background request keeps 401;
  - a staff session falls to the existing 403;
  - update the class comment
- [X] T052 [US4] Handle `LoginRequired` in `src/main/java/com/freshbite/order/CheckoutController.java`: normal post → 303 `/login?from=/checkout`; background post → 401 with no body. Release the checkout token as other refusals do (depends on T050)
- [X] T053 [P] [US4] Update `src/main/java/com/freshbite/account/CustomerLoginController.java` and `src/main/resources/templates/account/login.html`:
  - when `from` is `/checkout`, show "Log in to place your order." (from `UserMessages.LOGIN_TO_ORDER`) above the form;
  - the sign-up line reads "New here? Create an account", linking to `/signup?from=/checkout`
- [X] T054 [P] [US4] Update `src/main/resources/static/js/checkout.js`: on a 401 answer, go to `/login?from=/checkout` (`location.assign`); keep every other path
- [X] T055 [US4] Change the existing tests in `src/test/java/com/freshbite/` that placed orders as a guest so they log in first (`with(user(...))` or the existing `AccountFixtures`), with the same assertions:
  - `CheckoutPageTest`, `CheckoutFetchTest`, `CheckoutLoadTest`, `OrderConcurrencyTest`;
  - `PaymentPageTest`, `SimulatedPaymentPageTest`, `StripeKeySetTest`, `StripePaymentGatewayTest`, `StripeWebhookTest`;
  - `PageStatesTest`, `RejectedOrderAddressTest`, `web/CheckoutPages`.

  Approved change C-4. Note each changed class in the commit message
- [X] T056 [US4] In `src/test/java/com/freshbite/order/CheckoutAccountTest.java`, replace the "Have an account? Log in" tests with "a visitor never sees the checkout page" (the line is removed under C-4/C-6). Keep every logged-in test
- [X] T057 [US4] Run `./mvnw verify` until green and check [quickstart §3](quickstart.md#3-checkout-needs-a-login-user-story-4)

**Implementation notes (US4)**:
- `OrderService.placeOrder` now has one form, `(cart, form, baseUrl, customerId)`. The two shorter
  overloads only ever placed guest orders, so they were removed rather than left to always answer
  `LoginRequired`. The account check runs before the form is validated, so even a bad payment method
  gets `LoginRequired` without touching anything.
- Security: the entry point answers a plain request to `/checkout` with 303 to
  `/login?from=/checkout` (not 302), like every other redirect on the site. Background requests keep
  401, and staff get 403 through the access-denied path. The controller turns `LoginRequired` into
  the same answers, in case the security rule is ever bypassed.
- Login page: "Log in to place your order." (`auth-card__lead`) above the form and "New here? Create
  an account" only when `from` is `/checkout`. Any other `from` keeps "New here? Sign up". The old
  checkout line "Have an account? Log in" was removed from the template, the controller,
  `UserMessages` and the CSS, and the `.checkout-login` style was replaced by `.auth-card__lead`.
- Test support: `AccountFixtures.buyer`/`buyerSession`/`logIn`/`quickAccount` give tests a customer
  without hashing a real password, stored where a real login stores it. `CheckoutLoadTest` (real
  server) logs in through the real login form.
- Changed test classes (T055/T056, approved change C-4). Same assertions, now as a logged-in customer:
  `CheckoutPageTest`, `CheckoutFetchTest`, `CheckoutLoadTest`, `OrderConcurrencyTest`,
  `OrderLoggingTest`, `OrderServiceTest`, `AdminMenuServiceTest`, `AdminOrderConcurrencyTest`,
  `CardOrderTestBase` (`PaymentServiceTest`), `PaymentPageTest`, `SimulatedPaymentPageTest`,
  `StripeKeySetTest`, `PageStatesTest`, `web/CheckoutPages` (used by `AccessibilityMarkupTest` and
  `LookAndFeelMarkupTest`). Assertions that encoded the old rule were replaced with the C-4 rule,
  not removed:
  - `AccountAccessTest` and `AdminAccessTest`: checkout was "open to everyone"; now a customer gets
    200, staff get 403, and a visitor gets 303 to the login page.
  - `CheckoutAccountTest`: the visitor-line and guest-order tests are now "a visitor never sees
    checkout", "the old line is gone", and "a visitor's order is refused" (plain form and fetch).
  - `AccountPagesMarkupTest`: the "checkout for a visitor" page sample is gone (that page no longer
    exists), and the CSS check names `.auth-card__lead` instead of `.checkout-login`.
  - `CustomerLoginPageTest`: the markup test uses `from=/cart` for "Sign up"; `from=/checkout` has
    its own test.
  - `SimulatedPaymentPageTest`: the "only the CSRF inputs" count now looks inside `<main>`, because
    the logged-in header adds Log out forms.
  - `PaymentPageTest` "cancel from another browser": that browser is now a different logged-in
    customer.
  - `CheckoutLoadTest` "session cookie": the cookie is read from the login answer, where the
    checkout session starts.
- T057: full `./mvnw verify`: 1253 run, 0 failures, 0 errors, BUILD SUCCESS. Quickstart §3 steps
  1-5 are covered by `CheckoutLoginRequiredTest` (MockMvc) and `CheckoutLoadTest` (real server). A
  hand check in the browser is still to do.

**Checkpoint**: no order can be created without a customer login (SC-003).

---

## Phase 7: User Story 5: Check out without retyping your details (Priority: P1), Change 2

**Goal**: name and mobile come from the account. The address is filled in, and saved once when
the account has none.

**Independent Test**: [quickstart §4](quickstart.md#4-checkout-without-retyping-user-story-5).

### Tests for User Story 5 (write first, see them fail)

- [X] T058 [P] [US5] Update `src/test/java/com/freshbite/order/CheckoutValidationTest.java`, covering `data-model.md` `CheckoutForm.address`, `CheckoutForm.paymentMethod` and `CheckoutForm.saveAddress`:
  - replace the name and mobile input cases (approved C-5; the rules stay covered by `ContactDetailsRulesTest`, `SignUpServiceTest` and `AccountServiceTest`) with "a `name` or `mobile` sent with the form is ignored and the account's are stored";
  - keep every address and payment-method case
- [X] T059 [P] [US5] Add to `src/test/java/com/freshbite/order/OrderServiceTest.java`:
  - the order stores the account's current name and mobile;
  - with no default address and `saveAddress=true`, the default address is saved;
  - with `saveAddress=false`, nothing is saved;
  - with a default address already set, it is never changed;
  - a refused order (sold out, wrong address) saves nothing;
  - two orders racing with no default address: the first saved address wins.

  Covers `data-model.md` `CheckoutForm.saveAddress` and `data-model.md` `customer.default_address`
- [X] T060 [P] [US5] Add to `src/test/java/com/freshbite/order/CheckoutAccountTest.java`, following the [contracts/ui-routes.md "GET /checkout"](contracts/ui-routes.md#get-checkout-changed) customer page:
  - the "Delivering to" card shows name and mobile, with the "Change in My account" link to `/account`;
  - there are no `name` or `mobile` inputs;
  - the address is filled with the default address;
  - the "Save as my default address" checkbox, checked, appears only when the account has no default address;
  - the address error shows under the field;
  - an account whose saved default address is 4 characters (older data): the field is filled, and "Place order" shows "Enter your delivery address (5 to 300 characters)." with no order created
- [X] T061 [P] [US5] Add to `src/test/java/com/freshbite/account/AccountOrderPageTest.java`: after the customer changes their mobile in "My account", the old order still shows the mobile it was placed with
- [X] T062 [P] [US5] Add to `src/test/java/com/freshbite/payment/PaymentPageTest.java`: after a cancelled card payment the checkout form is refilled with the order's address only (`data-model.md` `PaymentService.Prefill`)

### Implementation for User Story 5

- [X] T063 [US5] Update `src/main/java/com/freshbite/order/CheckoutForm.java`: remove `name` and `mobile`, add `saveAddress` (`data-model.md` `CheckoutForm.address`, `CheckoutForm.paymentMethod`, `CheckoutForm.saveAddress`, `CheckoutForm.checkoutToken`)
- [X] T064 [US5] Change `src/main/java/com/freshbite/order/CheckoutService.java` to `validate(CheckoutForm form, CustomerAccount account)` (the `CustomerAccount` that T066 loads in the order transaction): check address and payment method with the existing rules and messages, then build `CheckoutDetails` from the account's name and mobile (depends on T063)
- [X] T065 [US5] Add `setDefaultAddressIfMissing(String)` to `src/main/java/com/freshbite/account/CustomerAccount.java`. It returns whether it saved, and saves only when the default address is empty (`data-model.md` `customer.default_address`)
- [X] T066 [US5] Update `src/main/java/com/freshbite/order/OrderService.java`:
  - load the account inside the order transaction;
  - validate with T064;
  - after the order is saved, call `setDefaultAddressIfMissing` when `saveAddress` is true, in the same transaction ([research R4](research.md#r4-name-and-mobile-from-the-account-address-saved-once)) (depends on T050, T064, T065)
- [X] T067 [US5] Update `src/main/java/com/freshbite/order/CheckoutController.java`:
  - binder allows only `address`, `paymentMethod`, `saveAddress`, `checkoutToken`;
  - the model gets `deliveringTo` and `showSaveAddress`; `showLoginLine` is removed;
  - prefill uses the account's default address, or the failed payment's address (depends on T063)
- [X] T068 [US5] Update `src/main/java/com/freshbite/payment/PaymentService.java` so `Prefill` carries only the address used by the form (`data-model.md` `PaymentService.Prefill`). Update its callers
- [X] T069 [US5] Update `src/main/resources/templates/checkout.html`:
  - remove the "Have an account?" line and the name and mobile fields;
  - add the "Delivering to" card (name, mobile, "Change in My account");
  - keep the address field and its error;
  - add the `saveAddress` checkbox (label "Save as my default address", checked) only when `showSaveAddress`;
  - keep the payment choices
- [X] T070 [US5] Update `src/main/resources/static/js/checkout.js` so it no longer expects `name`/`mobile` fields and still shows field errors for `address`
- [X] T071 [US5] Run `./mvnw verify` until green and check [quickstart §4](quickstart.md#4-checkout-without-retyping-user-story-5)

**Implementation notes (US5)**:
- Not seen failing first: changing the `CheckoutForm` constructor (T063) stops the old code and the
  new tests from compiling together, so the US5 tests were written first and then run against the
  finished code.
- `OrderService` loads the account inside the order transaction. When `saveAddress` is true it
  locks the account row (`findByIdForUpdate`), so of two orders racing only the first saves the
  address (tested). The address is saved right after the order is written; a later rollback (card
  provider down, any failure) undoes it as well (tested).
- `CheckoutController` fills the address from a failed payment first, then from the account's
  default address. The checkbox starts ticked and is shown only when the account has no default
  address. With JavaScript off, an unticked box sends nothing, which means false.
- Template: the "Your details" heading and the name and mobile fields became the "Delivering to"
  card (`data-delivering-to`, name, mobile, "Change in My account" → `/account`). The checkbox is a
  labelled `check-field` with a 44 px tap height. `checkout.js` handles errors for `address` only.
- Changed tests (C-5). The name and mobile rules stay covered by `ContactDetailsRulesTest`,
  `SignUpServiceTest` and `AccountServiceTest`. Assertions on typed names and mobiles became the
  account's values or the address:
  - `CheckoutValidationTest`: rewritten.
  - `ContactDetailsRulesTest` (checkout case: address only) and `MobileNumbersTest` (message case
    via the shared rule).
  - `OrderServiceTest`, `OrderLoggingTest` (its own made-up account, so "no personal data in the
    log" still means something), `CheckoutPageTest`, `CheckoutFetchTest`, `PaymentPageTest`,
    `PaymentServiceTest` (`Prefill(address)`), `CardOrderTestBase`, `AccessibilityMarkupTest`,
    `PageStatesTest`, `web/CheckoutPages`, the admin/concurrency tests (constructor only).
  - `PaymentPageTest` card orders now use an address that is not the buyer's default, so "refilled
    with the order's address" can be told apart from "filled with the default".
- T071: full `./mvnw verify`: 1258 run, 0 failures, 0 errors, BUILD SUCCESS. Quickstart §4 steps
  1-5 are covered by `CheckoutAccountTest`, `OrderServiceTest`, `AccountOrderPageTest` and
  `PaymentPageTest`. A hand check in the browser is still to do.
- Checkpoint: "Changed by 006" notes added to `specs/002-checkout-and-payment/spec.md` and
  `specs/004-customer-accounts/spec.md`. Screenshots `login-checkout`, `checkout` and
  `checkout-no-address` still need a browser.

**Checkpoint (end of Change 2)**: run `./mvnw verify` and report the real summary line. Save the
screenshots `login-checkout`, `checkout` and `checkout-no-address` (375 and 1280 px). Add a
"Changed by 006" note to `specs/002-checkout-and-payment/spec.md` (guest checkout removed) and to
`specs/004-customer-accounts/spec.md` (FR-024a removed). Change 2 can ship.

---

## Phase 8: User Story 6: Cart and checkout match the new look (Priority: P3), Change 3

**Goal**: the cart follows the reference cart layout, and checkout matches it.

**Independent Test**: [quickstart §5](quickstart.md#5-cart-and-checkout-look-user-story-6).

### Tests for User Story 6 (write first, see them fail)

- [X] T072 [P] [US6] Add to `src/test/java/com/freshbite/cart/CartPageTest.java`, following [contracts/ui-routes.md "GET /cart"](contracts/ui-routes.md#get-cart-look-only):
  - the heading is "Your cart";
  - each line shows "65.00 AED / plate" (from `MenuItem.portion`);
  - the remove control is a `button` with `aria-label="Remove Koshari"`;
  - the "Order summary" card has the item count, the total and a "Checkout" link to `/checkout`;
  - the page has no "Delivery" text;
  - the empty cart still shows "Your cart is empty." and "Browse the menu"
- [X] T073 [P] [US6] Check `src/test/java/com/freshbite/web/CartScriptTest.java` still passes with the bin button (same `data-cart-form="remove"` form). Add a case if the selector changes

### Implementation for User Story 6

- [X] T074 [US6] Add the portion text to `src/main/java/com/freshbite/cart/CartLineView.java` and fill it in `CartService` from `MenuItem.portion` (`data-model.md` `MenuItem.portion`)
- [X] T075 [US6] Update `src/main/resources/templates/cart.html`:
  - heading "Your cart";
  - each line as its own rounded card (photo, name, unit price with portion, the round `−`/`+` stepper forms, line total, a bin `button` with `aria-label="Remove [item]"` in the same remove form);
  - the "Order summary" card (items, total, primary "Checkout" link).

  No delivery line
- [X] T076 [US6] Style the cart and checkout in `src/main/resources/static/css/site.css`, tokens only:
  - line cards and round 44 px stepper buttons;
  - the bin button with hover, focus and pressed states;
  - the summary card, sticky from 1024 px and below the lines under 1024 px;
  - the 200 ms fade on remove (off under reduced motion);
  - the "Delivering to" card and checkbox on checkout
- [X] T077 [US6] Run `./mvnw test -Dtest=CartPageTest,CartScriptTest,CheckoutAccountTest,LookAndFeelMarkupTest` until green and check [quickstart §5](quickstart.md#5-cart-and-checkout-look-user-story-6) at 375 and 1280 px

**US6 notes (implementation)**:

- T072: `CartPageTest` gained a nested `Look` class (heading and 96x96 square photo, unit price with
  portion, bin button, summary card, empty cart). Before the change it ran 47 tests with 5
  failures, as expected. The old `checkoutLink` assertion said "Go to checkout"; per UI-8 it now
  expects the "Checkout" link with `btn--checkout`. The test was changed to the approved rule, not
  removed. The line pattern in `headingAndCards` allows a line break between `id` and `class`.
- T073: `CartScriptTest` passes unchanged: the bin button sits in the same
  `data-cart-form="remove"` form, so no selector changed.
- T074: `CartLineView` has a new `portionUnit` ("plate", "piece", ...) that `CartService` fills
  from `MenuItem.portion` via `Portion.unit()`.
- T075: `cart.html` now has a square 96x96 photo, "65.00 AED / plate", a bin `button` with an inline
  SVG icon (`aria-hidden`) and `aria-label="Remove Koshari"`, no Delivery row, and the "Checkout"
  link.
- T076: `site.css` (tokens only, file kept LF):
  - square `.cart-line__thumb`;
  - round 44 px `.stepper__btn`;
  - `.bin-btn` with hover (danger-soft), focus-visible and pressed states;
  - `.btn--checkout` at 48 px.

  These were already in place: the sticky summary from 1024 px, the 200 ms fade (off under reduced
  motion), and the "Delivering to" card and checkbox from US5.
- T077: the targeted tests pass. Full `./mvnw verify`: 1263 run, 0 failures, 0 errors, BUILD
  SUCCESS. The hand check at 375 and 1280 px and the screenshots still need a browser.

**Checkpoint (end of Change 3)**: save the screenshots `cart` and `cart-empty` (375 and 1280 px).

---

## Phase 9: Polish and cross-cutting checks

- [X] T078 [P] Add a "Changed by 006" note to `specs/001-menu-and-cart/spec.md`: chips filter instead of jumping to `#cat-…`, the card layout changed, and the dish count is 28
- [ ] T079 [P] Re-take the staff-page and error-page screenshots in `docs/screenshots/` (admin orders, dishes, reports, login, reset; error 403, 404, 500) at 375 and 1280 px to show the green tokens, and check that no staff or error page has leftover orange (SC-010)
- [X] T080 Search the code for leftovers: no `style="` in templates; no `#` redirect in controllers; no orange hex outside the token block of `src/main/resources/static/css/site.css`; no "Have an account" text; no `name`/`mobile` checkout fields
- [ ] T081 Run Chrome Lighthouse (Accessibility) on the menu, cart, login from checkout, checkout, the staff orders, dishes and reports pages, and the 403, 404 and 500 pages. Each must score at least 90 (UI-12, SC-007). Record the scores in `specs/006-menu-search-and-login-checkout/quickstart.md`. Run by hand or with the browser tool if available; never claim a score that was not measured
- [ ] T082 Walk through all of [quickstart.md](quickstart.md), with JavaScript on and off. Include SC-001 (on a phone, time finding and adding a named dish: under 15 seconds) and SC-008 (show the product owner the 1280 px screenshots next to the reference screenshots). Record both results in `specs/006-menu-search-and-login-checkout/quickstart.md`
- [X] T083 Run `./mvnw verify` and report the real summary line (tests run, failures, errors) and how it compares with the T003 baseline

**Polish notes (implementation)**:

- T078: added a "Changed by 006" note under the status of `specs/001-menu-and-cart/spec.md`
  (search, chips that filter in place, card look, green, 28 dishes, new cart look).
- T080: no `style="` in templates, no `#` redirect in controllers, no "Have an account" line on
  checkout, and no `name`/`mobile` field on the checkout form or in `CheckoutForm`. The only orange
  in `site.css` is `--fb-accent` in the token block, used for the cart-count badge (C-7).
  "Already have an account?" on the sign-up page is the normal switch link.
  - Found outside `site.css`: the old orange (`#C2410C`, `#9A3412`) is still in `images/hero-bowl.svg`
    (not used by any page) and in the fallback photos `images/placeholders/mains.svg` and
    `desserts.svg`. The fallbacks show only for a dish with no photo; all 28 sample dishes have one.
  - The art on the staff and error pages (`cloche.svg`, `error-plate.svg`, `empty-cart.svg`) has
    none. Waiting on the owner: recolour or keep as food colour.
- T079, T081, T082: **not done**. They need a browser (screenshots, Lighthouse) and a person (the
  SC-001 timing, the SC-008 review with the product owner), and none is available in this session.
  No score or result is recorded until it is measured.
- T083: `./mvnw verify`: `Tests run: 1263, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS.
  That is 152 more tests than the T003 baseline (1111), with still 0 failures and 0 errors.

---

## Dependencies and execution order

### Phase dependencies

- **Setup (Phase 1)**: none. T001 and T002 need the user's answer before any commit.
- **Foundational (Phase 2)**: after Setup. **Blocks every story.**
- **Change 1**:
  - US1 (Phase 3) after Foundational;
  - US2 (Phase 4) after US1, because it extends the same `menu.html`, `menu.js` and `site.css` (T032 needs T023; T033 needs T024);
  - US3 (Phase 5) after Foundational; its tests and photo work (T036-T042) can run alongside US1/US2, and only T043 needs T032.
- **Change 2**: US4 (Phase 6) after Change 1 is verified. US5 (Phase 7) after US4, because T066 builds on T050 and both stories change `CheckoutController` and `OrderService`.
- **Change 3**: US6 (Phase 8) after Change 2 (its checkout styles style the T069 markup).
- **Polish (Phase 9)**: after the changes wanted. T081 and T082 need all three.

### Within each story

Tests first and failing → records and enums → services → controllers and security → templates, JS
and CSS → story run → checkpoint.

### Parallel opportunities

- **Phase 2**: T004, T005, T006, T007, T009, T010 and T011 are separate files; T008 after T007.
- **US1**: T013-T017 together; T018 alongside the tests; T022 alongside T019-T021.
- **US2**: T027-T029 together; T031 alongside T030.
- **US3**: T036-T038 together; photo work (T040-T042) can start right after Phase 2, alongside US1.
- **US4**: T045-T048 together; T053 and T054 alongside T049-T052.
- **US5**: T058-T062 together; T065 alongside T063-T064.
- **US6**: T072 and T073 together.
- **Polish**: T078 and T079 together.

---

## Parallel example: User Story 1

```text
# Tests together (different files):
Task: "T013 MenuServiceFilterTest"
Task: "T014 MenuServiceTest search cases"
Task: "T015 MenuSearchTest page cases"
Task: "T016 CartPageTest no-JS add keeps the view"
Task: "T017 MenuScriptTest"

# While the tests are written:
Task: "T018 MenuFilter record"
```

## Parallel example: User Story 3 (alongside US1)

```text
Task: "T036 SampleDataTest counts"
Task: "T037 SamplePhotosTest size, shape, credits"
Task: "T040-T042 find, resize and credit the 28 photos"
```

## Parallel example: User Story 4

```text
Task: "T045 CheckoutLoginRequiredTest"
Task: "T046 CustomerLoginPageTest note and link"
Task: "T047 OrderServiceTest LoginRequired"
Task: "T053 login.html note and sign-up link"
Task: "T054 checkout.js 401 handling"
```

---

## Implementation strategy

### MVP first (Change 1: US1 + US2)

1. Phase 1 (starting point, approvals) and Phase 2 (portion, green tokens, messages).
2. Phase 3 (US1): search on the server and in the page.
3. Phase 4 (US2): the new menu layout.
4. **Stop and check**: `./mvnw verify` plus quickstart §1 and §2. The menu is shippable with the
   existing 9 photos; US3 then adds the rest.

### Incremental delivery

1. **Change 1** (US1 → US2 → US3): new menu, search, 28 dishes and photos. Verify, take
   screenshots, ship.
2. **Change 2** (US4 → US5): checkout needs login, with no retyping. Verify, take screenshots,
   update the notes in specs 002/004, ship.
3. **Change 3** (US6): cart and checkout look. Verify, take screenshots, ship.
4. **Polish**: notes, staff screenshots, accessibility scores, final `./mvnw verify`.

Each change is reviewed and committed separately, and only when the user asks.

---

## Baseline

- **T001** (2026-12-20): the user chose to commit the `ui-polish` work first: commit `65062b0`.
  Before that commit one test failed (`PageStatesTest.checkoutStates`) only because the working copy
  of `site.css` had CRLF line endings; the file was normalised to LF (no content change).
- **T002** (2026-12-20): `docs/REQUIREMENTS.md` and this spec folder committed: `ea6d27b`.
- **T003** baseline on `ea6d27b`, `./mvnw verify` with JDK 23 (`--release 21`):
  `Tests run: 1111, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS.
- Note: this machine's `JAVA_HOME` points to JDK 8; builds here set `JAVA_HOME` to JDK 23 for the
  command only.
