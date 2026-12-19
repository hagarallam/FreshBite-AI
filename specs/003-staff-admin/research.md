# Research: Staff Admin: Orders and Menu Items (F5)

**Date**: 2026-12-18 | **Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md)

Each decision lists what was chosen, why, and what else was looked at. Nothing here needs a new
library: everything uses the starters already in `pom.xml` (Spring Security, its crypto module
for bcrypt, `spring-boot-starter-security-test` for the tests).

## R1. The staff account: one in-memory user, bcrypt hash only

- **Decision**: a new `admin/StaffAccountConfig` replaces the empty `InMemoryUserDetailsManager`
  in `SecurityConfig` with one user: username `admin`, role `ADMIN`, and the **bcrypt hash** of
  `freshbite.admin.password=${FRESHBITE_ADMIN_PASSWORD:}` (cost 12). The hash is made once at
  start-up with `BCryptPasswordEncoder`, and the plain value is not kept in any field.
  - **`staging` or `prod` profile with an empty password**: start-up fails with an
    `IllegalStateException` that names the variable, never a value (FR-003).
  - **Any other profile with an empty password**: 24 characters are drawn from `SecureRandom`
    (letters and digits, no look-alike characters). They are written **once** with
    `System.out.println` as
    `FreshBite staff login for this run: admin / <password>` and are not sent through the
    logger, so they never reach a log file (FR-004, PRI-3).
- **Rationale**: section 7 says "Staff is a single account from environment variables (no staff
  table)". An in-memory user is the smallest thing that does that, and bcrypt meets SEC-2.
  Spring Boot's own generated user is already switched off by the existing bean.
- **Alternatives considered**:
  - **A `staff` table**: refused, because section 7 says there is none.
  - **`{noop}` or plain comparison**: refused (SEC-2).
  - **Logging the generated password through SLF4J**: refused, because log files are kept and
    PRI-3 forbids passwords in logs.
- **Note**: the operating system's environment still holds the plain variable. That is the
  agreed way of passing secrets (SEC-1) and is outside the application.

## R2. Staff login, the same message, and the 5-tries lock

- **Decision**:
  - **Login form**: Spring Security `formLogin` with `loginPage("/admin/login")` and
    `loginProcessingUrl("/admin/login")` (POST, CSRF on). The fields are `username` and
    `password`. Success goes to the saved request, or else to `/admin/orders`.
  - **`StaffAuthenticationProvider`**: wraps the standard `DaoAuthenticationProvider` and asks
    `StaffLoginGuard` first:
    1. While locked, it throws `LockedException` **before** the password is checked.
    2. On `BadCredentialsException` (wrong username **or** wrong password, FR-005) it records a
       failure. If that was the 5th in a row, it throws `LockedException` instead, so the 5th
       try already shows the lock message (FR-006).
    3. On success it resets the count (FR-006a).
  - **`StaffLoginGuard`**: a `@Service` holding `failures` and `lockedUntil` behind one lock.
    It reads the time from the shared `Clock`, so tests can move time. The lock lasts 15
    minutes; when it ends, the count starts at 0.
  - **`StaffLoginFailureHandler`**: stores the message and the typed username (never the
    password) in a flash map and redirects with `303` to `/admin/login`. A
    `BadCredentialsException` gives "Wrong username or password."; a `LockedException` gives
    "Too many attempts. Try again in 15 minutes."
  - **Username matching**: `InMemoryUserDetailsManager` ignores case, so `Admin` also works.
    This makes no difference to security, because the username is not secret.
  - **Timing**: `DaoAuthenticationProvider` already hashes a dummy password for an unknown
    username, so the answer time does not show whether a username exists.
- **Rationale**: this keeps Spring Security's tested login, session-fixation protection and CSRF
  handling. The lock is one small service that is easy to test with a fixed clock.
- **Alternatives considered**:
  - **A hand-written login controller**: refused, because it would have to redo session
    fixation protection, the saved request and remember-me defaults.
  - **Counting per username**: refused, because a different-username guess would then be free
    and would show which username is real (spec edge case).
  - **Counting per IP address**: refused, because the spec counts tries on the staff login, and
    an IP behind a proxy is unreliable.
