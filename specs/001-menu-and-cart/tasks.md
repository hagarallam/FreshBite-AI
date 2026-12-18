---

description: "Task list for Menu and Cart (F1, F2)"
---

# Tasks: Menu and Cart (F1, F2)

**Input**: Design documents from `specs/001-menu-and-cart/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/ui-routes.md,
quickstart.md

**Tests**: REQUIRED. Constitution principle II and CLAUDE.md need tests for the happy path,
every rule, every "When it goes wrong" line, edge cases and wrong input. Each test has a
plain-language `@DisplayName`. Write each story's tests first and see them fail before
implementing.

**Organization**: tasks are grouped by user story. US1 = Browse the menu (F1). US2 = Build a cart
and see the total, and US3 = Wrong or impossible quantities are refused; together they are F2.

**Delivery** (plan.md "Delivery order"): **Change 1** = Phases 1-3 (skeleton + F1). **Change 2**
= Phases 4-6 (F2). US2 and US3 ship together because an add without the US3 checks must never be
released.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: US1, US2 or US3 from spec.md
- Paths: `src/main/java/com/freshbite/...`, `src/main/resources/...`,
  `src/test/java/com/freshbite/...` (plan.md "Project Structure")

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: a Spring Boot 4 project that builds with the Maven wrapper.

- [X] T001 Set `JAVA_HOME` to `C:\Program Files\Java\jdk-22` (Bash: `/c/Program Files/Java/jdk-22`) and put its `bin` first on `PATH` for every build command, as in specs/001-menu-and-cart/quickstart.md "Prerequisites"; confirm `java -version` shows 22.0.1; stop and tell the user if it does not
- [X] T002 Create pom.xml with the latest Spring Boot 4.x GA parent, `java.version` 21, `groupId` `com.freshbite`, artifact `freshbite`, and only the dependencies in research.md R1: `spring-boot-starter-webmvc`, `spring-boot-starter-thymeleaf`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`, runtime `com.h2database:h2` and `com.mysql:mysql-connector-j`, test `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`, `spring-boot-starter-security-test`
- [X] T003 Generate the Maven wrapper (mvnw, mvnw.cmd, .mvn/wrapper/maven-wrapper.properties) at the repository root and check that `./mvnw -v` reports Java 22.0.1 (the pom's `java.version` 21 still compiles with `--release 21`)
- [X] T004 [P] Create .gitignore at the repository root ignoring `target/`, IDE folders (`.idea/`, `*.iml`, `.vscode/`) and `*.log`
- [X] T005 Create the application class in src/main/java/com/freshbite/FreshBiteApplication.java
- [X] T006 Create src/main/resources/application.properties for the default H2 profile per research.md R4, R10, R11: in-memory H2 with no fixed URL (Spring Boot gives each application context its own uniquely named database, so test contexts never wipe each other), `spring.jpa.hibernate.ddl-auto=create-drop`, `spring.jpa.defer-datasource-initialization=true`, `spring.jpa.open-in-view=false`, `server.servlet.session.timeout=30m`, `server.error.whitelabel.enabled=false`, `server.error.include-stacktrace=never`, `server.error.include-message=never`, `server.error.include-exception=false`, `server.error.include-binding-errors=never`; no secrets
- [X] T007 [P] Create src/main/resources/application-mysql.properties per research.md R11: `jdbc:mysql://localhost:3306/freshbite`, username `freshbite`, password `${FRESHBITE_DB_PASSWORD}`, `spring.jpa.hibernate.ddl-auto=validate`
- [X] T008 [P] Create src/test/resources/application-test.properties with `spring.sql.init.mode=never` (tests create their own dishes; research.md R11)

**Checkpoint**: `./mvnw verify` builds an empty project (0 tests) with JDK 22, compiling for Java 21.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: shared types, data, security, layout and error pages used by every story.

**⚠️ CRITICAL**: no user-story work starts until this phase is complete.

### Tests for the foundation (write first, see them fail)

- [X] T009 [P] Write AedFormatTest in src/test/java/com/freshbite/common/AedFormatTest.java: 65 → `65.00 AED`, 1300 → `1,300.00 AED`, 10000 → `10,000.00 AED`, 0.01 → `0.01 AED`, 0 → `0.00 AED`, same output with the JVM default locale set to `ar-AE` and `de-DE` (research.md R6); a `@DisplayName` on each test
- [X] T010 [P] Write MenuItemRepositoryTest in src/test/java/com/freshbite/menu/MenuItemRepositoryTest.java (`@DataJpaTest`, profile `test`): only dishes with data-model.md `MenuItem.active` = true are returned, ordered by `MenuItem.name` A to Z; a `MenuItem.price` of 65.00 reads back as `65.00` (scale 2)
- [X] T011 [P] Write ErrorPageTest in src/test/java/com/freshbite/web/ErrorPageTest.java (`@SpringBootTest(webEnvironment = RANDOM_PORT)` + JDK `HttpClient`, profile `test`; MockMvc does not render the server's error pages): a nested `@TestConfiguration` adds a throwing controller at `GET /test-errors/404` (`DishNotFoundException`) and `GET /test-errors/500` (`IllegalStateException`) plus an `@Order(0)` `SecurityFilterChain` with `securityMatcher("/test-errors/**")` that permits only those paths (nothing in src/main changes); the 404 and 500 pages show the headings from contracts/ui-routes.md "Error pages"; `POST /cart/add` without a CSRF token gives the 403 page; an unknown URL gives the 403 page, never 200; no error page contains `Exception`, `at com.`, `SQL` or `Whitelabel`; every error page has the viewport meta tag

### Implementation for the foundation

- [X] T012 [P] Create the Category enum in src/main/java/com/freshbite/menu/Category.java with values, display names and order from data-model.md `Category`
- [X] T013 Create the MenuItem JPA entity for table `menu_item` in src/main/java/com/freshbite/menu/MenuItem.java with fields and column rules from data-model.md `MenuItem.id`, `MenuItem.name`, `MenuItem.description`, `MenuItem.category` (stored by enum name), `MenuItem.price` (`BigDecimal`, precision 7, scale 2), `MenuItem.stock`, `MenuItem.active`, and an index on `active` (depends on T012)
- [X] T014 Create MenuItemRepository in src/main/java/com/freshbite/menu/MenuItemRepository.java with `findByActiveTrueOrderByNameAsc()` (depends on T013)
- [X] T015 [P] Create AedFormat in src/main/java/com/freshbite/common/AedFormat.java per research.md R6 (pattern `#,##0.00`, fixed English symbols, `HALF_UP`, suffix ` AED`) so T009 passes
- [X] T016 [P] Create UserMessages in src/main/java/com/freshbite/common/UserMessages.java with the constants and exact text from data-model.md "Exact messages used by this feature" and helpers `onlyNLeft(int)` and `notAvailable(String)`
- [X] T017 [P] Create DishNotFoundException in src/main/java/com/freshbite/common/DishNotFoundException.java annotated to give HTTP 404 (research.md R5)
- [X] T018 Create SecurityConfig in src/main/java/com/freshbite/config/SecurityConfig.java per research.md R9 and contracts/ui-routes.md "Routes": permit `GET /`, `GET /cart`, `POST /cart/add`, `POST /cart/update`, `POST /cart/remove`, `/css/**`, `/images/**`, `/favicon.ico`, `/error`; `anyRequest().denyAll()`; CSRF left on (default session token store); no form login or HTTP Basic
- [X] T019 [P] Create the mobile-first stylesheet src/main/resources/static/css/site.css (no framework): single column at 375 px, no fixed widths wider than the screen, buttons and inputs at least 44 px tall, visible focus outline, readable alert style for `role="alert"`
- [X] T020 Create the shared layout src/main/resources/templates/layout.html: `<html lang="en">`, `<meta name="viewport" content="width=device-width, initial-scale=1">`, link to site.css, a header with the FreshBite name linking to `/`, a slot for the cart summary that renders nothing when no `cartSummary` model attribute is present (filled in by US2), and a main content slot (depends on T019)
- [X] T021 Create the error templates src/main/resources/templates/error/403.html, src/main/resources/templates/error/404.html, src/main/resources/templates/error/500.html and src/main/resources/templates/error.html using the layout and the proposed wording from contracts/ui-routes.md "Error pages", each with a "Back to the menu" link to `/`; no exception, message or trace variables are rendered, so T011 passes (depends on T020)
- [X] T022 [P] Create src/main/resources/data.sql with the fake dishes from data-model.md "Sample data" (values for `MenuItem.name`, `MenuItem.category`, `MenuItem.price`, `MenuItem.stock`, `MenuItem.active`; short fake descriptions within `MenuItem.description`), including hidden Fatta and sold-out Hawawshi; plain SQL that also runs on MySQL; no apostrophes in names
- [X] T023 [P] Create src/main/resources/db/mysql/schema.sql: `CREATE TABLE IF NOT EXISTS menu_item` matching data-model.md `MenuItem.*` columns, with the CHECK constraints and the `active` index from data-model.md, so `ddl-auto=validate` passes against it

**Checkpoint**: `./mvnw verify` passes T009-T011; the app starts on H2 and unknown URLs give friendly pages.

---

## Phase 3: User Story 1 - Browse the menu (Priority: P1) 🎯 MVP

**Goal**: anyone sees visible dishes grouped by category with AED prices; sold-out dishes show
"Sold out" with no Add button; hidden dishes never appear; an empty menu shows the F1 message
(FR-001 to FR-007).

**Independent Test**: start on H2 with data.sql, open `/`, and check the categories, Koshari
`65.00 AED`, Hawawshi "Sold out" and Fatta absent (quickstart.md step 2, first row). The Add
button in US1 scenario 1 comes with the cart in Change 2 and is tested in T033.

### Tests for User Story 1 (write first, see them fail)

- [X] T024 [P] [US1] Write MenuServiceTest in src/test/java/com/freshbite/menu/MenuServiceTest.java (Mockito repository): categories in the order of data-model.md `Category`; a category with no visible dish is left out; dishes A to Z by name; a hidden dish (stock 0 and stock > 0) is never included; stock 0 → `soldOut`; no visible dish → `empty` and no sections; `priceText` uses the current price (`65.00 AED`, then `70.00 AED` after a change)
- [X] T025 [P] [US1] Write MenuPageTest in src/test/java/com/freshbite/menu/MenuPageTest.java (`@SpringBootTest` + MockMvc, profile `test`, dishes saved per test): `GET /` works without login; Koshari shows under Mains with its description and `65.00 AED`; Hawawshi shows exactly `Sold out`; Fatta's name is absent; with no visible dish the page shows exactly `Our menu is being updated. Please check back soon.`; a price change in the database shows on the next request; each dish element has `id="dish-{id}"`
- [X] T026 [P] [US1] Write SampleDataTest in src/test/java/com/freshbite/menu/SampleDataTest.java (default profile, so data.sql loads): at least one dish with `stock = 0` and `active = true`, and at least one with `active = false`
- [X] T027 [P] [US1] Write MenuLoadTest in src/test/java/com/freshbite/menu/MenuLoadTest.java (`@SpringBootTest(webEnvironment = RANDOM_PORT)`, JDK `HttpClient`, no new library): 50 parallel `GET /` all return 200 and each takes under 2 seconds (PERF-1, SC-001)

### Implementation for User Story 1

- [X] T028 [P] [US1] Create the view records MenuView, MenuSection and MenuDishView in src/main/java/com/freshbite/menu/MenuView.java, src/main/java/com/freshbite/menu/MenuSection.java and src/main/java/com/freshbite/menu/MenuDishView.java with the fields in data-model.md "MenuView" and "MenuDishView"
- [X] T029 [US1] Implement MenuService in src/main/java/com/freshbite/menu/MenuService.java per research.md R13: one read-only transactional call to `findByActiveTrueOrderByNameAsc()`, grouping into an ordered map by data-model.md `MenuItem.category`, empty categories left out, `soldOut` when `MenuItem.stock` is 0, `priceText` from `AedFormat`; returns `MenuView` so T024 passes (depends on T014, T015, T028)
- [X] T030 [US1] Implement MenuController in src/main/java/com/freshbite/menu/MenuController.java: `GET /` puts `menu` in the model and returns `menu`; no rules in the controller (depends on T029)
- [X] T031 [US1] Create src/main/resources/templates/menu.html using the layout, per contracts/ui-routes.md "GET / menu page": a section and heading per category, each dish in an element with `id="dish-{id}"` showing name, description and price text; a sold-out dish shows `Sold out`; the empty menu shows the F1 message; no Add form yet (US2 adds it), so T025 passes (depends on T020, T030)

**Checkpoint**: Change 1 is complete. `./mvnw verify` passes T009-T011 and T024-T027; report the real summary line. US1 works alone.

---

## Phase 4: User Story 2 - Build a cart and see the total (Priority: P2)

**Goal**: visitors add dishes from the menu, open the cart, change and remove lines, and see line
totals, the cart total and a header summary, always worked out from current stored prices; lines
that became unavailable are marked and not counted (FR-008 to FR-012, FR-016, FR-018, FR-023).

**Independent Test**: on the menu add 2 × Koshari and 1 × Basbousa, open `/cart`, and see
`130.00 AED`, `30.00 AED`, total `160.00 AED`, header `3 items · 160.00 AED`; change and remove
lines (quickstart.md step 2).

### Tests for User Story 2 (write first, see them fail)

- [X] T032 [P] [US2] Write the happy-path and display tests in src/test/java/com/freshbite/cart/CartServiceTest.java (nested class `WhenEverythingIsValid`; Mockito repository): add 1 creates a line; adding again adds 1 to the same line; set quantity 1 and 20 accepted; remove deletes the line; remove or update of a dish not in the cart changes nothing; `view` gives 2 × 65.00 + 1 × 30.00 = `160.00 AED` and itemCount 3; a price change gives the new line total and total; the cart holds only ids and quantities (data-model.md `Cart.lines`); FR-023: a hidden or stock-0 line is `UNAVAILABLE` with `Sorry, Basbousa is not available right now.` and is left out of the total and count; a line above stock is `NOT_ENOUGH_STOCK` with `Sorry, only 5 left.`, left out, and counted again after setting it to 5; adding to the cart never changes `MenuItem.stock` (FR-018)
- [X] T033 [P] [US2] Write the flow tests in src/test/java/com/freshbite/cart/CartPageTest.java (nested class `HappyPath`; `@SpringBootTest` + MockMvc with CSRF, profile `test`): `POST /cart/add` redirects to `/` with no flash message; the menu shows an Add form for available dishes and none for sold-out dishes; `GET /cart` shows the lines, line totals and `160.00 AED`; the header shows `3 items · 160.00 AED` on the menu and the cart; update redirects to `/cart`; remove redirects to `/cart`; an empty cart shows exactly `Your cart is empty.` with a link to `/`; a hidden line shows its message and is not in the total; two separate sessions have separate carts; `server.servlet.session.timeout` is 30 minutes

### Implementation for User Story 2

- [X] T034 [P] [US2] Create Cart in src/main/java/com/freshbite/cart/Cart.java per data-model.md `Cart.lines` and research.md R3: `Serializable`, an insertion-ordered map dish id → quantity, package-private changes used only by `CartService`, a read-only copy for viewing, and changes synchronized on the cart
- [X] T035 [P] [US2] Create LineStatus, CartLineView, CartView and CartResult in src/main/java/com/freshbite/cart/LineStatus.java, src/main/java/com/freshbite/cart/CartLineView.java, src/main/java/com/freshbite/cart/CartView.java and src/main/java/com/freshbite/cart/CartResult.java with the fields in data-model.md "CartView and CartLineView", "Line status" and "Results of cart actions"
- [X] T036 [US2] Implement CartService in src/main/java/com/freshbite/cart/CartService.java: `addOne(cart, dishId)`, `setQuantity(cart, dishId, rawQuantity)`, `remove(cart, dishId)` and `view(cart)`. `view` reads all dishes for the cart's ids in one query and works out each line's status per data-model.md "Line status" (from `MenuItem.active`, `MenuItem.stock` and `Cart.lines`). It counts only `OK` lines in `itemCount` and `total` (`BigDecimal`, `AedFormat`). Unknown ids throw `DishNotFoundException`. The FR-013 checks are added in US3 (T042); this task makes T032 pass (depends on T014, T015, T016, T034, T035)
- [X] T037 [US2] Implement CartController in src/main/java/com/freshbite/cart/CartController.java per contracts/ui-routes.md: gets or creates the `Cart` session attribute `cart`; `GET /cart`; `POST /cart/add` (reads only `dishId`; any `quantity`, `price` or `total` is ignored) → redirect `/`; `POST /cart/update` (`dishId`, `quantity` as raw text) → redirect `/cart`; `POST /cart/remove` → redirect `/cart`; a refused `CartResult` becomes flash attributes `cartError` and `cartErrorDishId`; no rules in the controller (depends on T036)
- [X] T038 [US2] Implement CartSummaryAdvice in src/main/java/com/freshbite/cart/CartSummaryAdvice.java: a `@ControllerAdvice` that adds `cartSummary` (itemCount and total text from `CartService.view`) to every page, using the session cart without creating a new session when none exists (research.md R8) (depends on T036)
- [X] T039 [US2] Fill the cart summary in src/main/resources/templates/layout.html: a link to `/cart` showing `Cart: N items · X AED` (`1 item` for one; empty cart `Cart: 0 items · 0.00 AED`), per contracts/ui-routes.md "Header" (depends on T038)
- [X] T040 [US2] Create src/main/resources/templates/cart.html using the layout, per contracts/ui-routes.md "GET /cart cart page": the empty-cart message and menu link; one row per line with `id="line-{dishId}"`, name, unit price, a quantity form with a visible `<label for>` (`inputmode="numeric"`, `min="1"`, `max="20"` as hints only), line total, a remove form, the FR-023 message on marked lines, and the cart total; every form uses `th:action` so the CSRF token is added (depends on T037)
- [X] T041 [US2] Add the Add form to each available dish in src/main/resources/templates/menu.html: `POST /cart/add` with only a hidden `dishId` and a button `Add` with `aria-label="Add {name}"`; no form for sold-out dishes; `th:action` for the CSRF token, so T033 passes (depends on T037)

**Checkpoint**: T032 and T033 pass. US2 is not released without US3.

---

## Phase 5: User Story 3 - Wrong or impossible quantities are refused (Priority: P2)

**Goal**: whatever is typed or sent, the cart never holds a quantity outside 1-20, never more than
the stock left, and never a hidden or sold-out dish; each refusal shows the exact F2 message and
leaves the cart unchanged (FR-013 to FR-015, FR-019, FR-020).

**Independent Test**: send each wrong input from the F2 "When it goes wrong" table, including
edited requests, and check the message and that the cart is unchanged (contracts/ui-routes.md
"POST /cart/add" and "POST /cart/update" tables).

### Tests for User Story 3 (write first, see them fail)

- [X] T042 [P] [US3] Write the refusal tests in src/test/java/com/freshbite/cart/CartServiceTest.java (nested class `WhenInputIsWrong`, after T032): hidden or sold-out dish on add and on update → exactly `Sorry, Hawawshi is not available right now.` (and the hidden dish's name); 21st add → `Choose 1 to 20.`; add with 5 in the cart and stock 5 → `Sorry, only 5 left.`; set quantity `0`, `21`, `-1`, `999`, `99999999999`, `2.5`, `1e2`, `abc`, `""`, `+` → `Choose 1 to 20.`; `" 5 "` accepted as 5; set = stock accepted, stock + 1 → `Sorry, only N left.`; 21 with 5 left → `Choose 1 to 20.` (order of checks); after **every** refusal the cart equals a copy taken before the call; unknown dish id on add, update **and remove** → `DishNotFoundException`
- [X] T043 [P] [US3] Write the refusal page tests in src/test/java/com/freshbite/cart/CartPageTest.java (nested class `Refusals`, after T033): a refused add redirects to `/` and the menu shows the exact message inside that dish's element with `role="alert"`; a refused update shows the message on that line; quantity `999` sent by hand → `Choose 1 to 20.` and the cart is unchanged; `price=0.01` and `total=1` on add and update are ignored (shown totals unchanged); add with `quantity=5` still adds exactly 1; POST without a CSRF token → status 403 and the cart is unchanged; `dishId=abc` and an unknown id → status 404 and the cart is unchanged (the error pages' content is checked in ErrorPageTest, T011)

### Implementation for User Story 3

- [X] T044 [US3] Add the FR-013 checks to src/main/java/com/freshbite/cart/CartService.java per research.md R5: for `addOne` and `setQuantity`, first the dish exists (else `DishNotFoundException`), is visible (`MenuItem.active`) and has `MenuItem.stock` > 0 (else `UserMessages.notAvailable(name)`); then the resulting quantity is a whole number 1-20 per data-model.md `Cart.lines` (raw text trimmed, must match `-?[0-9]+`, length-checked before parsing so it cannot overflow; else `Choose 1 to 20.`); then it is not above `MenuItem.stock` (else `UserMessages.onlyNLeft(stock)`); the cart is changed only after every check passes, so T042 passes (depends on T036)
- [X] T045 [US3] Handle non-numeric `dishId` in src/main/java/com/freshbite/cart/CartController.java: take `dishId` as text and turn a missing or non-numeric value into `DishNotFoundException` (404), never a 400 page with technical text (depends on T037)
- [X] T046 [US3] Show refusal messages in src/main/resources/templates/menu.html and src/main/resources/templates/cart.html: when `cartErrorDishId` matches the dish or line, render `cartError` inside it in an element with `role="alert"`; nothing is shown after a successful add (clarification Q2), so T043 passes (depends on T040, T041, T045)

**Checkpoint**: Change 2 is complete. T032, T033, T042 and T043 pass. US2 and US3 work together.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: checks that cover all stories, then the final gate.

- [X] T047 [P] Write AccessibilityMarkupTest in src/test/java/com/freshbite/web/AccessibilityMarkupTest.java (MockMvc, profile `test`): the viewport meta tag and `<html lang="en">` are on the menu and cart pages; every `<input` that is not hidden on the cart page has a matching `<label for="...">`; every Add button has an `aria-label`; no element has a `tabindex` above 0 and every control is a native `button`, `input` or `a href` (reachable with the keyboard); it reads src/main/resources/static/css/site.css and checks that `button` and `input` rules set `min-height` of at least `44px` and that no `width` or `min-width` is above `375px` (USE-1, USE-3). The error pages' viewport check is in T011
- [X] T048 [P] Review all classes under src/main/java/com/freshbite/ for logging: nothing logs request parameters, session contents or SQL with values; no secret, password or real data appears in any file under src/main/resources/ (constitution I, PRI-3, SEC-1)
- [X] T049 [P] Check that controllers in src/main/java/com/freshbite/menu/MenuController.java and src/main/java/com/freshbite/cart/CartController.java hold no business rules and that every user-facing message in templates and services matches data-model.md "Exact messages used by this feature" word for word (CLAUDE.md, constitution III)
- [X] T050 Run `./mvnw verify` against pom.xml at the repository root and record the real summary line (tests run, failures, errors, skipped). Fix the code, never the tests, until it passes
- [ ] T051 Walk through specs/001-menu-and-cart/quickstart.md steps 2 and 3 on the running app (H2), including the 375 px check in the browser developer tools; report what was checked by hand and anything that failed

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies; T001 first.
- **Foundational (Phase 2)**: depends on Setup; blocks all stories.
- **US1 (Phase 3)**: depends on Foundational. Ends Change 1.
- **US2 (Phase 4)**: depends on Foundational and on US1's menu page (T031), because the Add form
  goes on the menu.
- **US3 (Phase 5)**: depends on US2 (same service, controller, templates and test classes).
- **Polish (Phase 6)**: depends on US1-US3.

### User Story Dependencies

- **US1 (P1)**: independent after Phase 2.
- **US2 (P2)**: needs US1's `menu.html`. Its tests do not depend on US1's tests.
- **US3 (P2)**: needs US2's `CartService`, `CartController` and templates; released with US2.

### Within Each User Story

- Tests are written first and fail, then the code makes them pass.
- Views/records → service → controller → templates.
- `./mvnw verify` at each checkpoint.

### Parallel Opportunities

- Phase 1: T004, T007, T008 in parallel after T002/T003.
- Phase 2: T009, T010, T011 (tests) in parallel; T012, T015, T016, T017, T019, T022, T023 in
  parallel; T013 → T014 and T020 → T021 are chains.
- US1: T024-T027 in parallel; T028 in parallel with the tests.
- US2: T032 and T033 in parallel; T034 and T035 in parallel.
- US3: T042 and T043 touch different files and can run in parallel, but T042 follows T032 and
  T043 follows T033 in the same files.
- Polish: T047, T048, T049 in parallel.

---

## Parallel Example: User Story 1

```text
# Tests for US1 together:
Task: "Write MenuServiceTest in src/test/java/com/freshbite/menu/MenuServiceTest.java"
Task: "Write MenuPageTest in src/test/java/com/freshbite/menu/MenuPageTest.java"
Task: "Write SampleDataTest in src/test/java/com/freshbite/menu/SampleDataTest.java"
Task: "Write MenuLoadTest in src/test/java/com/freshbite/menu/MenuLoadTest.java"

# View records alongside the tests:
Task: "Create MenuView, MenuSection, MenuDishView in src/main/java/com/freshbite/menu/"
```

## Parallel Example: User Story 2

```text
Task: "Write CartServiceTest happy path in src/test/java/com/freshbite/cart/CartServiceTest.java"
Task: "Write CartPageTest happy path in src/test/java/com/freshbite/cart/CartPageTest.java"
Task: "Create Cart in src/main/java/com/freshbite/cart/Cart.java"
Task: "Create LineStatus, CartLineView, CartView, CartResult in src/main/java/com/freshbite/cart/"
```

---

## Implementation Strategy

### MVP First (User Story 1 only = Change 1)

1. Phase 1: Setup (point JAVA_HOME at JDK 22 first).
2. Phase 2: Foundational.
3. Phase 3: US1.
4. **Stop and check**: `./mvnw verify` summary line plus quickstart step 2, first row. This is a
   usable menu.

### Incremental Delivery

1. Change 1: Setup + Foundational + US1 → menu live.
2. Change 2: US2 + US3 together → cart live with every rule enforced.
3. Polish, then the final `./mvnw verify` and quickstart walk-through.

---

## Notes

- [P] = different files, no dependency on an unfinished task.
- Never delete, skip or weaken a test to make the build pass; fix the code (CLAUDE.md).
- Use the exact messages from data-model.md, and the error-page, Add button and header text from
  contracts/ui-routes.md (confirmed 2026-12-16).
- The manual-only 375 px browser check in plan.md Complexity Tracking still needs product-owner
  approval.
- Commit after each change (Change 1, Change 2) on a feature branch, not `master`.

## Phase 7: Look and feel retrofit (2026-12-18, UI-1 to UI-12, constitution v1.1.0)

- [X] T060 Design tokens (UI-1 to UI-3) at the top of src/main/resources/static/css/site.css; sticky header with cart badge, footer (UI-4)
- [X] T061 Menu: welcome banner, category chips, responsive dish-card grid 1/2/3 columns, sold-out card style (UI-5, UI-6); category placeholder illustrations and `DishPhotos` for real photos (UI-11)
- [X] T062 Background cart actions: `CartActionResponse`, JSON handlers in CartController (header `X-Requested-With: fetch`), src/main/resources/static/js/cart.js; no `#anchor` redirects (UI-7, UI-9)
- [X] T063 Cart page: stepper, summary card, fade-out on remove, empty state (UI-8)
- [X] T064 Tests: CartPageTest `BackgroundRequests` (10), LookAndFeelMarkupTest (12); redirect expectations updated to `/` and `/cart`; AccessibilityMarkupTest ignores media-query conditions
- [X] T065 Visual check at 375 px and 1280 px in headless Chrome (all checks pass, reduced motion included), Lighthouse accessibility 100 on `/` and `/cart`, screenshots in docs/screenshots/ (UI-12)
- [X] T066 Sample dish photos (Wikimedia Commons, free licences, 800 x 600, ≤ 150 KB) in src/main/resources/static/images/dishes/ with CREDITS.md (UI-11); replace with the kitchen's own photos before going live
- [X] T067 Gap fixes: every CSS literal replaced by a token; self-hosted display font Fraunces in static/fonts/ (+ OFL.txt, `/fonts/**` public); inputs 48 px (UI-10); title 28/40 px (UI-2); Add button full width (UI-6); "Adding…" ignores a second press, "Added ✓" lets the next press add again (UI-7); amounts never wrap; footer at the bottom of short pages
- [X] T068 Tests: DesignTokensTest (6), SelfHostedAssetsTest (5), LookAndFeelMarkupTest photo/placeholder/full-width/static-file tests, AccessibilityMarkupTest checks token values and 48 px inputs
- [X] T069 Design review of every page and state at 375 px and 1280 px (empty, error, sold out, success, loading, offline, JavaScript off, font missing, error pages) with fixes: readable "Adding…" (was 1.04:1); refusal message under the Add button and `.dish-grid` `align-items: start` so no card moves; cart error under its box with red border, `aria-invalid` and focus (UI-10); label above the quantity box; saving state on cart lines; `.alert` in `--fb-danger`; pressed and disabled styles for links; sold-out bar so cards line up; empty menu and error pages with picture and pill button (`id="main"` for the skip link); prices bold (UI-2). Tests: PageStatesTest (8), ErrorPageTest +1; screenshots in docs/screenshots/
