# Implementation Plan: Staff Admin: Orders and Menu Items (F5)

**Branch**: `003-staff-admin` (spec directory name; no git branch created, work is on `master`) |
**Date**: 2026-12-18 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/003-staff-admin/spec.md`

## Summary

Kitchen staff log in at `/admin/login` with one account. The username is `admin`; the password
comes from `FRESHBITE_ADMIN_PASSWORD` and is kept only as a bcrypt hash. Behind the ADMIN role
they can:

- see every cash or paid order, newest first, 20 per page, in Dubai time;
- move each order one step along R-3, or cancel it (after a Yes/No question), which returns the
  stock;
- edit each dish's price, stock and visibility.

**How it is built**:

- **Business rules** live in three new services in a new `admin` package:
  - `AdminOrderService`: list, details, step forward, cancel;
  - `AdminMenuService`: input checks and save;
  - `StaffLoginGuard`: 5 wrong logins lock the login for 15 minutes.
- **Status changes and cancels** lock the order row and check the **current** status, so two
  tabs or a double click can never move an order twice or return stock twice.
- **Cancelling** shares the stock-return code and lock order with the F4 cancel.
- **Pages** reuse the design tokens, with a staff header and dense tables that become cards
  below 768 px.
- **`admin.js`** (plain JavaScript):
  - sends status changes, cancels and dish saves with `fetch` and the CSRF token, and gets JSON
    back;
  - opens a `<dialog>` for the cancel question;
  - asks every 30 seconds whether new orders have arrived, by comparing a count.

  Every form also works as a plain post with a redirect.
- **The 30-minute staff idle timeout** is enforced by a small filter that ignores the polling
  request, so polling cannot keep a session alive.

## Technical Context

**Language/Version**: Java 21 (compiled with `--release 21`; the local JDK is 22, see the
[quickstart](quickstart.md#prerequisites)).

**Primary Dependencies**: Spring Boot 4.2 starters already in `pom.xml` (`webmvc`,
`thymeleaf`, `data-jpa`, `security`, and the test starters including
`spring-boot-starter-security-test`). bcrypt comes from Spring Security's crypto module, which
is already on the classpath. **No new library.**

**Storage**:
- H2 in memory (default profile: local runs and tests); MySQL 8.4 in the `mysql` profile
  (`ddl-auto=validate`, `${FRESHBITE_DB_PASSWORD}`).
- **No new table**: the staff account and the login lock live in memory (section 7: no staff
  table).
- One new index, `ix_order_created (created_at, id)` ([data-model.md](data-model.md)).
- `staffLastActive` is kept in the `HttpSession`.

**Testing**:
- JUnit 5, AssertJ, MockMvc with `spring-security-test` (`csrf()`, `@WithMockUser`), and
  `@SpringBootTest` with H2 for transactions and row locks.
- `ApplicationContextRunner` for the start-up guards, and a movable `MutableClock` test helper
  for the lock and the idle timeout.
- Every test has a plain-language `@DisplayName`. **Both the plain-form path and the fetch path
  are tested** for every staff POST.
- Gate: `mvnw verify`.

**Target Platform**: Linux or Windows server with JDK 21+ and embedded Tomcat. Staff use phones
(from 375 px) and kitchen laptops (1280 px).

**Project Type**: server-rendered web application (one Maven module), packaged by feature.

**Performance Goals**:
- F5 states no number. Target: each staff page answers in under 1 s with 2,000 orders in the
  database (`AdminOrderListLoadTest`).
- The new-orders check is one `COUNT` query.
- PERF-1 (menu) and PERF-2 (place order) must not get slower: the staff cancel and dish save
  hold the same row locks as briefly as checkout does.

**Constraints**:
- Exact F5 messages, plus the 3 texts agreed in Clarifications.
- No secrets in files (SEC-1); bcrypt only (SEC-2); CSRF on every form (SEC-3).
- Deny by default: ADMIN on `/admin/**`.
- No customer data in logs (PRI-3) or in the polling answer.
- 375 px with no sideways scrolling; inputs at least 48 px; tap targets at least 44 px.
- Tokens only, no inline styles; no `#anchor` redirects; `prefers-reduced-motion` respected.

**Scale/Scope**:
- One staff account, a few hundred orders a day, 9 dishes in the sample data (up to around 100).
- 3 new pages (login, order list, dishes), 1 order details page and 1 cancel question page.
- 12 routes ([contracts/admin-routes.md](contracts/admin-routes.md)).

**Unknowns**: none left. Every decision is in [research.md](research.md) (R1-R15).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Pre | Post |
|---|---|---|---|
| **I. Security and Privacy** | **Access**: deny by default stays, and `/admin/**` needs ADMIN. Visitors go to the login page, customers get 403, and fetch requests get 401 (R3). **Account**: one account; the password comes from the environment only, is hashed with bcrypt (cost 12), and is never stored, shown or logged. The local one-off password is printed to the console, not the log (R1). Start-up is refused in `staging`/`prod` without a password. **Login**: the same message for a wrong username and a wrong password, and a 5-tries/15-minutes lock (R2). **Input**: price, stock and visible are checked on the server from the raw text (R9); order numbers are checked before any query (R8). **CSRF** is on for every staff form, logout included. **Privacy**: the polling answer is a yes/no only; logs hold order numbers and dish ids only (R14); customer text is escaped; `no-store` and `noindex` on staff pages. **Errors**: friendly pages only (SEC-7). | ✅ | ✅ |
| **II. Tested Quality** | The [Test plan](#test-plan) maps every acceptance scenario, FR, edge case, F5 "When it goes wrong" line, clarification and wrong input to a named test. Both the fetch and plain-form paths are tested. Done = `mvnw verify` green, with the real summary line reported. No test is skipped or weakened; the one moved test example is listed for approval ([Approvals](#approvals-needed-before-implementation) item 2). | ✅ | ✅ |
| **III. Simplicity, fixed stack** | No new library. Rules live only in `AdminOrderService`, `AdminMenuService`, `StaffLoginGuard` and `OrderStatus`; controllers only translate HTTP. No staff table, no roles beyond ADMIN, no dish creation or photos, no reports (F8), no sound or push alerts. One feature (F5) per change. The new-orders check uses a `COUNT` and `setTimeout`, with no SSE or WebSocket (R5, R12). | ✅ | ✅ |
| **IV. Dubai locale** | Times are shown through `DubaiTime` (`18 Dec 2026, 13:30 Dubai time`). Money is shown through `AedFormat`; prices are parsed as `BigDecimal` with scale 2 and never as `double`, and only ASCII digits are accepted (R9). English only. Mobile-first: table rows become cards below 768 px, every input has a label, and tap targets are at least 44 px. | ✅ | ✅ |
| **V. Order and payment integrity** | **Status**: R-3 is one table in `OrderStatus`. Staff may make only the 6 allowed changes, judged on the **locked, current** status (R7). **Cancel**: one transaction; order row first, then dish rows in id order (the same order as checkout and the F4 cancel); stock returned once and capped at 10,000. **Copies**: lines and prices are never touched (R-5). **Dish saves** lock the row like checkout, so a portion is never sold twice (R9). **Card orders** are listed only once paid (R-6); a paid cancelled order stays marked paid for a refund by hand. | ✅ | ✅ |
| **VI. Experience, look and feel** | Same tokens and components; the staff header has no cart (R13). Dense table with coloured status pills showing the codes (UI-10); errors under each field with a red border and focus on the first wrong field. Status changes, cancels and saves run with `fetch` and CSRF: no reload, no scroll jump, busy states, "Saved ✓". The notice is fixed and does not push content. A `<dialog>` holds the cancel question. Everything works with JavaScript off. No `#anchor`. Reduced motion respected. **Visual check**: screenshots at 375/1280 px and Lighthouse ≥ 90 ([quickstart §6](quickstart.md#6-visual-check-375-px-and-1280-px)). | ✅ | ✅ |
| **Workflow** | The spec, plan and design live in `specs/003-staff-admin/`; the exact messages are listed in [data-model.md](data-model.md#exact-messages-used-by-this-feature). The four additions from the Clarifications (the login lock, the cancel question, the new-orders check and notice, and "No orders yet.") were added to `docs/REQUIREMENTS.md` F5 on 2026-12-18, so the requirements, the spec and CLAUDE.md agree. | ⚠️ | ✅ (REQUIREMENTS.md F5 updated 2026-12-18) |

**Result**: passes. Principles I-VI pass, and the workflow gate passes now that
`docs/REQUIREMENTS.md` F5 has been updated (item 1 below, done 2026-12-18). Three trade-offs are written down in [Complexity Tracking](#complexity-tracking) for
the product owner to approve.

## Approvals needed before implementation

1. **Update `docs/REQUIREMENTS.md` F5**, so the requirements, the spec and CLAUDE.md agree
   (constitution Governance). **Done on 2026-12-18** (not committed yet). Added:
   - Rules: "After 5 wrong logins in a row, the staff login is locked for 15 minutes."
   - Rules: "Cancelling asks 'Cancel order FB-0007?' with Yes and No."
   - Rules: "While the order list is open, the page checks every 30 seconds for new orders and
     shows 'New orders: reload to see them' without moving the page; the check does not keep
     the session alive."
   - When it goes wrong: "Locked: 'Too many attempts. Try again in 15 minutes.'", and the empty
     list "No orders yet."

   It also lists sound or push alerts as not included. This is a docs-only change, committed
   on its own before the code.
2. **One existing test's example address moves** (CLAUDE.md: never weaken a test).
   `web/ErrorPageTest` uses `/admin/secret` as its example of a non-public address that gets
   403. Under F5 that address sends a visitor to the staff login (an F5 rule). The plan changes
   the example to `/secret` and keeps **every assertion** (403, friendly text, styled page). New
   tests then cover `/admin/secret` for a visitor (login), a customer (403) and staff (404). No
   check is removed or loosened.
3. **Screen text** that is not in the requirements (headings, labels, buttons, "You are logged
   out."): see the [list](contracts/admin-routes.md#screen-text-not-in-requirements).

## Project Structure

### Documentation (this feature)

```text
specs/003-staff-admin/
├── spec.md
├── plan.md              # this file
├── research.md          # Phase 0: decisions R1-R15
├── data-model.md        # Phase 1: account, lock, status table, dish rules, messages, index
├── quickstart.md        # Phase 1: build, run, by-hand checks, screenshots
├── contracts/
│   └── admin-routes.md  # Phase 1: routes, access, fetch JSON, plain-form results, screen text
├── checklists/
│   └── requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
docs/REQUIREMENTS.md                      # F5 additions (Approvals item 1: done, own commit, first)
src/main/java/com/freshbite/
├── config/
│   └── SecurityConfig.java               # /admin/login public, /admin/** ADMIN, formLogin, logout,
│                                         #   fetch → 401 entry point; empty user store removed
├── common/
│   └── UserMessages.java                 # + STAFF_LOGIN_WRONG … NO_ORDERS_YET (exact texts)
├── cart/
│   └── CartSummaryAdvice.java            # no cart summary on /admin/** pages
├── order/
│   ├── OrderStatus.java                  # full R-3 table; staffNext(), staffCanCancel(), staffLabel
│   ├── CustomerOrder.java                # + @Index ix_order_created
│   ├── CustomerOrderRepository.java      # + findStaffList(Pageable), countStaffList(),
│   │                                     #   findByOrderNumber, findByOrderNumberForUpdate
│   └── OrderService.java                 # cancel() reuses the shared returnStock(order)
└── admin/                                # NEW (F5)
    ├── StaffAccountConfig.java           # admin user, bcrypt hash, start-up guard, local one-off password
    ├── StaffAuthenticationProvider.java  # asks StaffLoginGuard before and after the password check
    ├── StaffLoginGuard.java              # 5 tries / 15 minutes, Clock-based
    ├── StaffLoginFailureHandler.java     # exact message + typed username in flash → 303 /admin/login
    ├── StaffActivityFilter.java          # 30-minute idle rule; ignores GET /admin/orders/check
    ├── StaffPageAdvice.java              # staffPage, noIndex, pageScript on every staff page
    ├── AdminOrderService.java            # list(page), count, details, advance, cancel
    ├── AdminMenuService.java             # dishes by category, update(price, stock, visible)
    ├── StatusChangeResult.java           # Changed(row) | Refused(message, row)
    ├── DishUpdateResult.java             # Saved(view) | Invalid(fieldErrors, typed values)
    ├── StaffOrderRow.java, StaffOrderDetails.java, StaffDishView.java, StaffPage.java   # page data
    ├── AdminLoginController.java         # GET /admin/login, GET /admin
    ├── AdminOrderController.java         # list, check, details, status, cancel (plain + fetch)
    └── AdminDishController.java          # dishes, save (plain + fetch)
src/main/resources/
├── db/mysql/schema.sql                   # + ix_order_created
├── templates/
│   ├── layout.html                       # staff header variant (staffPage): Orders, Dishes, Log out
│   └── admin/
│       ├── login.html
│       ├── orders.html                   # table/cards, pager, notice region, <dialog>
│       ├── order.html                    # details
│       ├── cancel.html                   # question page (JavaScript off)
│       ├── dishes.html
│       └── fragments.html                # order row and actions, dish card (shared by page and JSON redraw)
└── static/
    ├── css/site.css                      # + staff header, table→cards, pager, dish cards, notice, dialog
    └── js/admin.js                       # fetch + CSRF, busy states, row update, dialog, 30-second check
src/test/java/com/freshbite/
├── support/MutableClock.java             # test helper
├── support/MutableClockConfig.java       # @Primary Clock bean for tests
├── admin/StaffLayoutTest.java            # staff header, no cart, noindex, CSRF meta
├── order/OrderStatusTest.java            # + full 6 × 6 table, staff subset
├── admin/StaffAccountConfigTest.java
├── admin/StaffLoginGuardTest.java
├── admin/AdminLoginTest.java
├── admin/AdminAccessTest.java
├── admin/StaffSessionTimeoutTest.java
├── admin/AdminOrderServiceTest.java
├── admin/AdminOrderConcurrencyTest.java
├── admin/AdminOrderPageTest.java         # plain-form path
├── admin/AdminOrderFetchTest.java        # fetch path
├── admin/NewOrdersCheckTest.java
├── admin/AdminMenuServiceTest.java
├── admin/AdminDishPageTest.java          # plain-form path
├── admin/AdminDishFetchTest.java         # fetch path
├── admin/AdminLoggingTest.java
├── admin/AdminOrderListLoadTest.java
└── web/…                                 # ErrorPageTest (example → /secret), AccessibilityMarkupTest,
                                          #   LookAndFeelMarkupTest, DesignTokensTest, PageStatesTest,
                                          #   SelfHostedAssetsTest: + the staff pages and admin.js
```

**Structure Decision**: one Maven module, packaged by feature. A new sibling package `admin`
joins `menu`, `cart`, `order` and `payment`. Order and dish entities stay in their packages;
`admin` uses them only through their repositories and the shared `OrderStatus` rules. Nothing
existing moves.

## Delivery order

F5 is one feature, so it ships as **one change**, built in this order so each step can be tested
on its own:

0. **Docs**: the `docs/REQUIREMENTS.md` F5 additions (Approvals item 1, done; commit it on its
   own).
1. **Login and access (Story 1)**: `StaffAccountConfig`, the guard, the provider, the failure
   handler, `SecurityConfig`, the idle filter, the login page, the staff header, and the
   `ErrorPageTest` example move.
2. **Order list and details (Story 2)**: queries, index, paging, pages, the new-orders check and
   notice.
3. **Status changes and cancel (Story 3)**: the `OrderStatus` table, the shared stock return,
   the services and controllers, the cancel question page and dialog.
4. **Dishes (Story 4)**: input checks, the save, the page.
5. **Finish**: CSS, `admin.js`, the markup tests, `mvnw verify` with its real summary line, and
   the visual check at 375 px and 1280 px with screenshots saved in `docs/screenshots/`.

## Test plan

Every test has a plain-language `@DisplayName`. ✱ = exact message asserted. P = plain-form
path, F = fetch path; P+F means both are tested.

| Area | Test class | Cases |
|---|---|---|
| Start-up | `StaffAccountConfigTest` | `staging` + empty password → fails, and the message names `FRESHBITE_ADMIN_PASSWORD`; `prod` + empty → fails; local + empty → 24-character password printed **exactly once** on standard output and **not** through the logger; local + set → nothing printed; the stored hash starts with `$2` and is not the plain text; the properties files contain no password value (FR-002 to FR-004, SC-009) |
| Login lock | `StaffLoginGuardTest` | 4 wrong → open; 5th wrong → locked; locked at 14:59 even with the right password; open at 15:00 with failures = 0; a correct login after 3 wrong → count 0; a wrong username counts like a wrong password; thread safety: 10 parallel wrong tries → locked, with no lost counts (FR-006, FR-006a, SC-011) |
| Login page | `AdminLoginTest` | Correct `admin` + password → 303 to `/admin/orders`; ✱ wrong password and ✱ wrong username give the **identical** body and status (FR-005, SC-002); the typed username kept, the password field empty; ✱ the 5th wrong → lock message; ✱ locked + right password → lock message, not logged in; after 15 min (clock) → login works; the session id changes at login; no CSRF → 403; logout → 303 to `/admin/login?loggedOut` and `/admin/orders` then goes to the login page; already logged in + `GET /admin/login` → 302 to `/admin/orders`; the labels Username/Password with `for`, and the `autocomplete` values |
| Staff header | `StaffLayoutTest` | Staff header with Orders, Dishes and a Log out POST form with `_csrf`; no cart button; `noindex`; CSRF meta tags; `admin.js` deferred; no cart read on `/admin/**` |
| Access | `AdminAccessTest` | Visitor: each of `/admin`, `/admin/orders`, `/admin/orders/FB-0001`, `/admin/dishes`, `/admin/secret` → 302 to `/admin/login`, and after login lands on that page (FR-007); visitor fetch → 401 with empty body; `@WithMockUser(roles="CUSTOMER")` → 403 friendly page on every route, GET and POST; staff → unknown `/admin/secret` → 404; every staff POST without CSRF → 403 with nothing changed; staff pages have `Cache-Control: no-store` and `noindex`; the public pages still work without login; `/secret` still 403 (SC-001) |
| Idle timeout | `StaffSessionTimeoutTest` | `MutableClock`: polls every 30 s for 31 min with no other request → the next page request goes to the login page and a poll → 401 (FR-012c, SC-014); a real request at 29 min keeps the session open to 59 min; a customer cart session is not affected |
| Status table | `OrderStatusTest` | All 36 pairs against the data-model table; `staffNext` for each status; `staffCanCancel` true only for NEW, PREPARING, OUT_FOR_DELIVERY; the existing F4 cases unchanged (SC-004) |
| Order rules | `AdminOrderServiceTest` | **List**: 45 listed orders → pages of 20/20/5, newest first; same `created_at` → higher number first; AWAITING_PAYMENT and unpaid cancelled card orders left out; paid-after-cancel included; a staff-cancelled cash order included; page `abc`/`0`/`-1` → 1, `999` → last; empty → no rows (FR-010 to FR-012). **Advance**: NEW → PREPARING → OUT_FOR_DELIVERY → DELIVERED; ✱ NEW → DELIVERED refused, still NEW; ✱ every one of the 30 refused pairs sent by staff leaves status and stock unchanged; ✱ `BANANA` and `AWAITING_PAYMENT` targets refused (FR-016, FR-018). **Cancel**: NEW with 2 × Koshari (5) + 1 × Basbousa (0) → CANCELLED, 7 and 1; PREPARING and OUT_FOR_DELIVERY cancel; ✱ DELIVERED/CANCELLED refused with no stock added; a hidden dish gets its stock back and stays hidden; stock 9,999 + 2 → 10,000; a paid card order stays paid after cancel; names, prices and total untouched (FR-017, FR-020, SC-005, SC-007). **Unknown**: `FB-12`, `12`, `FB-0007x` and an unknown `FB-9999` → not found |
| Concurrency | `AdminOrderConcurrencyTest` | `@RepeatedTest(5)`: two threads cancel the same order → one succeeds, ✱ one refused, stock added once; two threads press "Preparing" → one step only (FR-019); a staff cancel and a customer order for the same dish at once → both finish, no deadlock, stock correct; a dish save and a customer order for the last portion → stock never below 0 |
| Order pages, plain | `AdminOrderPageTest` | **P**: the list shows the columns, `13:30 Dubai time` for 09:30 UTC, `160.00 AED`, `+971…` as a `tel:` link, `Paid`/`Not paid` text, pill text = code, `data-seen-count`; ✱ `No orders yet.` when empty; the pager "Page 2 of 3"; `<b>Mona</b>` escaped (FR-015). **P**: details show the address, lines, copied prices and total (FR-014). **P**: status POST → 303 to `/admin/orders?page=2` (`from=list`) or to the details page, never with `#`; ✱ refusal → flash alert. **P**: `GET …/cancel` shows ✱ `Cancel order FB-0007?`, Yes (form) and No (link), and changes nothing; Yes → CANCELLED and stock returned; on a DELIVERED order → 303 with ✱ message. **P**: DELIVERED/CANCELLED rows have no action buttons (FR-021). **P**: an AWAITING_PAYMENT order's detail URL → 404 ✱ `Order not found.` |
| Order pages, fetch | `AdminOrderFetchTest` | **F**: advance → 200 JSON with the new status, class, `next` and `canCancel`; after DELIVERED, `next` is null; ✱ refused → 409 with the current status; cancel → 200 `CANCELLED`, `canCancel:false`; ✱ cancel twice → second 409; no CSRF → 403; visitor → 401; unknown order → 404 JSON; the JSON never contains stack traces, SQL, names, mobiles or addresses beyond the row it updates |
| New orders | `NewOrdersCheckTest` | **F**: `seen` = current count → `false`; a new cash order → `true` (US2 #8); a card order paid after the page loaded → `true` (US2 #9); an unpaid card order placed → still `false` (US2 #10); `seen=abc`/`-3` → read as 0; the answer has only `newOrders`; ADMIN required (FR-012a to FR-012c) |
| Dish rules | `AdminMenuServiceTest` | Accepted: price `65`, `65.5`, `65.50`, ` 65.50 `, `0.01`, `10000`, `10000.00`; stock `0`, `10000`, ` 12 `. ✱ Price refused: empty, `0`, `0.00`, `-5`, `5.555`, `10000.01`, `10,000.00`, `65,50`, `1e3`, `6 5`, `٦٥`, `+5`. ✱ Stock refused: empty, `-1`, `20000`, `10001`, `5.5`, `5.0`, `abc`, `1 2`, `٥`. A wrong price with a good stock → **nothing** saved, both typed values returned (FR-027); both wrong → both messages; visible `VISIBLE`/`HIDDEN` saved, anything else refused; stock 0 → menu shows sold out; hidden → gone from the menu, cart line marked per F2; a new price shows on the menu and in the cart, and an old order keeps 65.00 (R-5, SC-007); stock 5 → order of 2 → staff save 10 → 10 (FR-029); unknown dish id → not found |
| Dish pages, plain | `AdminDishPageTest` | **P**: all dishes by category, Fatta marked "Hidden", Hawawshi "Sold out"; labels with `for` on every field; the fields are `type="text"` with `inputmode`; a valid save → 303 `/admin/dishes`; ✱ errors → 200 with the message under the field, `aria-invalid`, `aria-describedby`, the typed values kept, `autofocus` on the first wrong field; extra `name`/`description` parameters ignored; `visible=BANANA` → 400 friendly page; no CSRF → 403 |
| Dish pages, fetch | `AdminDishFetchTest` | **F**: valid → 200 with `priceText` `70.00 AED`, stock, visible, `soldOut`; ✱ invalid → 422 `fieldErrors` for price and/or stock and nothing saved; `visible=BANANA` → 400; no CSRF → 403; visitor → 401 |
| Logs | `AdminLoggingTest` | The captured log while logging in (right, wrong, locked), changing status, cancelling and saving dishes contains `FB-0007` and the dish id, but not the password, the typed username, customer names, mobiles or addresses (FR-031, PRI-3) |
| Speed | `AdminOrderListLoadTest` | 2,000 seeded orders: page 1 and the last page each answer in under 1 s; the check answers in under 1 s |
| Markup and look | `AccessibilityMarkupTest`, `LookAndFeelMarkupTest`, `DesignTokensTest`, `PageStatesTest`, `SelfHostedAssetsTest`, `ErrorPageTest` | The staff pages have the viewport meta, `lang="en"`, a label for every input, no `style=""`, `admin.js` local only; the new CSS uses only `var(--fb-…)`; inputs at least 48 px and buttons at least 44 px; the notice region has `role="status"` and `aria-live="polite"`; `<dialog>` has `aria-labelledby`; a `prefers-reduced-motion` block covers the new animations; the state hooks for busy, error, saved, empty and notice exist; the staff header has no cart button; the error pages are unchanged (example moved to `/secret`, Approvals item 2) |
| Sample data | `SampleDataTest` (001) | Unchanged: still at least one sold-out and one hidden dish, and no orders |

Automated tests cover every rule that can be read from the HTML, CSS, JSON and database. How the
pages really look at 375 px and 1280 px, the dialog's focus handling, the notice appearing
without movement, and the Lighthouse score are checked by hand or with the browser checker kept
outside the repository ([quickstart §6](quickstart.md#6-visual-check-375-px-and-1280-px)). A
task records the results and saves the screenshots in `docs/screenshots/`.

## Complexity Tracking

| Item | Why needed | Simpler alternative rejected because |
|---|---|---|
| `StaffActivityFilter` enforces the 30-minute idle rule in the application, next to the container's session timeout (research R4) | The 30-second check is a request, and the container counts every request as activity, so it would keep an unattended staff session alive forever (FR-012c) | Container-wide activity settings would also change customer sessions; stopping the check in the browser leaves the rule to the client. **Needs product-owner OK.** |
| The login lock is held in memory and is cleared by a restart (research R2) | Section 7 says there is no staff table; the lock is a property of the one in-memory account | A table only for the lock contradicts section 7 and adds a schema change. Accepted in the spec's assumptions. **Needs product-owner OK.** |
| The visual check at 375/1280 px, the dialog focus check and Lighthouse use the headless-Chrome checker kept **outside** the repository, as in 001 and 002 | Adding a browser-test library needs SEC-8 approval | Same reason as before: a library for a few pages costs more upkeep than it saves. **Already accepted for 001 and 002.** |