- **Known limit (accepted in Clarifications)**: the lock lives in memory, so a restart clears
  it. Anyone who can reach the login page can lock staff out for 15 minutes; staff who are
  already logged in are not affected.

## R3. Who may open what (deny by default)

- **Decision**: `SecurityConfig` keeps its public list and adds, before `anyRequest().denyAll()`:
  - `GET /admin/login` and `POST /admin/login` for everyone (POST through `formLogin`);
  - `/admin`, `/admin/**` for `hasRole("ADMIN")`.

  An unknown `/admin/...` address therefore needs ADMIN first, and only then answers 404.
- **Entry point** (`DelegatingAuthenticationEntryPoint`):
  - a request with `X-Requested-With: fetch` gets `401` with no body, so `admin.js` stops
    polling and does not follow a redirect to an HTML page;
  - every other request gets `302` to `/admin/login`, and the original request is saved so
    staff land on it after logging in (FR-007).
- **Saved request**: the request cache saves only page requests. A request with
  `X-Requested-With: fetch` (such as the new-orders check) is never saved, so logging in after a
  refused check lands on the page staff asked for, or on `/admin/orders`, never on JSON.
- **Access denied**: an authenticated user without ADMIN gets the existing friendly 403 page
  (FR-007). F6 does not exist yet; the tests use `@WithMockUser(roles = "CUSTOMER")`, which works
  today.
- **Log out**: `POST /admin/logout` (CSRF) ends the session and redirects to
  `/admin/login?loggedOut`.
- **Headers**: Spring Security's default `Cache-Control: no-store` stays on staff pages. Staff
  pages also set `noIndex` (robots `noindex`), as the order pages do.
- **Existing test**: `web/ErrorPageTest` uses `/admin/secret` as its example of "an address that
  is not public is refused with 403". After F5, a visitor at that address is sent to the staff
  login (an F5 rule). The plan moves that example to `/secret`, with **the same assertions**
  (403, friendly page, styled). New tests cover `/admin/secret` for a visitor (login), a
  customer (403) and staff (404). This keeps the test as strong as before, but it changes an
  existing test, so it is listed for approval in the plan.

## R4. Staff session: 30 minutes without activity, and polling must not keep it alive

- **Problem**: the 30-second new-orders check (FR-012a) is a request on the staff session. The
  servlet container counts every request as activity, so polling would keep an unattended staff
  session open forever, against FR-009 and FR-012c.
- **Decision**: a `StaffActivityFilter` (a servlet filter for `/admin/**`, placed after Spring
  Security) keeps the time of the last real staff request in the session attribute
  `staffLastActive`:
  - **Time is up**: if more than 30 minutes have passed since `staffLastActive` (by the shared
    `Clock`), the session is invalidated. A fetch then gets `401`; a page gets `302` to
    `/admin/login`.
  - **Activity**: every `/admin` request **except** `GET /admin/orders/check` updates
    `staffLastActive`.
  - **The container's own `server.servlet.session.timeout=30m`** stays as it is (the cart uses
    it). It can only end the session sooner, never later.
- **Rationale**: the result is exact and testable with a fixed clock, it needs no container
  tweaks, and it does not change the customer session rules.
- **Alternatives considered**:
  - **Tomcat `STRICT_SERVLET_COMPLIANCE` / `ACTIVITY_CHECK`**: these are container-wide
    settings that also change the customer sessions.
  - **Polling without the session (a token in the URL)**: refused, because it would be a second
    way to log in.
  - **Stopping polling in the page after 30 minutes**: refused, because the server must enforce
    the timeout, not the browser.

## R5. "New orders": a count, not a time stamp

- **Decision**: an order is in the staff list when `payment_method = 'CASH' OR paid = TRUE`
  (FR-010). Once an order is in that list it never leaves it: cash stays cash, and `paid` never
  goes back to false. So the number of listed orders only grows.
  - **Page**: the order list page puts `data-seen-count="N"` (the count when the page was
    built) on its `<main>`.
  - **Check**: `admin.js` calls `GET /admin/orders/check?seen=N` every 30 seconds. The answer is
    `{"newOrders": true|false}` and holds no customer data (FR-012c).
  - **`seen` values**: a missing, negative or non-numeric value is read as 0.
