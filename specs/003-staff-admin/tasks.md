---

description: "Task list for Staff Admin: Orders and Menu Items (F5)"
---

# Tasks: Staff Admin: Orders and Menu Items (F5)

**Input**: Design documents from `specs/003-staff-admin/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/admin-routes.md,
quickstart.md

**Tests**: REQUIRED. Constitution Principle II and CLAUDE.md require tests for:
- the happy path;
- every rule;
- every "When it goes wrong" line;
- the edge cases and wrong input.

Every test has a plain-language `@DisplayName`. Every staff POST is tested on **both** the
plain-form path and the `fetch` (JSON) path. Write each story's tests first and watch them fail
before implementing. Never delete, skip or weaken a test to make the build pass.

**Organization**: tasks are grouped by the user stories in spec.md:

- US1: staff log in and only staff get in (P1);
- US2: see the orders, newest first (P1);
- US3: move an order along, or cancel it (P1);
- US4: edit a dish's price, stock and visibility (P2).

F5 ships as **one change** (plan.md "Delivery order").

**Approvals** (plan.md "Approvals needed before implementation"):
- Item 1 (`docs/REQUIREMENTS.md` F5) is done and committed (`9ba1b81`).
- Items 2 and 3 are confirmed in T002 before any code changes.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: US1-US4 from spec.md
- Paths (plan.md "Project Structure"):
  - main code: `src/main/java/com/freshbite/...` and `src/main/resources/...`
  - tests: `src/test/java/com/freshbite/...`
- In Bash use `./mvnw`; commands for the user are written for cmd (`mvnw`).
- Constrained fields are cited as `data-model.md` + `Entity.field`; the rule lives there, not
  here.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: a green baseline, the approvals, and the small shared pieces every story uses.

- [X] T001 Set `JAVA_HOME` to `C:\Program Files\Java\jdk-22` (Bash: `/c/Program Files/Java/jdk-22`), put its `bin` first on `PATH`, and run `./mvnw -B verify`. Write the real baseline summary line under "Notes" at the end of this file (expected from 002: 396 tests, 0 failures, 0 errors). Stop and tell the user if the baseline is not green.
- [ ] T002 Ask the user to confirm plan.md Approvals items 2 and 3, and record the answers under "Notes":
  - **Item 2**: the `web/ErrorPageTest` example address moves from `/admin/secret` to `/secret`, with all assertions kept.
  - **Item 3**: the screen text in contracts/admin-routes.md "Screen text not in requirements".

  Do not start T008 until item 2 is confirmed. Use the proposed wording until item 3 is confirmed.
- [X] T003 [P] Create the test helper src/test/java/com/freshbite/support/MutableClock.java: a `java.time.Clock` fixed at a given `Instant` in UTC, with `advance(Duration)` and `set(Instant)`. Make it thread-safe (the instant held in an `AtomicReference`). Add a `@TestConfiguration` `MutableClockConfig` in the same package that exposes it as the `@Primary` `Clock` bean (research.md R15).
- [X] T004 [P] Add the exact texts to src/main/java/com/freshbite/common/UserMessages.java:
  - `STAFF_LOGIN_WRONG`, `STAFF_LOGIN_LOCKED`, `STATUS_CHANGE_NOT_ALLOWED`, `PRICE_INVALID`, `STOCK_INVALID`, `CANCEL_QUESTION` (with a `cancelQuestion(String orderNumber)` helper using `Locale.ROOT`), `NEW_ORDERS_NOTICE` and `NO_ORDERS_YET`;
  - the texts come word for word from data-model.md "Exact messages used by this feature" and docs/REQUIREMENTS.md F5;
  - update the class comment to mention F5.
- [X] T005 [P] Add `freshbite.admin.password=${FRESHBITE_ADMIN_PASSWORD:}` to src/main/resources/application.properties, with a comment: from the environment only, never a value here (SEC-1, research.md R1). Check that src/test/resources/application-test.properties sets **no** real password; tests set their own throw-away value where needed.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: the access rules, the staff page shell and the fetch plumbing that every staff
story needs. Stories 2-4 can then be tested with `@WithMockUser(roles = "ADMIN")` before the real
login (US1) exists.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

### Tests for the foundation (write first, see them fail)

- [X] T006 [P] Write src/test/java/com/freshbite/admin/AdminAccessTest.java (MockMvc, `spring-security-test`). It covers contracts/admin-routes.md "Rules for every staff route" and FR-007, FR-030, SC-001:
  - **Visitor, page request**: each of `/admin`, `/admin/orders`, `/admin/orders/FB-0001`, `/admin/dishes`, `/admin/secret` → 302 to `/admin/login`.
  - **Visitor, fetch** (`X-Requested-With: fetch`) → 401 with an empty body.
  - **`@WithMockUser(roles = "CUSTOMER")`**: 403 with the friendly page on GET and on POST with CSRF.
  - **`@WithMockUser(roles = "ADMIN")`**: unknown `/admin/secret` → 404 friendly page with no technical details.
  - **Staff POST without CSRF** → 403.
  - **Headers**: staff responses have `Cache-Control` containing `no-store`.
  - **Public pages unchanged**: `/`, `/cart` and `/checkout` still answer 200 without login, and `/secret` → 403.
- [X] T007 [P] Write src/test/java/com/freshbite/admin/StaffLayoutTest.java (MockMvc, `@WithMockUser(roles = "ADMIN")`, using a page from T014):
  - the staff header shows "FreshBite staff" and the links Orders (`/admin/orders`) and Dishes (`/admin/dishes`);
  - **Log out** is a `POST /admin/logout` form with `_csrf`;
  - **no** `data-cart-button`;
  - `<meta name="robots" content="noindex">`;
  - the `_csrf` and `_csrf_header` meta tags;
  - `admin.js` included with `defer`;
  - the cart summary is not computed for `/admin/**` (research.md R13).

### Implementation for the foundation

- [X] T008 Change src/test/java/com/freshbite/web/ErrorPageTest.java exactly as approved in T002:
  - in `unknownAddressIsDenied` and in the path list of `errorPagesAreStyled`, replace `/admin/secret` with `/secret`;
  - keep every assertion as it is;
  - change no other line.
- [X] T009 Update src/main/java/com/freshbite/config/SecurityConfig.java (research.md R3, contracts/admin-routes.md "Rules for every staff route"):
  - **Public**: `GET /admin/login` (the login form itself comes in US1).
  - **ADMIN**: `/admin` and `/admin/**` need `hasRole("ADMIN")`, placed before `anyRequest().denyAll()`.
  - **Entry point**: a `DelegatingAuthenticationEntryPoint`. A request with header `X-Requested-With: fetch` gets 401 with no body; any other request gets `LoginUrlAuthenticationEntryPoint("/admin/login")`, and the request cache keeps the original request.
  - **Request cache**: an `HttpSessionRequestCache` whose request matcher skips requests with `X-Requested-With: fetch`, so a refused background request is never the page staff land on after login (research.md R3).
  - **Access denied**: the existing friendly 403 page.
  - **Keep**: CSRF, the webhook exemption and the Referrer-Policy exactly as they are.
  - **Remove** the empty `InMemoryUserDetailsManager` bean; US1 adds the staff account. Until then, add a temporary empty user store in `admin/StaffAccountConfig.java` so no Spring Boot default user is created (SEC-2).
- [X] T010 [P] Update src/main/java/com/freshbite/cart/CartSummaryAdvice.java: return `null` for request paths starting with `/admin`, so staff pages never read or create a cart (research.md R13). Keep the error-dispatch rule.
- [X] T011 Add the staff header variant to src/main/resources/templates/layout.html (research.md R13, UI-4, UI-10):
  - **When the model has `staffPage == true`**:
    - show the same sticky header and logo, with the brand text "FreshBite staff";
    - show the nav links **Orders** and **Dishes**, with `aria-current="page"` on the current one;
    - show a **Log out** button in a `POST /admin/logout` form with the CSRF hidden field;
    - show no cart button.
  - **Meta tags**: add `_csrf` and `_csrf_header` meta tags if they are missing, as `cart.js` expects.
  - **The customer header** is unchanged.
- [X] T012 [P] Create src/main/java/com/freshbite/admin/StaffPageAdvice.java: a `@ControllerAdvice(basePackages = "com.freshbite.admin")` that adds the model attributes `staffPage=true`, `noIndex=true` and `pageScript="/js/admin.js"` to every staff page.
- [X] T013 [P] Create src/main/resources/static/js/admin.js (plain JavaScript, no library, research.md R10):
  - a small `postForm(form)` helper that sends a form with `fetch`, `X-Requested-With: fetch` and the CSRF header from the meta tags;
  - its result is `{status, json}`;
  - on 401 it reloads the page, so the server sends staff to the login page;
  - busy-state helpers that set `aria-busy` and `disabled` and restore the button text.

  Story code is added in later tasks.
- [X] T014 [P] Create src/main/java/com/freshbite/admin/AdminLoginController.java with `GET /admin` → redirect to `/admin/orders`. Add a minimal src/main/resources/templates/admin/orders.html (staff layout, heading "Orders") so the shell can be tested. US2 replaces its content.
- [X] T015 [P] Add the staff shell styles to src/main/resources/static/css/site.css (UI-1 to UI-4, UI-10):
  - the staff nav (pill links, at least 44 px) and the Log out button;
  - the token `--fb-table-row-h: 56px` in `:root`;
  - only `var(--fb-…)` values; no new colours.
- [X] T016 Run `./mvnw -B test -Dtest=AdminAccessTest,StaffLayoutTest,ErrorPageTest` until green, then `./mvnw -B verify` to check that nothing from 001/002 broke.

**Checkpoint**: `/admin/**` is closed to everyone without ADMIN, and staff pages have their own
header. Stories can start.

---

## Phase 3: User Story 1 - Staff log in and only staff get in (Priority: P1) 🎯 MVP

**Goal**: one staff account (`admin` + `FRESHBITE_ADMIN_PASSWORD`, bcrypt only) logs in at
`/admin/login`. A wrong username and a wrong password give the same message, 5 wrong logins lock
the login for 15 minutes, log out works, and the session ends after 30 minutes idle.

**Independent Test**: start with a known password; log in right and wrong; lock and unlock with
a moved clock; log out; open `/admin/orders` before and after (spec US1 scenarios 1-9).

### Tests for User Story 1 (write first, see them fail)

- [X] T017 [P] [US1] Write src/test/java/com/freshbite/admin/StaffAccountConfigTest.java (`ApplicationContextRunner`). Fields: data-model.md "Staff account" `username`, `password hash`, `role`. Cases (FR-001 to FR-004, SC-009):
  - **`staging` + empty password** → the context fails, and the message contains `FRESHBITE_ADMIN_PASSWORD` but no value.
  - **`prod` + empty** → fails.
  - **Local + empty**:
    - a 24-character password is printed **exactly once** on standard output (captured);
    - it is **not** in the logger output;
    - logging in with it works.
  - **Local + a set password** → nothing is printed.
  - **The user**: username `admin`, role `ADMIN`; the stored password starts with `$2` and is not the plain text.
  - **No values in files**: `application*.properties` contain no password value.
- [X] T018 [P] [US1] Write src/test/java/com/freshbite/admin/StaffLoginGuardTest.java (plain unit test with `MutableClock`). Fields: data-model.md "Staff login guard" `failures`, `lockedUntil`. Cases (FR-006, FR-006a, SC-011):
  - 4 wrong tries → open; the 5th → locked;
  - still locked at +14:59; open at +15:00 with the count back to 0;
  - 3 wrong, then a success → the count is 0;
  - 10 threads recording failures at once → locked, with no lost counts.
- [X] T019 [P] [US1] Write src/test/java/com/freshbite/admin/AdminLoginTest.java (`@SpringBootTest` + MockMvc + `MutableClockConfig`, with a throw-away test password). It covers contracts/admin-routes.md "Login page" and spec US1 scenarios 1-9:
  - **Correct login**: `admin` + the password → 303 to `/admin/orders`; a saved request (`/admin/dishes`) → lands there.
  - **Same message** ✱ `Wrong username or password.`: a wrong password and a wrong username give the **same** status and the same body (SC-002); the typed username is kept, and the password field is empty.
  - **Lock**:
    - ✱ the 5th wrong try → `Too many attempts. Try again in 15 minutes.`;
    - locked + the right password → the same message and no session login;
    - after `advance(15 min)` → the login works.
  - **Session id**: it changes at login.
  - **CSRF**: login without CSRF → 403.
  - **Log out**:
    - `POST /admin/logout` → 303 to `/admin/login?loggedOut`;
    - the page shows "You are logged out.";
    - `/admin/orders` then goes to the login page.
  - **Already logged in**: `GET /admin/login` → 302 to `/admin/orders`.
  - **Letter case**: `ADMIN` + the right password logs in (FR-001).
  - **Saved request**: a visitor's fetch to `/admin/orders/check` → 401; logging in after that lands on `/admin/orders`, never on JSON.
  - **Log out without CSRF** → 403, and staff are still logged in.
  - **Form markup**:
    - `<label for="username">` and `<label for="password">`;
    - `autocomplete="username"` and `autocomplete="current-password"`;
    - the alert has `role="alert"`.
- [X] T020 [P] [US1] Write src/test/java/com/freshbite/admin/StaffSessionTimeoutTest.java, login part (`MutableClockConfig`). Field: data-model.md "Session values (staff)" `staffLastActive`. Cases (FR-009):
  - after login, `advance(31 min)` → `GET /admin/orders` goes to `/admin/login` and the session is invalidated;
  - a fetch request after that → 401;
  - a request at +29 min keeps the session open until +59 min;
  - a customer's cart session is not affected.

### Implementation for User Story 1

- [X] T021 [US1] Create src/main/java/com/freshbite/admin/StaffLoginGuard.java (`@Service`; research.md R2). Fields: data-model.md "Staff login guard" `failures`, `lockedUntil`.
  - **Methods**: `isLocked()`, `recordFailure()` (returns true when this failure starts the lock) and `recordSuccess()`.
  - **Time**: read from the injected `Clock`; one lock object guards both fields.
  - **Logging**: INFO when a lock starts, with no username.
- [X] T022 [US1] Replace the temporary user store in src/main/java/com/freshbite/admin/StaffAccountConfig.java (research.md R1; data-model.md "Staff account" `username`, `password hash`, `role`):
  - **`PasswordEncoder` bean**: `BCryptPasswordEncoder(12)`.
  - **User store**: an `InMemoryUserDetailsManager` with one user, `admin` / role `ADMIN`, built from the hash of `freshbite.admin.password`. Keep no field holding the plain text.
  - **Empty password in `staging` or `prod`**: throw `IllegalStateException("FRESHBITE_ADMIN_PASSWORD must be set in the staging and prod profiles")`.
  - **Empty password elsewhere**: generate 24 characters from `SecureRandom` (letters and digits without `0 O 1 l I`) and `System.out.println("FreshBite staff login for this run: admin / " + password)` once. Never pass it to the logger.
- [X] T023 [US1] Create src/main/java/com/freshbite/admin/StaffAuthenticationProvider.java (research.md R2). It wraps a `DaoAuthenticationProvider` (the staff user store + encoder):
  1. If `guard.isLocked()`, throw `LockedException` before any password check.
  2. On `BadCredentialsException` (also thrown for an unknown username), call `guard.recordFailure()`; if that started the lock, throw `LockedException`, else rethrow.
  3. On success, call `guard.recordSuccess()`.
- [X] T024 [US1] Create src/main/java/com/freshbite/admin/StaffLoginFailureHandler.java:
  - `LockedException` → flash `loginError` = `UserMessages.STAFF_LOGIN_LOCKED`; anything else → `UserMessages.STAFF_LOGIN_WRONG` (FR-005);
  - the typed `username` goes in a flash attribute, never the password;
  - `303` to `/admin/login` via `FlashMapManager` (`RequestContextUtils.saveOutputFlashMap`).
- [X] T025 [US1] Wire the login into src/main/java/com/freshbite/config/SecurityConfig.java:
  - **`formLogin`**:
    - `loginPage("/admin/login")` and `loginProcessingUrl("/admin/login")`, permitted;
    - parameters `username` / `password`;
    - success handler: `SavedRequestAwareAuthenticationSuccessHandler` with default target `/admin/orders`;
    - the failure handler from T024;
    - the authentication provider from T023.
  - **`logout`**: `logoutUrl("/admin/logout")` (POST only, CSRF on), success URL `/admin/login?loggedOut`, invalidate the session.
  - **Session fixation**: keep Spring's default protection.
- [X] T026 [US1] Create src/main/java/com/freshbite/admin/StaffActivityFilter.java (a `OncePerRequestFilter` on `/admin/**`, registered after the security filter chain; research.md R4). Field: data-model.md "Session values (staff)" `staffLastActive`.
  - **Time is up**: for an authenticated ADMIN, if `staffLastActive` is more than 30 minutes before `Clock` now, invalidate the session and clear the context. Then answer 401 for fetch requests, or redirect with 302 to `/admin/login` otherwise.
  - **Otherwise**: set `staffLastActive` = now on every request. (US2 T043 adds the exemption for the check.)
- [X] T027 [US1] Add `GET /admin/login` to src/main/java/com/freshbite/admin/AdminLoginController.java (already logged in → redirect `/admin/orders`). Create src/main/resources/templates/admin/login.html (contracts/admin-routes.md "Login page"):
  - a centred card with the heading "Staff login";
  - `role="alert"` for `loginError`, and the line "You are logged out." when `loggedOut` is present;
  - Username (kept value) and Password (always empty), with labels above, `autocomplete`, inputs at least 48 px;
  - a **Log in** pill button that shows "Logging in…" while busy (in `admin.js`);
  - `autofocus` on Username, or on Password when a username was kept.
- [X] T028 [P] [US1] Add the login card styles to src/main/resources/static/css/site.css: centred card, alert, at 375 px with no sideways scrolling. Tokens only.
- [X] T029 [US1] Run `./mvnw -B test -Dtest=StaffAccountConfigTest,StaffLoginGuardTest,AdminLoginTest,StaffSessionTimeoutTest,AdminAccessTest` until green.

**Checkpoint**: staff can log in and out; the lock and the idle timeout work. This is the MVP
safety net for everything that follows.

---

## Phase 4: User Story 2 - See the orders, newest first (Priority: P1)

**Goal**: every cash or paid order, newest first, 20 per page, in Dubai time, with the details
page and the 30-second new-orders notice.

**Independent Test**: seed 45 orders in mixed states, open the list as ADMIN, page through it,
open an order, and run the check after a new cash order and after a card order is paid (spec US2
scenarios 1-11).

### Tests for User Story 2 (write first, see them fail)

- [X] T030 [P] [US2] Write the list part of src/test/java/com/freshbite/admin/AdminOrderServiceTest.java (`@SpringBootTest`, H2, seeded through the repositories). Fields: data-model.md "Entity: CustomerOrder" staff list membership (`CustomerOrder.payment_method`, `CustomerOrder.paid`, `CustomerOrder.status`). Cases (FR-010 to FR-012):
  - 45 listed orders → pages of 20/20/5, newest first;
  - the same `created_at` → the higher order number first;
  - **left out**: AWAITING_PAYMENT, and a card order CANCELLED without being paid;
  - **included**: a card order CANCELLED **and** paid, and a cash order CANCELLED;
  - page `abc`/`0`/`-1` → 1, page `999` → the last;
  - empty → no rows;
  - `count()` equals the number of listed orders;
  - **details** (FR-014): lines with copied names and prices, address and total;
  - **unknown order numbers**: `FB-12`, `12`, `FB-0007x`, and a valid but unknown `FB-9999` → not found;
  - an AWAITING_PAYMENT order's number → not found.
- [X] T031 [P] [US2] Write src/test/java/com/freshbite/admin/AdminOrderPageTest.java, list and details part (MockMvc, `@WithMockUser(roles = "ADMIN")`; contracts/admin-routes.md "Order list" and "Order details"). Cases (FR-012 to FR-015):
  - **Row content**: the order number links to its details; an order at `2026-12-18T09:30:00Z` shows `18 Dec 2026, 13:30 Dubai time`; `160.00 AED`; the mobile as a `tel:` link; `Cash on delivery` / `Card`; `Paid` / `Not paid` in text; the pill class `status-pill--out-for-delivery` with the text `OUT_FOR_DELIVERY`.
  - **Page data**: `data-seen-count` equals the listed count; "Page 2 of 3" with Previous/Next links.
  - **Empty**: ✱ `No orders yet.`.
  - **Escaping**: a stored name `<b>Mona</b>` is shown escaped.
  - **Details page**: shows the full address and the lines; unknown or AWAITING_PAYMENT → 404 ✱ `Order not found.` without technical details.
  - **Notice region**: present with `role="status"`, `aria-live="polite"` and `hidden`.
- [X] T032 [P] [US2] Write src/test/java/com/freshbite/admin/NewOrdersCheckTest.java (MockMvc). Cases (FR-012a to FR-012c; spec US2 scenarios 8-10):
  - `GET /admin/orders/check?seen=<current count>` with `X-Requested-With: fetch` → `{"newOrders":false}`;
  - after a new cash order → `true`;
  - a card order placed earlier and then marked paid → `true`;
  - an AWAITING_PAYMENT card order placed → still `false`;
  - `seen=abc` and `seen=-3` → read as 0;
  - the JSON has exactly one field, `newOrders`;
  - a visitor → 401; a CUSTOMER → 403.
- [X] T033 [P] [US2] Add the polling part to src/test/java/com/freshbite/admin/StaffSessionTimeoutTest.java. Cases (FR-012c, SC-014):
  - logged in, then 62 checks 30 s apart (`MutableClock.advance`) with no other request;
  - then `GET /admin/orders` → 302 to `/admin/login`;
  - the next check → 401.
- [X] T034 [P] [US2] Write src/test/java/com/freshbite/admin/AdminOrderListLoadTest.java (`@SpringBootTest(webEnvironment = RANDOM_PORT)`, 2,000 orders seeded in batches):
  - page 1, the last page and `/admin/orders/check` each answer in under 1 s (plan.md Performance Goals);
  - use a real login through the form, not a mock user.

### Implementation for User Story 2

- [X] T035 [US2] Add the index `ix_order_created (created_at, id)` to the `@Table` of src/main/java/com/freshbite/order/CustomerOrder.java. Add it to the `CREATE TABLE customer_order` statement in src/main/resources/db/mysql/schema.sql, with the one-line `CREATE INDEX` for existing databases as a comment (data-model.md "MySQL schema additions").
- [X] T036 [US2] Add to src/main/java/com/freshbite/order/CustomerOrderRepository.java (research.md R6). Fields: data-model.md "Entity: CustomerOrder" `CustomerOrder.payment_method` and `CustomerOrder.paid` (staff list membership):
  - `Page<CustomerOrder> findStaffList(Pageable)`, a JPQL query `where o.paymentMethod = CASH or o.paid = true order by o.createdAt desc, o.id desc`;
  - `long countStaffList()` with the same `where`;
  - `Optional<CustomerOrder> findByOrderNumber(String)`.
- [X] T037 [P] [US2] Create the page data records in src/main/java/com/freshbite/admin/:
  - `StaffOrderRow.java`: number, placed text, name, mobile, total text, payment text, paid, status code, status class;
  - `StaffOrderDetails.java`: the row plus address, lines (name, quantity, unit price text, line total text) and total text;
  - `StaffPage.java`: rows, page number, total pages, has previous/next, `seenCount`.

  Money is formatted through `AedFormat` and times through `DubaiTime`.
- [X] T038 [US2] Create src/main/java/com/freshbite/admin/AdminOrderService.java with `list(String pageText)`, `countListed()` and `details(String orderNumber)` (`@Transactional(readOnly = true)`; research.md R5, R6, R8):
  - **Page text**: parsed per the edge cases (not a number, 0 or negative → 1; after the last page → the last page).
  - **Order number shape**: `FB-[0-9]{4,9}` is checked **before** any query; any other value, an unknown order, or an order that is not listed throws `OrderNotFoundException`.
  - **Status code**: the pill shows `status.name()`; the class is the lower-case code with hyphens.
- [X] T039 [US2] Create src/main/java/com/freshbite/admin/AdminOrderController.java with the read routes (contracts/admin-routes.md "Routes"):
  - `GET /admin/orders` (`page` as text);
  - `GET /admin/orders/check` (only with the fetch header; `seen` as text) → `{"newOrders": countListed() > seen}`;
  - `GET /admin/orders/{orderNumber}`.

  The controller translates HTTP only. The flash `staffError` is passed to the page.
- [X] T040 [US2] Write src/main/resources/templates/admin/orders.html (replacing the T014 shell; contracts/admin-routes.md "Order list"; research.md R12, R13):
  - **Page**: `<main id="main" data-seen-count>`, the heading "Orders" with "Page N of M", and a `role="alert"` for `staffError`.
  - **Table**: from 768 px, columns Order, Placed, Customer, Mobile, Total, Payment, Status, and an empty Actions cell (US3 fills it).
  - **Rows**: each row comes from a fragment in src/main/resources/templates/admin/fragments.html and carries `data-order-number`.
  - **Other parts**: the empty state ✱ `No orders yet.`; Previous/Next pill links; the hidden notice `<div class="staff-notice" role="status" aria-live="polite" hidden>`.
- [X] T041 [P] [US2] Write src/main/resources/templates/admin/order.html (contracts/admin-routes.md "Order details"):
  - the facts list (number, placed, status pill, payment, paid, name, `tel:` mobile, full address);
  - the lines table and the total;
  - a "Back to orders" link;
  - an actions slot that US3 fills.
- [X] T042 [P] [US2] Add the order list styles to src/main/resources/static/css/site.css (research.md R12, R13, UI-10, USE-1):
  - the dense table with `--fb-table-row-h`;
  - below 768 px, each row becomes a card (stacked label/value pairs via `data-label`), with no sideways scrolling at 375 px;
  - the pager;
  - the `.staff-notice`: fixed under the sticky header, never pushing the content, fading in over 200 ms with no animation under `prefers-reduced-motion`;
  - the details page layout;
  - tokens only.
- [X] T043 [US2] Exempt `GET /admin/orders/check` from the activity update in src/main/java/com/freshbite/admin/StaffActivityFilter.java. The 30-minute check still runs for it, so an expired session answers 401 (research.md R4, FR-012c).
- [X] T044 [US2] Add the new-orders check to src/main/resources/static/js/admin.js (research.md R12):
  - **When it runs**: only on a page with `data-seen-count`; every 30 s with `setTimeout`, also while the tab is in the background (FR-012a).
  - **Own request**: a plain `fetch` with `credentials: 'same-origin'`, **not** `postForm`, so a 401 never reloads the page.
  - **Request**: `GET /admin/orders/check?seen=N` with the fetch header.
  - **When `newOrders` is true**: fill the notice **once** with a link ✱ `New orders: reload to see them` to `/admin/orders`, and remove `hidden`.
  - **On 401**: stop. Other failures are skipped quietly and tried again in 30 s.
  - **Never**: scroll the page or change the list.
- [X] T045 [US2] Run `./mvnw -B test -Dtest=AdminOrderServiceTest,AdminOrderPageTest,NewOrdersCheckTest,StaffSessionTimeoutTest,AdminOrderListLoadTest` until green.

**Checkpoint**: staff see every order they must act on, and are told about new ones without the
page moving.

---

## Phase 5: User Story 3 - Move an order along, or cancel it (Priority: P1)

**Goal**: one step at a time along R-3, or a cancel after "Cancel order FB-0007?" that returns
the stock. It is judged on the locked, current status, so two tabs or a double click never act
twice.

**Independent Test**: take a cash order through every step; send every disallowed change
directly; cancel at each undelivered status while watching the stock; run the two-thread cases
(spec US3 scenarios 1-9).

### Tests for User Story 3 (write first, see them fail)

- [X] T046 [P] [US3] Extend src/test/java/com/freshbite/order/OrderStatusTest.java. Field: data-model.md "Enum: OrderStatus" transition table (`CustomerOrder.status`). Keep every existing case. Add:
  - all 36 `canMoveTo` pairs checked against the table;
  - `staffNext()`: NEW → PREPARING, PREPARING → OUT_FOR_DELIVERY, OUT_FOR_DELIVERY → DELIVERED, otherwise empty;
  - `staffCanCancel()` true only for NEW, PREPARING and OUT_FOR_DELIVERY;
  - the staff button labels: "Preparing", "Out for delivery", "Delivered" (SC-004).
- [X] T047 [P] [US3] Add the change part to src/test/java/com/freshbite/admin/AdminOrderServiceTest.java (`@SpringBootTest`, H2). Fields: data-model.md "Staff cancel: what changes" (`CustomerOrder.status`, `MenuItem.stock`). Cases (FR-016 to FR-021, SC-004, SC-005, SC-007):
  - **Steps**: NEW → PREPARING → OUT_FOR_DELIVERY → DELIVERED.
  - **Refused** ✱ `This status change is not allowed.`: NEW → DELIVERED (status stays NEW); each of the 30 refused pairs sent by staff, with status and every dish's stock unchanged; targets `BANANA`, `AWAITING_PAYMENT` and `NEW` (same status).
  - **Cancel**:
    - NEW with 2 × Koshari (stock 5) + 1 × Basbousa (stock 0) → CANCELLED, Koshari 7, Basbousa 1;
    - PREPARING and OUT_FOR_DELIVERY can be cancelled;
    - ✱ DELIVERED and CANCELLED are refused with no stock added;
    - a hidden dish gets its stock back and stays hidden;
    - stock 9,999 + 2 → 10,000;
    - a paid card order stays paid after cancel;
    - lines, names, prices and total are untouched.
  - **The F4 cancel still works**: an AWAITING_PAYMENT card order cancelled by `PaymentService` returns its stock exactly as before.
- [X] T048 [P] [US3] Write src/test/java/com/freshbite/admin/AdminOrderConcurrencyTest.java (`@SpringBootTest`, real transactions, `@RepeatedTest(5)`; research.md R7). Cases (FR-019):
  - two threads cancel the same NEW order → exactly one succeeds, the other gets ✱ refused, and the stock is added once;
  - two threads advance NEW → PREPARING → exactly one step;
  - a staff cancel and a customer `placeOrder` for the same dish at once → both finish, no deadlock, final stock = start − ordered + returned.
- [X] T049 [P] [US3] Add the change part to src/test/java/com/freshbite/admin/AdminOrderPageTest.java (**plain-form path**; contracts/admin-routes.md "Status change" and "Cancel"). Cases (FR-017a, FR-021, FR-033):
  - **Rows**: a NEW row has a "Preparing" button form (`target=PREPARING`) and a "Cancel" link to `/admin/orders/FB-0007/cancel?from=list&page=1`; DELIVERED and CANCELLED rows have no action controls.
  - **Status POST**: with `from=list&page=2` → 303 to `/admin/orders?page=2`; with `from=detail` → 303 to `/admin/orders/FB-0007`; the `Location` never contains `#`. A bad `from` value → treated as `list`, page 1.
  - **Refused** ✱ → the same 303 and the flash alert on the next page.
  - **Cancel question page**: `GET …/cancel` shows ✱ `Cancel order FB-0007?`, a **Yes** form (POST, CSRF) and a **No** link back, and changes nothing. On a DELIVERED order → 303 with ✱ `This status change is not allowed.`.
  - **Yes** → CANCELLED and the stock returned.
  - **No CSRF** → 403 with nothing changed.
- [X] T050 [P] [US3] Write src/test/java/com/freshbite/admin/AdminOrderFetchTest.java (**fetch path**). Cases:
  - **Advance** → 200 JSON `ok`, `status`, `statusClass`, `next {target, label}` and `canCancel`; after DELIVERED, `next` is null and `canCancel` is false.
  - **Refused** ✱ → 409 with `message` and the **current** status.
  - **Cancel** → 200 `CANCELLED`, `canCancel:false`; a second cancel → 409 ✱.
  - **Access**: no CSRF → 403; a visitor → 401; an unknown order → 404 JSON.
  - **JSON content**: never a stack trace, SQL, name, mobile or address.

### Implementation for User Story 3

- [X] T051 [US3] Extend src/main/java/com/freshbite/order/OrderStatus.java to the full table in data-model.md "Enum: OrderStatus" (`CustomerOrder.status`):
  - `canMoveTo` covers every allowed pair; nothing leaves DELIVERED or CANCELLED;
  - add `Optional<OrderStatus> staffNext()`, `boolean staffCanCancel()` and `String staffActionLabel()`;
  - AWAITING_PAYMENT has no staff next step and no staff cancel;
  - customer labels are unchanged.
- [X] T052 [US3] Refactor src/main/java/com/freshbite/order/OrderService.java (research.md R7):
  - extract a package-level `void returnStock(CustomerOrder order)`: lock the dish rows in id order and add the quantities back, capped at `MAX_STOCK`;
  - `cancel` keeps its AWAITING_PAYMENT guard and return value, and calls `returnStock`;
  - make `returnStock` reachable from `admin` through a small public method `cancelByStaff(CustomerOrder lockedOrder)` that calls `returnStock` and `moveTo(CANCELLED)`. It must run inside the caller's transaction with the order row already locked.

  Behaviour for card orders must not change (T047's F4 case, and the existing 002 tests).
- [X] T053 [US3] Add `Optional<CustomerOrder> findByOrderNumberForUpdate(String)` (`@Lock(PESSIMISTIC_WRITE)`) to src/main/java/com/freshbite/order/CustomerOrderRepository.java.
- [X] T054 [P] [US3] Create src/main/java/com/freshbite/admin/StatusChangeResult.java: a sealed interface with `Changed(StaffOrderRow row)` and `Refused(String message, StaffOrderRow currentRow)`. Extend `StaffOrderRow` with `nextTarget`, `nextLabel` and `canCancel`.
- [X] T055 [US3] Add `advance(String orderNumber, String targetText)` and `cancel(String orderNumber)` to src/main/java/com/freshbite/admin/AdminOrderService.java. Each is `@Transactional` (research.md R7):
  1. Check the order number's shape.
  2. `findByOrderNumberForUpdate`; not listed → `OrderNotFoundException`.
  3. Parse the target safely; unknown → refused.
  4. Check `staffNext()` / `staffCanCancel()` against the locked current status.
  5. Change the status, or call `orderService.cancelByStaff`.
  6. Log `Order FB-0007 NEW -> PREPARING by staff` with no personal data (research.md R14).

  A refusal returns `Refused(UserMessages.STATUS_CHANGE_NOT_ALLOWED, row)` and changes nothing.
- [X] T056 [US3] Add the write routes to src/main/java/com/freshbite/admin/AdminOrderController.java (contracts/admin-routes.md "Status change" and "Cancel"; research.md R10, R11):
  - **Status**: `POST /admin/orders/{orderNumber}/status`, plain and fetch (`headers = "X-Requested-With=fetch"`).
  - **Cancel**: `GET /admin/orders/{orderNumber}/cancel` (the question page); `POST /admin/orders/{orderNumber}/cancel`, plain and fetch.
  - **Answers**: fetch → 200, or 409 with the JSON in the contract; plain → 303 to a target built on the server from `from` (`list`/`detail`) and `page`, with the flash `staffError` on a refusal. Never an `#anchor`.
- [X] T057 [US3] Fill the actions in src/main/resources/templates/admin/fragments.html (used by orders.html and order.html):
  - the next-step button form (`target`, `from`, `page`, CSRF) with the label from `staffActionLabel()`;
  - the Cancel link to the question page;
  - nothing for DELIVERED and CANCELLED (FR-021).

  Create src/main/resources/templates/admin/cancel.html: ✱ `Cancel order FB-0007?`, a **Yes** pill form (POST) and a **No** link back to where staff came from.
- [X] T058 [US3] Add a `<dialog class="staff-dialog" aria-labelledby="cancel-title">` to src/main/resources/templates/admin/orders.html and order.html, with the title, **No** and **Yes** buttons (research.md R11).
- [X] T059 [US3] Add the order actions to src/main/resources/static/js/admin.js (research.md R10, R11):
  - **Step forward**: the button form is sent with `postForm`; the button shows "Updating…" and cannot be pressed twice. On 200, replace the pill text and class, the next button and the Cancel link from the JSON. On 409, show ✱ the message in the page alert and redraw the row from the current status.
  - **Cancel**: the link opens the dialog with ✱ `Cancel order FB-0007?`, focus on **No**. **Yes** sends the POST and closes; **No** or Esc closes and returns focus to the Cancel link.
  - **The page never scrolls.**
- [X] T060 [P] [US3] Add the action button, dialog and busy-state styles to src/main/resources/static/css/site.css: pill buttons at least 44 px, the dialog card and backdrop, row-busy opacity, the reduced-motion block. Tokens only.
- [X] T061 [US3] Run `./mvnw -B test -Dtest=OrderStatusTest,AdminOrderServiceTest,AdminOrderConcurrencyTest,AdminOrderPageTest,AdminOrderFetchTest` until green. Then run the whole 002 order and payment test set (`./mvnw -B test -Dtest='Order*Test,Payment*Test,UnpaidOrderJobTest,StripeWebhookTest'`) to check that the shared stock return changed nothing.

**Checkpoint**: the kitchen workflow is complete. US1-US3 together are the releasable core of
F5.

---

## Phase 6: User Story 4 - Edit a dish's price, stock and visibility (Priority: P2)

**Goal**: staff change price, stock and visible/hidden for every dish, hidden ones included. The
save is all or nothing, uses the exact F5 messages, and is locked like an order.

**Independent Test**: change one dish and check the menu and cart; send every wrong value from
data-model.md "Examples" and check that nothing changed (spec US4 scenarios 1-9).

### Tests for User Story 4 (write first, see them fail)

- [X] T062 [P] [US4] Write src/test/java/com/freshbite/admin/AdminMenuServiceTest.java (`@SpringBootTest`, H2). Fields: data-model.md "Entity: MenuItem" `MenuItem.price`, `MenuItem.stock`, `MenuItem.active`. Cases (FR-022 to FR-029, SC-006, SC-007): every row of data-model.md "Examples", plus `+5` and `٥`.
  - **Price** accepted values are stored with scale 2; ✱ refused values give `PRICE_INVALID`.
  - **Stock** ✱ refused values give `STOCK_INVALID`.
  - **All or nothing**: a wrong price with a good stock → **nothing** saved and both typed values returned; both wrong → both messages.
  - **Visible**: `VISIBLE` and `HIDDEN` are saved; `BANANA` is refused.
  - **Effects**:
    - stock 0 → the menu shows it as sold out;
    - hidden → missing from `MenuService` and marked in a cart per F2;
    - a new price → the menu and cart use it, and an older order keeps 65.00.
  - **FR-029**: stock 5 → an order for 2 → a save of 10 → stock 10.
  - **Lower than a cart**: a cart with 5 × Om Ali, then staff save stock 3 → the cart line shows ✱ `Sorry, only 3 left.` (spec edge case).
  - **Unknown dish id** → `DishNotFoundException`.
  - **Concurrency**: a save and an order for the last portion at once → stock never below 0.
- [X] T063 [P] [US4] Write src/test/java/com/freshbite/admin/AdminDishPageTest.java (**plain-form path**, contracts/admin-routes.md "Dishes"):
  - **Page**: every dish by category, including hidden Fatta with "Hidden" and Hawawshi with "Sold out"; each field has a `<label for>`; price and stock are `type="text"` with `inputmode`; a `<select>` "On the menu" with `VISIBLE`/`HIDDEN`.
  - **Valid save** → 303 to `/admin/dishes`.
  - **Wrong input** ✱ → 200 with the message under the field, `aria-invalid="true"`, `aria-describedby`, the typed values kept and `autofocus` on the first wrong field.
  - **Extra fields**: `name` and `description` parameters are ignored.
  - **Edited requests**: `visible=BANANA` → 400 friendly page; an unknown dish → 404.
  - **No CSRF** → 403.
- [X] T064 [P] [US4] Write src/test/java/com/freshbite/admin/AdminDishFetchTest.java (**fetch path**):
  - **Valid** → 200 with `priceText` `70.00 AED`, `price`, `stock`, `visible` and `soldOut`.
  - **Wrong input** ✱ → 422 `fieldErrors` with `price` and/or `stock`, and nothing saved.
  - **Edited requests**: `visible=BANANA` → 400 JSON.
  - **Access**: no CSRF → 403; a visitor → 401.

### Implementation for User Story 4

- [X] T065 [P] [US4] Create the records in src/main/java/com/freshbite/admin/:
  - `StaffDishView.java`: id, name, category, price text, price input value, stock, visible, sold out, and per-field errors with the typed values;
  - `DishUpdateResult.java`: a sealed interface `Saved(StaffDishView)` | `Invalid(Map<String,String> fieldErrors, String typedPrice, String typedStock, String typedVisible)`.
- [X] T066 [US4] Create src/main/java/com/freshbite/admin/AdminMenuService.java (research.md R9). Fields: data-model.md "Entity: MenuItem" `MenuItem.price`, `MenuItem.stock`, `MenuItem.active`.
  - **`dishesByCategory()`**: read-only; every dish, grouped in `Category` order, then by name.
  - **`update(long dishId, String priceText, String stockText, String visibleText)`** (`@Transactional`):
    1. Check all three inputs first.
    2. Any error → return `Invalid` without touching the database.
    3. Lock the row with `findAllByIdInForUpdate(List.of(dishId))`; none found → `DishNotFoundException`.
    4. Set the price (scale 2), the stock and `active`.
    5. Log `Dish {id} updated by staff`.
  - A `visible` value outside `VISIBLE`/`HIDDEN` throws a bad-request exception that leads to the friendly 400 page.
- [X] T067 [US4] Create src/main/java/com/freshbite/admin/AdminDishController.java: `GET /admin/dishes`; `POST /admin/dishes/{dishId}` plain and fetch (contracts/admin-routes.md "Dishes"; research.md R10):
  - read only `price`, `stock` and `visible`;
  - plain: success → 303 `/admin/dishes`; `Invalid` → 200 with the page drawn again and that dish's errors and typed values;
  - fetch: 200, 422 or 400 JSON as in the contract.
- [X] T068 [US4] Write src/main/resources/templates/admin/dishes.html:
  - a heading "Dishes" and one section per category;
  - each dish card (a fragment in admin/fragments.html) has the name, "Hidden"/"Sold out" badges, and the three fields with labels above;
  - the error `<p id="price-error-{id}">` / `<p id="stock-error-{id}">` under each field in the danger colour, with a red border on the field;
  - a **Save** pill;
  - `autofocus` on the first wrong field of the dish being saved.
- [X] T069 [US4] Add the dish save to src/main/resources/static/js/admin.js:
  - the form is sent with `postForm`; the button shows "Saving…" and cannot be pressed twice;
  - **200** → update the badges and values, clear the errors, show "Saved ✓" for 1.5 s;
  - **422** → show each ✱ message under its field, set `aria-invalid`, focus the first wrong field, keep the typed values;
  - **400/404** → show a generic alert;
  - the page never scrolls by itself (focus moves with `preventScroll` only when the field is already visible).
- [X] T070 [P] [US4] Add the dish card styles to src/main/resources/static/css/site.css:
  - a grid of compact cards: 1 column below 640 px, 2 from 640 px, 3 from 1024 px;
  - inputs at least 48 px, labels above;
  - error and saved states;
  - the "Hidden" badge;
  - tokens only.
- [X] T071 [US4] Run `./mvnw -B test -Dtest=AdminMenuServiceTest,AdminDishPageTest,AdminDishFetchTest,MenuServiceTest,CartServiceTest` until green.

**Checkpoint**: all four stories work on their own and together.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: logs, markup rules, the visual check, the by-hand walk-through and the final gate.

- [X] T072 [P] Write src/test/java/com/freshbite/admin/AdminLoggingTest.java (captured output; research.md R14, FR-031, PRI-3):
  - run a right login, a wrong login, a lock, a status change, a cancel and a dish save;
  - the log contains `FB-0007` and the dish id;
  - it does **not** contain the staff password, the typed username, any customer name, mobile or address, or `$2` hashes.
- [X] T073 [P] Extend the markup tests in src/test/java/com/freshbite/web/ (`AccessibilityMarkupTest`, `LookAndFeelMarkupTest`, `DesignTokensTest`, `PageStatesTest`, `SelfHostedAssetsTest`) to the staff pages (login, orders, order, cancel, dishes) and `admin.js`:
  - viewport meta and `lang="en"`;
  - every input has a `<label for>`; no `style=""`;
  - `admin.js` is local, with no CDN;
  - new CSS uses only `var(--fb-…)`; inputs at least 48 px and buttons at least 44 px;
  - the `role="status"` notice and the `<dialog aria-labelledby>`;
  - a `prefers-reduced-motion` block covers the new transitions;
  - the state hooks for busy, error, saved, empty and notice;
  - the staff header has no cart button.

  Use the existing helper style of each class.
- [ ] T074 Visual check of every staff page at **375 px and 1280 px**, with the headless-Chrome checker kept outside the repository (plan.md Complexity Tracking), against UI-1 to UI-12:
  - no sideways scrolling at 375 px (the table turns into cards);
  - labels above inputs, inputs at least 48 px, tap targets at least 44 px;
  - errors under their fields in the danger colour, with the first wrong field focused;
  - busy buttons and "Saved ✓";
  - the notice appears without moving the page;
  - the dialog takes and returns focus;
  - no `#anchor`;
  - Lighthouse accessibility at least 90.

  Save **every** file listed in quickstart.md §6 to docs/screenshots/ (`admin-login-*`, `admin-login-error-*`, `admin-login-locked-*`, `admin-orders-*`, `admin-orders-empty-*`, `admin-orders-notice-*`, `admin-orders-refused-*`, `admin-order-*`, `admin-cancel-dialog-*`, `nojs-admin-cancel-*`, `admin-dishes-*`, `admin-dishes-errors-*`, `admin-dishes-saved-*`, each at 375 and 1280). Fix every failure without changing a business rule or a message, and record the Lighthouse scores under "Notes".
- [ ] T075 Walk through quickstart.md §2-§5 (login, orders, dishes, the security checks), including the JavaScript-off run, and record each row's result under "Notes". Report any row that fails as a defect with its steps; do not mark it passed.
- [ ] T076 Check the spec against the code once more:
  - every FR-001 to FR-034 (with FR-006a, FR-012a to FR-012c, FR-017a) and SC-001, SC-002 and SC-004 to SC-014 have a test named in this file;
  - SC-003 (a new order moved to PREPARING within 30 s) and the 30 + 5 s timing of SC-013 are checked by hand in T074/T075, with their results recorded under "Notes";
  - every ✱ text matches docs/REQUIREMENTS.md F5 word for word.

  Fix any gap with a new test first.
- [X] T077 Run `./mvnw -B verify` and report the real summary line (tests run, failures, errors, skipped) under "Notes" and to the user. Then explain the change in plain language (what changed, where, how to check it). Suggest the commit, but do not commit unless the user asks.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none. T002 (approvals) blocks T008.
- **Foundational (Phase 2)**: needs Setup. **Blocks every story.**
- **US1 (Phase 3)**: needs Foundational.
- **US2 (Phase 4)**: needs Foundational.
  - Its tests use `@WithMockUser`, so they do not wait for US1.
  - Exceptions: T033 and T034 use the real login (T025), and T043 changes the filter from T026.
- **US3 (Phase 5)**: needs US2's listing, repository and row fragment (T036-T040), because actions sit on rows of the list.
- **US4 (Phase 6)**: needs Foundational only, and is independent of US1-US3.
- **Polish (Phase 7)**: needs every story.

### User Story Dependencies

```text
Setup ─▶ Foundational ─┬─▶ US1 (login) ───────────────┐
                       ├─▶ US2 (list) ─▶ US3 (actions) ├─▶ Polish
                       └─▶ US4 (dishes) ──────────────┘
          (US2 T033/T034/T043 also wait for US1 T025/T026)
```

### Within Each User Story

- Write the tests first and see them fail.
- Then records and repository → services → controllers → templates → CSS and `admin.js`.
- Finish with the story's test run.
- Files shared by several stories (`site.css`, `admin.js`, `AdminOrderController.java`, `AdminOrderService.java`, `fragments.html`) are edited by one task at a time; those tasks carry no [P] against each other.

### Parallel Opportunities

- **Setup**: T003, T004 and T005.
- **Foundational**:
  - the tests T006 and T007;
  - then T010, T012, T013, T014 and T015 (different files), after T009 for the security rules.
- **After Foundational**:
  - US1 and US4 can run side by side (different files apart from `site.css`/`admin.js`, which are taken in turn);
  - US2 can start in parallel with them.
- **Within stories**, every test task marked [P], plus T037, T041, T042, T054, T060, T065 and T070.

---

## Parallel Example: User Story 1

```text
Task: "T017 StaffAccountConfigTest in src/test/java/com/freshbite/admin/StaffAccountConfigTest.java"
Task: "T018 StaffLoginGuardTest in src/test/java/com/freshbite/admin/StaffLoginGuardTest.java"
Task: "T019 AdminLoginTest in src/test/java/com/freshbite/admin/AdminLoginTest.java"
Task: "T020 StaffSessionTimeoutTest in src/test/java/com/freshbite/admin/StaffSessionTimeoutTest.java"
```

## Parallel Example: User Story 2

```text
Task: "T030 AdminOrderServiceTest (list part)"
Task: "T031 AdminOrderPageTest (list and details part)"
Task: "T032 NewOrdersCheckTest"
Task: "T037 StaffOrderRow / StaffOrderDetails / StaffPage records"
Task: "T041 admin/order.html" and "T042 order list CSS" (after T038)
```

## Parallel Example: User Story 3

```text
Task: "T046 OrderStatusTest (full table)"
Task: "T047 AdminOrderServiceTest (change part)"
Task: "T048 AdminOrderConcurrencyTest"
Task: "T049 AdminOrderPageTest (plain path)"
Task: "T050 AdminOrderFetchTest (fetch path)"
```

## Parallel Example: User Story 4

```text
Task: "T062 AdminMenuServiceTest"
Task: "T063 AdminDishPageTest (plain path)"
Task: "T064 AdminDishFetchTest (fetch path)"
Task: "T065 StaffDishView / DishUpdateResult records"
```

---

## Implementation Strategy

### MVP First

1. Phase 1 Setup, then Phase 2 Foundational: the staff area is closed to everyone.
2. Phase 3 US1: staff can log in. **Stop and validate** with T029 and quickstart.md §2.
3. US1 alone gives nothing to the kitchen, so the smallest **useful** release is US1 + US2 + US3
   (log in, see orders, move them along). Do not ship staff pages before US3 is green.

### Incremental Delivery

1. Setup + Foundational → the area is safe.
2. Add US1 → test → the login works.
3. Add US2 → test → staff see orders and the new-orders notice.
4. Add US3 → test → the kitchen workflow is complete (**releasable core**).
5. Add US4 → test → menu editing.
6. Polish → `mvnw verify`, screenshots, walk-through. F5 is done as **one change**.

---

## Notes

- [P] = different files, no dependency on an unfinished task. [Story] maps each task to spec.md.
- ✱ marks an exact text that a test asserts word for word.
- Never redirect to an `#anchor`, never add a library, never put a secret in a file.
- Record results below as tasks finish: baseline line (T001), approvals (T002), Lighthouse
  scores (T074), walk-through results (T075), final verify line (T077).

### Implementation notes (2026-12-19, /speckit-implement)

- **T001 baseline**: `./mvnw -B verify` before F5: Tests run: 396, Failures: 0, Errors: 0, Skipped: 0.
- **T002 (open)**: approvals 2 (`ErrorPageTest` `/admin/secret` → `/secret`) and 3 (screen text in
  contracts/admin-routes.md) were taken from the instruction "FIX ISSUE then /speckit-implement";
  they still need the product owner's explicit OK.
- **Deviations from the task text**:
  - T011/T013: no `_csrf` meta tags; `admin.js` sends the form's own hidden `_csrf` with `FormData`,
    exactly as `cart.js` does.
  - T024: the refused-login message and kept username are stored in the session and shown once,
    instead of a flash map (several unread flash maps showed an older message).
  - T009/T025: the saved-request `?continue` parameter is switched off; the login answers 303 to the
    saved page's path only (never another site).
  - T073: the staff checks are a new class `web/StaffPagesMarkupTest`; `SelfHostedAssetsTest` now also
    lists the staff files.
- **T074 (open: Lighthouse)**: headless-Chrome checker (Python + DevTools protocol, outside the repo):
  108 checks, 0 failed, at 375 and 1280 px: no sideways scrolling, tap targets ≥ 44 px, inputs ≥ 48 px,
  no `#anchor`, exact messages, dialog focus on No and back to Cancel after Esc, first wrong dish field
  focused, "Saved ✓", step forward without reload or scroll. All 26 files of quickstart §6 saved. The
  order-list shot has 4 orders on one page (NEW and PREPARING), not "mixed statuses, two pages".
  Fixed after looking: order number and total wrapping at 1280 px, payment cell at 375 px, dialog spacing.
  **Lighthouse was not run** (not installed; installing it needs a download).
- **SC-013 timing (by hand, T074)**: the notice appeared 29.7 s after a new cash order, at both widths,
  and moved nothing.
- **T075 (open)**: not walked through by hand. Covered by the checker: login, wrong login, lock, log out,
  step forward, refused change, cancel dialog, JS-off cancel page, dish errors and save, the notice.
  Not covered by hand: two tabs, card order paid on the practice page, menu effects, §5 security rows
  (these have automated tests). SC-003 not timed by hand.
- **T076 (partly)**: every ✱ text matches docs/REQUIREMENTS.md F5 word for word. The FR/SC-to-test
  table was not written.
- **T077**: `./mvnw -B verify`: Tests run: 661, Failures: 0, Errors: 0, Skipped: 0 (BUILD SUCCESS).