- **Rationale**:
  - A card order paid **after** the page was loaded counts as well (spec scenario 9), even
    though it was placed earlier.
  - No new column is needed.
  - The counting query is checked when it runs, so there is none of the race that a "since this
    time" stamp has: an order placed just before the page loaded but committed just after it
    would be missed.
- **Alternatives considered**:
  - **A `created_at > since` check**: misses card orders paid later, and has the commit race.
  - **A new `listed_at` column**: works, but needs a schema change for no gain.
  - **Server-Sent Events or WebSocket**: more moving parts for a 30-second check, and they keep
    connections open.

## R6. Order list query and paging

- **Decision**: `CustomerOrderRepository.findStaffList(Pageable)` gets the listed orders with
  `ORDER BY created_at DESC, id DESC` (FR-011: the same second goes by the higher order number,
  and the order number comes from the id), 20 per page. `countStaffList()` counts them for R5.
  - **Page parameter**: read as text. Not a number, 0 or negative → page 1; after the last page
    → the last page (spec edge cases). No error is ever shown.
  - **Index**: `ix_order_created (created_at, id)` is added to the entity (H2) and to the MySQL
    schema, so the newest-first query does not sort the whole table as orders grow.
- **Rationale**: Spring Data's `Pageable` is part of the stack. Two columns make the order fixed,
  so no order appears twice or is skipped between pages.
- **Alternative considered**: keyset ("load more") paging. Refused, because F5 asks for pages of
  20 with page numbers.

## R7. Status changes and staff cancel: one rule table, row locks, all or nothing

- **Decision**:
  - **`OrderStatus.canMoveTo`** grows to the full R-3 table: AWAITING_PAYMENT → NEW or
    CANCELLED; NEW → PREPARING or CANCELLED; PREPARING → OUT_FOR_DELIVERY or CANCELLED;
    OUT_FOR_DELIVERY → DELIVERED or CANCELLED. Nothing leaves DELIVERED or CANCELLED.
  - **What staff may do on top of that** (`OrderStatus.staffNext()` / `staffCanCancel()`): no
    change from or to AWAITING_PAYMENT (FR-018); only the next forward step, or CANCELLED.
  - **`AdminOrderService.advance(orderNumber, target)`** and
    **`AdminOrderService.cancel(orderNumber)`** each run in one transaction:
    1. Lock the order row (`findByOrderNumberForUpdate`, `PESSIMISTIC_WRITE`).
    2. Check the change against the **current** status (FR-019).
    3. For a cancel: lock the dish rows in id order, add the quantities back (capped at 10,000,
       FR-020), and set CANCELLED.
    4. If the change is not allowed, nothing changes and the result is
       `Refused("This status change is not allowed.")` (FR-018).
  - **Shared stock return**: `OrderService.cancel` (card orders, F4) and the staff cancel use
    one package-level `returnStock(order)`, so the order-then-dishes lock order is the same
    everywhere and the two paths cannot deadlock each other.
- **Rationale**: the row lock turns two tabs or a double click into "one after the other". The
  second request sees the new status and is refused, so stock is never returned twice
  (SC-005).
- **Alternatives considered**:
  - **An optimistic `@Version` column**: refused, because it needs a new column and a retry or
    conflict message that F5 does not have.
  - **Trusting the status the page sent**: refused (FR-019).
- **Unknown values**: an unknown order number gives the friendly 404 "Order not found.". An
  unknown target status, such as `target=BANANA`, or an AWAITING_PAYMENT target is refused with
  "This status change is not allowed." and nothing changes (FR-018).

## R8. Order addresses for staff: the order number, never the plain id

- **Decision**: staff URLs use the order number: `/admin/orders/FB-0007`,
  `POST /admin/orders/FB-0007/status`, `GET|POST /admin/orders/FB-0007/cancel`. The path value
  must match `FB-[0-9]{4,9}`; anything else is 404 "Order not found." without a database query.
- **Rationale**: CLAUDE.md rule 7 and R-8 say plain ids never open an order. The order number is
  what staff read on the screen and say on the phone. The pages are ADMIN-only either way.
- **Alternative considered**: the UUID. It works, but it is unreadable for staff and adds
  nothing behind an ADMIN check.

## R9. Dish edits: checking the input, one save, row lock

- **Decision**: `AdminMenuService.update(dishId, priceText, stockText, visibleText)`:
  1. **Price**: spaces before and after are stripped, then it must match
     `^[0-9]{1,5}(\.[0-9]{1,2})?$`, so commas, signs, `e`, inner spaces and non-ASCII digits all
     fail. It is then read as `BigDecimal`, scaled to 2, and must be from 0.01 to 10,000.00.
     Otherwise: "Enter a price from 0.01 to 10,000.00 with up to 2 decimals."
  2. **Stock**: stripped, must match `^[0-9]{1,5}$`, and must be at most 10,000. Otherwise:
     "Stock must be 0 to 10,000."
  3. **Visible**: `VISIBLE` or `HIDDEN` only. Anything else can only come from an edited request
     and gives 400 with the friendly page, and nothing is saved (FR-026).
  4. **Errors**: if there is any error, nothing is saved, and all errors come back together
     (FR-027).
  5. **Saving**: otherwise the dish row is locked (`findAllByIdInForUpdate(List.of(id))`, the
     same lock that placing an order uses) and price, stock and active are set. The typed stock
     is final (FR-029, Clarifications).
  6. **Unknown dish id**: the existing `DishNotFoundException` gives 404.
- **Rationale**: the same lock as checkout means a save and an order run one after the other.
  The stock can never go below 0, because an order checks the stock it reads under that lock.
- **Alternatives considered**:
  - **Bean Validation annotations on a form object**: they give generic messages, and the input
    has to be read as text first anyway to refuse `5.555` without rounding it.
  - **A checkbox for visible**: refused, because an unticked checkbox sends nothing, so "missing"
    and "hidden" would look the same. A `<select>` labelled "On the menu" with Visible / Hidden
    sends a value either way.

## R10. Two ways in: fetch with JSON, plain form with redirect

- **Decision**: the same pattern as `CartController`. Each POST has two handlers: one with
  `headers = "X-Requested-With=fetch"` that returns JSON, and a plain one.
  - **Status change and cancel**:
    - fetch: `200` with the updated row (status code, pill class, next action, whether Cancel is
      still offered), or `409` with `{"ok":false,"message":"This status change is not allowed."}`;
    - plain: `303` back to where staff were (`/admin/orders?page=N` or the order's detail page)
      with a flash message for a refusal.
  - **Dish save**:
    - fetch: `200` with the saved values as shown (`70.00 AED`, stock, visible), or `422` with
      `fieldErrors {price, stock}`;
    - plain: success → `303` to `/admin/dishes`. Errors → `200` with the dishes page drawn
      again, the errors under that dish's fields, its typed values kept and `autofocus` on the
      first wrong field.
- **Where staff land**: the `from` parameter only chooses between `list` and `detail`, plus a
  page number. Where staff land is built on the server, so no open redirect is possible, and it
  is never an `#anchor` (CLAUDE.md).
- **Rationale**: one rule path in the services, and the tests can call both handlers with
  MockMvc.

## R11. The cancel question

- **Decision**:
  - **The page**: every "Cancel" control is a link to `GET /admin/orders/FB-0007/cancel`. That
    page asks "Cancel order FB-0007?" with **Yes** (a form, `POST` to the same address) and
    **No** (a link back). This is the JavaScript-off path (FR-017a).
  - **With JavaScript on**: `admin.js` intercepts the link and opens a native `<dialog>` with the
    same question and the same two buttons. **Yes** sends the POST with `fetch`; **No** and Esc
    close the dialog. Focus goes to **No** when it opens and back to the Cancel button when it
    closes.
  - **A GET never changes anything.** Only `POST .../cancel` cancels.
- **Rationale**: `<dialog>` is built into all current browsers, needs no library, and handles
  focus and Esc.
- **Alternative considered**: `window.confirm()`. Refused, because it cannot be styled with the
  design tokens and its wording and button text cannot be controlled.

## R12. The new-orders notice in the page

- **Decision**: the order list has an empty `<div class="staff-notice" role="status"
  aria-live="polite" hidden>`.
  - **When the check says `newOrders: true`**: `admin.js` puts in a link "New orders: reload to
    see them" (to `/admin/orders`, page 1) and shows it, **once**.
  - **Position**: the notice is `position: fixed` under the sticky header, so it covers nothing
    important and never pushes the list down (UI-9).
  - **Motion**: it fades in over 200 ms, with no motion under `prefers-reduced-motion`.
  - **When checks stop**: after a `401` (session ended). A failed request is skipped quietly
    and tried again 30 seconds later.
  - **Background tabs**: the checks keep running while the tab is hidden (FR-012a), so the
    notice is already there when staff switch back to it.
  - **Own request**: the check uses its own `fetch`, not the form helper that reloads the page on
    a 401, so an ended session never makes the page move by itself.
- **Rationale**: this meets FR-012a to FR-012c and UI-9 with one small script.

## R13. Staff page layout and look

- **Header**:
  - `layout.html` gets a staff variant, chosen by the model attribute `staffPage`. It has the
    same sticky header and logo, plus "FreshBite staff", but **no cart button**. In its place
    are links **Orders** and **Dishes** and a **Log out** button (a POST form).
  - `CartSummaryAdvice` returns `null` for `/admin/**`, so no cart is read on staff pages.
- **Order list**:
  - From 768 px: a dense table (UI-10) with columns Order, Placed, Customer, Mobile, Total,
    Payment, Status and Actions.
  - Below 768 px: each row becomes a card (a stacked definition list), so 375 px never scrolls
    sideways.
  - **Status pills**: the existing `.status-pill--*` classes, with the **code** as their text
    (NEW, PREPARING, …), as UI-10 asks for staff pages.
  - **Paid**: "Paid" / "Not paid" in text, never by colour alone.
- **Dishes page**: grouped by category, one compact card per dish with price, stock and "On the
  menu" fields. Each field has a visible label above it and is at least 48 px tall. Each card
  has its own **Save** button. Hidden dishes carry a "Hidden" badge.
- **Login page**: a centred card with Username, Password and a **Log in** button, and an alert
  box above the form for the message.
- **Tokens and motion**:
  - New CSS uses only `var(--fb-…)`. One token is added, `--fb-table-row-h: 56px`; no new
    colours.
  - Buttons show "Saving…" or "Updating…" while busy and cannot be pressed twice. A successful
    save shows "Saved ✓" for 1.5 s.
- **Rationale**: same tokens and components as the customer pages (UI-10: "Staff pages use the
  same tokens with a denser table layout and coloured status pills").

## R14. What is logged

- **Logged at INFO**: login success, login failure, lock start (with no username or password,
  FR-006a). A status change logs `Order FB-0007 NEW -> PREPARING by staff`. A dish save logs
  `Dish 4 updated by staff (price, stock, visible)`.
- **Never logged**: names, mobiles, addresses or the typed username (PRI-3).
- **Test**: `AdminLoggingTest` captures the output and checks for the absence of the password,
  the names, mobiles and addresses.

## R15. How it is tested

- **Services**:
  - `AdminOrderServiceTest`, `AdminMenuServiceTest` and `StaffLoginGuardTest` use
    `@SpringBootTest` with H2 and a fixed, movable `Clock` (a `MutableClock` test helper).
  - `OrderStatusTest` gains the full 6 × 6 table.
- **Web**:
  - `AdminLoginTest`, `AdminAccessTest`, `AdminOrderPageTest` / `AdminOrderFetchTest` and
    `AdminDishPageTest` / `AdminDishFetchTest` use MockMvc with `spring-security-test` (the
    `csrf()` post processor and `@WithMockUser`).
  - The **plain-form** and **fetch** paths are tested separately (user request).
- **Concurrency**: `AdminOrderConcurrencyTest` runs two threads cancelling the same order (stock
  returned once), and a staff cancel against a customer order for the same dish (no deadlock;
  stock right).
- **Timeouts**: `StaffSessionTimeoutTest` uses a fixed clock. Polling for 31 minutes with no
  other request ends the session; a real request at minute 29 keeps it open.
- **Start-up**: `StaffAccountConfigTest` uses `ApplicationContextRunner` for the start-up
  guards: `staging` or `prod` with no password fails; local with no password prints once; the
  hash starts with `$2`.
- **Speed**: `AdminOrderListLoadTest` seeds 2,000 orders and checks that page 1 answers in under
  1 s (plan Performance Goals).
- **Markup**: the existing `web/*` tests (accessibility, tokens, no inline styles, self-hosted
  assets, error pages) are extended to the new templates and `admin.js`.
