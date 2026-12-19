---

description: "Task list for Customer Accounts and Order History (F6, F7)"
---

# Tasks: Customer Accounts and Order History (F6, F7)

**Input**: Design documents from `specs/004-customer-accounts/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/account-routes.md](contracts/account-routes.md),
[quickstart.md](quickstart.md)

**Tests**: REQUIRED (constitution Principle II, CLAUDE.md, the plan's [Test plan](plan.md#test-plan)).
Write each story's tests first and see them fail, then implement. Every test has a plain-language
`@DisplayName`; ✱ in the plan = assert the exact message from
[data-model.md "Exact messages"](data-model.md#exact-messages-used-by-this-feature). Never delete,
skip or weaken an existing test.

**Organization**: by user story (spec US1-US7), grouped into the plan's **three changes**
([Delivery order](plan.md#delivery-order)), one feature each:

- **Change 1, F6**: Phases 1-6 (Setup, Foundational, US1-US4).
- **Change 2, F7**: Phases 7-8 (US5, US6).
- **Change 3, staff reset**: Phase 9 (US7).
- Phase 10: polish across all three.

Each change ends with `./mvnw verify` (real summary line reported) and its own commit.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: US1-US7 from spec.md
- Paths: `src/main/java/com/freshbite/…` = **main/**, `src/test/java/com/freshbite/…` = **test/**,
  `src/main/resources/…` = **res/**. Every task names the exact file.
- Commands: in the agent's Bash shell use `./mvnw` with `JAVA_HOME` set to
  `C:\Program Files\Java\jdk-22`; commands given to the user are for cmd (`mvnw`).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: a known-green starting point. No new library, no new module (plan: "No new library").

- [X] T001 Run `./mvnw verify` on the current `master` (after `0972eb0`) and write the real summary line (tests run, failures, errors) at the top of the Notes section of specs/004-customer-accounts/tasks.md as the baseline; stop and report if it is not green

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: shared rules, the `customer` table, password hashing, the split security setup and
the header, which every story in all three changes needs.

**⚠️ CRITICAL**: no user story work starts until this phase is complete.

### Tests first

- [X] T002 [P] Write test/common/ContactDetailsRulesTest.java: every 002 name, mobile and address case (accepted and refused, with the exact F3 messages), copied from the cases in test/order/CheckoutValidationTest.java, which stays unchanged (research R8)
- [X] T003 [P] Write test/account/CustomerPasswordHasherTest.java: the stored value matches `$2a$12$` and is 60 characters; it never equals or contains the password; the same password matches; 64 Arabic letters (128 bytes) hash and match without an error; two passwords that differ only in the 64th character do not match each other's hash (research R2)
- [X] T004 [P] Write test/common/SafeReturnPathTest.java: `/`, `/cart`, `/checkout` kept; `null`, empty, `https://evil.example`, `//evil`, `/\evil`, `/orders/<uuid>`, `/account?x=1#top`, `/cart#x` → `/` (research R7)
- [X] T005 [P] Write test/web/MySqlSchemaFileTest.java (new): reads res/db/mysql/schema.sql as text and checks table `customer` with every column of data-model.md CustomerAccount, `uq_customer_email`, `ck_customer_failed`, `fk_order_customer`, `ix_order_customer`, and that `customer` is created before `customer_order`
- [X] T006 [P] Write test/account/CustomerAccountRepositoryTest.java (`@DataJpaTest`): save and load every field of data-model.md CustomerAccount; a second account with the same email is refused by the unique key; `findByEmail` finds only the exact lower-case value; `findByIdForUpdate` and `findByEmailForUpdate` return the row
- [X] T007 [P] Write test/web/AccountHeaderTest.java: a visitor sees "Log in" and "Sign up" (links with `from=` per research R7) inside a `<details>` with a `<summary>Account</summary>`; a customer (`user(...).roles("CUSTOMER")` with a `CustomerPrincipal`) sees "My orders", "My account" and a "Log out" POST form to `/logout` with `_csrf`; staff pages keep the staff header with no account links (research R14)

### Implementation

- [X] T008 Move the name, mobile and address checks from main/order/CheckoutService.java into new main/common/ContactDetailsRules.java with the same messages; make CheckoutService call it (behaviour unchanged; T002 and all existing checkout tests green)
- [X] T009 [P] Move `AdminOrderService.parsePage` into new main/common/PageNumbers.java and make main/admin/AdminOrderService.java and main/admin/AdminOrderController.java use it (F5 tests green)
- [X] T010 [P] Add the F6/F7 constants and the two text builders `resetQuestion(email)` and `temporaryPassword(email, password)` to main/common/UserMessages.java, word for word from data-model.md "Exact messages used by this feature"
- [X] T011 [P] Create main/account/CustomerAccount.java (entity, table `customer`) with the fields and column sizes of data-model.md CustomerAccount.id, .name, .email, .mobile, .default_address, .password_hash, .failed_attempts, .locked_until, .must_choose_new_password, .temp_password_expires_at, .created_at; `toString()` prints the id only (research R16)
- [X] T012 Create main/account/CustomerAccountRepository.java with `findByEmail`, `existsByEmail`, `findByIdForUpdate` and `findByEmailForUpdate` (`@Lock(PESSIMISTIC_WRITE)`) (depends on T011; makes T006 green)
- [X] T013 [P] Add the `customer` table, `fk_order_customer`, `ix_order_customer` and the commented one-off statements to res/db/mysql/schema.sql exactly as in data-model.md "MySQL schema additions"; add `@Index ix_order_customer` and keep data-model.md CustomerOrder.customer_id nullable in main/order/CustomerOrder.java (makes T005 green)
- [X] T014 [P] Create main/account/CustomerPasswordHasher.java: `hash(raw)` = bcrypt cost 12 of Base64(SHA-256(UTF-8 raw)), `matches(raw, hash)`, and a fixed dummy hash for unknown emails; a plain `@Component`, **not** a `PasswordEncoder` bean (research R2; makes T003 green)
- [X] T015 [P] Create main/account/CustomerPrincipal.java (record `id`, `stamp`) with `static String stampOf(String passwordHash)` = SHA-256 hex of the hash (research R4)
- [X] T016 [P] Create main/common/SafeReturnPath.java (allow-list `/`, `/cart`, `/checkout`; anything else → `/`) (research R7; makes T004 green)
- [X] T017 Split main/config/SecurityConfig.java into `staffChain` (`@Order(1)`, `securityMatcher("/admin", "/admin/**")`, today's staff rules moved without changes) and `siteChain` (`@Order(2)`): today's public list; `GET`/`POST /signup` and `GET /login` open to visitors and customers but **not staff** (`access(AuthorizationManagers.not(AuthorityAuthorizationManager.hasRole("ADMIN")))`, so staff get 403 as contracts/account-routes.md says); `/account/**` → `hasRole("CUSTOMER")`, entry point (fetch → 401, `/account/**` → `/login`, others → 403), a request cache for non-fetch `GET /account/**` only, webhook CSRF exemption and referrer policy kept, `denyAll()` last (research R1); every existing test under test/admin/ and test/web/ stays green
- [X] T018 [P] Create main/account/AccountHeaderAdvice.java (`@ControllerAdvice`): `customerLoggedIn` on every non-staff page (research R14)
- [X] T019 Add the account links to res/templates/layout.html: inline from 640 px, inside `<details class="account-menu"><summary>Account</summary>` below 640 px; "Log out" is a POST form with `_csrf`; staff pages unchanged (depends on T018; makes T007 green)
- [X] T020 [P] Add the header account-menu styles to res/static/css/site.css: tokens only (`var(--fb-…)`), tap targets ≥ `var(--fb-tap)`, no sideways scrolling at 375 px, a `prefers-reduced-motion` rule for any transition (UI-1 to UI-4, UI-9)

**Checkpoint**: foundation ready; `./mvnw verify` green with every existing test unchanged.

---

## Phase 3: User Story 1 - Sign up and stay logged in (Priority: P1) 🎯 MVP · Change 1 (F6)

**Goal**: a visitor creates an account and is logged in straight away with their cart kept.

**Independent Test**: sign up with the F6 example, try every wrong value per field and a used
email, and check what was stored (spec US1).

### Tests for User Story 1 (write first, see them fail)

- [X] T021 [P] [US1] Write test/account/SignUpServiceTest.java with the "Sign-up rules" cases of the plan's test plan (✱ every message, 10/64 boundaries, any-alphabet letters, spaces kept, all errors at once, nothing saved on error, hash stored)
- [X] T022 [P] [US1] Write test/account/SignUpConcurrencyTest.java (`@RepeatedTest(5)`): two sign-ups with the same email at once → exactly one account, ✱ the other gets "An account with this email already exists. Log in instead."
- [X] T023 [P] [US1] Write test/account/SignUpPageTest.java with the "Sign-up pages" cases of the plan's test plan (P path: 303 to the `from` target, logged in, session id changed, cart kept, errors under fields with `aria-invalid`/`autofocus`, password field empty, `role`/`id` parameters ignored, logged-in → `/account`, staff → 403, no CSRF → 403, unsafe `from` → `/`)

### Implementation for User Story 1

- [X] T024 [P] [US1] Create main/account/SignUpForm.java (name, email, mobile, password, defaultAddress) and main/account/SignUpResult.java (`Created(account)` | `Invalid(fieldErrors)`)
- [X] T025 [US1] Create main/account/SignUpService.java: checks per data-model.md "Field rules" for CustomerAccount.email (strip, lower case, ≤ 254, format), CustomerAccount.name / .mobile / .default_address (via ContactDetailsRules; blank address → NULL) and the password rule (code points, `Character.isLetter`, ASCII digit, never stripped); the duplicate check before saving, plus `DataIntegrityViolationException` → "already exists"; stores CustomerAccount.password_hash through CustomerPasswordHasher and CustomerAccount.created_at from the `Clock`; logs "account N signed up" only (research R8, R16)
- [X] T026 [US1] Create main/account/CustomerSessions.java: `logIn(request, response, account)` changes the session id, puts a `UsernamePasswordAuthenticationToken` with `CustomerPrincipal(id, stampOf(hash))` and `ROLE_CUSTOMER` into a new context, and saves it through the `SecurityContextRepository`; used by sign-up now and by "Choose a new password" in US7
- [X] T027 [US1] Create main/account/SignUpController.java: `GET /signup` (logged-in customer → 303 `/account`), `POST /signup` with `@InitBinder` allowing only the five fields, success → `CustomerSessions.logIn` → 303 to `SafeReturnPath` of `from`; errors → 200 with values kept and the password emptied (contracts/account-routes.md)
- [X] T028 [P] [US1] Create res/templates/account/signup.html: labels above inputs with `for`, `autocomplete` (`name`, `email`, `tel`, `new-password`, `street-address`), the password hint, errors under fields with `aria-describedby`, `autofocus` on the first wrong field, the "Already have an account? Log in" line, `Cache-Control: no-store` set by the controller (screen text from contracts/account-routes.md)
- [X] T029 [P] [US1] Add the account form styles (`.auth-card`, field errors, hint) to res/static/css/site.css: tokens only, inputs ≥ `var(--fb-input-h)`, mobile-first (UI-3, UI-10)

**Checkpoint**: sign-up works on its own; T021-T023 green.

---

## Phase 4: User Story 2 - Log in, log out, and lock after wrong passwords (Priority: P1) · Change 1 (F6)

**Goal**: customers log in at `/login` and log out; 5 wrong passwords lock the account for 15
minutes; idle sessions end after 30 minutes; customers never reach staff pages.

**Independent Test**: right and wrong logins, 5 wrong tries, the lock ending with a test clock,
logout (spec US2).

### Tests for User Story 2 (write first, see them fail)

- [X] T030 [P] [US2] Write test/account/CustomerLoginServiceTest.java with the "Login rules" cases of the plan's test plan **except** the two temporary-password cases (they go to T081), using `MutableClock` from test/support/
- [X] T031 [P] [US2] Write test/account/CustomerLoginConcurrencyTest.java: 10 parallel wrong tries → locked, no lost counts
- [X] T032 [P] [US2] Write test/account/CustomerLoginPageTest.java with the "Login pages" cases of the plan's test plan (✱ identical answers for wrong password and unknown email, saved request and `from` targets, logout empties the cart, CSRF, staff/customer logins kept apart, the two locks kept apart)
- [X] T033 [P] [US2] Write test/account/AccountAccessTest.java with the "Access" cases of the plan's test plan (visitor → login and back; fetch → 401; staff → 403 on `/account/**`, `/signup`, `GET /login`; a real logged-in customer → 403 on every `/admin` GET and POST; public pages still public; `no-store` on account pages)
- [X] T034 [P] [US2] Write the stamp cases of test/account/CustomerSessionServiceTest.java (`decide` → `END_AS_VISITOR` for a changed CustomerAccount.password_hash (data-model.md) or a removed account, `CONTINUE` otherwise) and of test/account/CustomerSessionFilterTest.java (the HTTP answer: the next request is handled as a visitor; an account page then goes to `/login`)
- [X] T035 [P] [US2] Add a case to test/config/ApplicationPropertiesTest.java: `server.servlet.session.timeout` is 30 minutes (FR-018, research R6)

### Implementation for User Story 2

- [X] T036 [US2] Create main/account/CustomerLoginService.java: `check(email, password)` → `Success(account) | Wrong | Locked`, in one transaction with `findByEmailForUpdate`, following research R3 steps 1-5 for data-model.md CustomerAccount.failed_attempts and CustomerAccount.locked_until (unknown email → dummy hash check; tries while locked not counted and the lock not extended); logs "account N: login ok/wrong/locked" only (makes T030, T031 green)
- [X] T037 [P] [US2] Create main/account/CustomerAuthenticationProvider.java (adapts `check` to Spring Security: `Success` → token with `CustomerPrincipal` and `ROLE_CUSTOMER`, `Wrong` → `BadCredentialsException`, `Locked` → `LockedException`)
- [X] T038 [P] [US2] Create main/account/CustomerLoginFailureHandler.java (message + typed email of at most 254 characters in the session → 303 `/login`; never the password) and main/account/CustomerLoginSuccessHandler.java (saved `GET /account/**` request → else `SafeReturnPath` of `from` → else `/`; 303)
- [X] T039 [US2] Wire the customer login into `siteChain` in main/config/SecurityConfig.java: its own `ProviderManager(customerProvider)` with no parent, `formLogin` at `/login` (`email`, `password`), the two handlers, `logout` at `/logout` (invalidate, 303 `/`), session fixation `changeSessionId` (depends on T017, T037, T038)
- [X] T040 [US2] Create main/account/CustomerLoginController.java (`GET /login`: logged-in customer → 303 `/account`; shows the last message and typed email once, then removes them) and res/templates/account/login.html (labels, `autocomplete` `email`/`current-password`, `role="alert"` message, "New here? Sign up" line)
- [X] T041 [US2] Create main/account/CustomerSessionService.java with `decide(principal, requestKind)`: load the account by id; a missing account or a stamp ≠ `stampOf(CustomerAccount.password_hash)` → `END_AS_VISITOR`, else `CONTINUE` (the rules live here, constitution Principle III). Create main/account/CustomerSessionFilter.java (after Spring Security, only for a `CustomerPrincipal`). It only applies the decision: `END_AS_VISITOR` → invalidate the session, clear the context and go on as a visitor. It also adds `Cache-Control: no-store` to `/account/**`, `/signup` and `/login` answers (research R4, R16; makes T034 green)

**Checkpoint**: US1 + US2 give a working account login; T030-T035 green.

---

## Phase 5: User Story 3 - Checkout already filled in; guest checkout still works (Priority: P1) · Change 1 (F6)

**Goal**: a logged-in customer's checkout is filled from the account, the order is linked to the
account, and visitors see "Have an account? Log in".

**Independent Test**: checkout as Sara with and without a default address, change a field, place
cash and card orders; then a guest order (spec US3).

### Tests for User Story 3 (write first, see them fail)

- [X] T042 [P] [US3] Write test/order/CheckoutAccountTest.java with the "Checkout" cases of the plan's test plan, **P and F paths** (prefill, Cash on delivery selected, no default address, ✱ the visitor line and its `/login?from=/checkout` link, `customer_id` set for cash and card, null for guests, changed address used and the account unchanged, ✱ F3 messages, the payment-failure prefill still wins)
- [X] T043 [P] [US3] Add to test/order/CustomerOrderRepositoryTest.java: data-model.md CustomerOrder.customer_id is stored and read back, and stays null for a guest order

### Implementation for User Story 3

- [X] T044 [US3] Add a `customerId` parameter to `placeOrder` in main/order/OrderService.java (the two-argument and three-argument forms keep passing `null`) and set data-model.md CustomerOrder.customer_id in main/order/CustomerOrder.java inside the same transaction (research R9)
- [X] T045 [US3] Update main/order/CheckoutController.java: the GET fills the form from the account when there is no payment-failure prefill (Cash on delivery stays selected); both POSTs (plain and fetch) pass the logged-in `CustomerPrincipal.id()` or `null`; the model flag `showLoginLine` for visitors
- [X] T046 [P] [US3] Add the line "Have an account? Log in" (link `/login?from=/checkout`) above the form in res/templates/checkout.html, shown only when `showLoginLine`, styled in res/static/css/site.css with tokens only

**Checkpoint**: T042-T043 green; every existing checkout and payment test still green.

---

## Phase 6: User Story 4 - Update my details (Priority: P2) · Change 1 (F6)

**Goal**: "My account" shows the email and saves name, mobile and default address, in the
background with JavaScript and as a plain form without it.

**Independent Test**: change each field to a valid and a wrong value; check the next checkout and a
past order (spec US4).

### Tests for User Story 4 (write first, see them fail)

- [X] T047 [P] [US4] Write test/account/AccountServiceTest.java with the "Account details" rule cases of the plan's test plan
- [X] T048 [P] [US4] Write test/account/AccountPageTest.java (**P path**): valid → 303 `/account` and ✱ "Your details are saved." shown once; ✱ errors → 200 with values kept; extra `email` ignored; `<b>` in a saved name or address shown as text (FR-038); visitor → login; staff → 403; no CSRF → 403
- [X] T049 [P] [US4] Write test/account/AccountFetchTest.java (**F path**): 200 JSON `{saved, message, name, mobile, defaultAddress}` with ✱ the message; ✱ 422 `fieldErrors` and nothing saved; visitor → 401; no CSRF → 403 (contracts/account-routes.md)

### Implementation for User Story 4

- [X] T050 [P] [US4] Create main/account/AccountForm.java and main/account/AccountUpdateResult.java (`Saved(view)` | `Invalid(fieldErrors, typed values)`)
- [X] T051 [US4] Create main/account/AccountService.java: `view(id)`; `update(id, form)` checks data-model.md CustomerAccount.name, .mobile and .default_address with ContactDetailsRules, all or nothing, never changes CustomerAccount.email or any order; logs "account N: details saved" only
- [X] T052 [US4] Create main/account/AccountController.java: `GET /account`, `POST /account` (plain: 303 + flash, or 200 with errors), `POST /account` with `X-Requested-With: fetch` (200 / 422 JSON), `@InitBinder` allowing only name, mobile, defaultAddress
- [X] T053 [P] [US4] Create res/templates/account/account.html: email as text, the form with labels and `autocomplete`, errors under fields, a `role="status"` `aria-live="polite"` region for "Your details are saved." that does not push content, links to "My orders"
- [X] T054 [P] [US4] Create res/static/js/account.js: send the form with `fetch`, `X-Requested-With: fetch` and the CSRF token from the meta tags; busy state; show the message or the field errors; focus the first wrong field; never scroll the page; fall back to the plain post when the answer is not JSON; load it via `pageScript` from AccountController
- [X] T055 [US4] Add the new F6 pages (signup, login, account) to the page lists of test/web/AccessibilityMarkupTest.java, test/web/LookAndFeelMarkupTest.java, test/web/PageStatesTest.java and test/web/SelfHostedAssetsTest.java, and the new CSS to test/web/DesignTokensTest.java; fix the markup, not the tests, if any fails
- [X] T056 [US4] **Close Change 1 (F6)**:
  - visual check at 375 px and 1280 px for the header (visitor with the menu open, customer), sign up (+ errors), log in (+ wrong, + locked), checkout (log-in line; filled in for a customer), and My account (+ saved, + errors);
  - save the screenshot pairs named in quickstart.md §7 in docs/screenshots/;
  - Lighthouse accessibility ≥ 90 (run afterwards, 2026-12-19: see Notes);
  - `./mvnw verify` green, with the real summary line reported;
  - commit only the F6 code, tests and screenshots, together with specs/004-customer-accounts/ (message `feat(F6): customer sign-up, login, account details and filled-in checkout`)

**Checkpoint**: Change 1 (F6) is complete and shippable on its own.

---

## Phase 7: User Story 5 - See "My orders" (Priority: P2) · Change 2 (F7)

**Goal**: a logged-in customer sees only the orders they placed while logged in, newest first, 10
per page.

**Independent Test**: Sara's 3 orders, 25 orders of another account, guest orders with Sara's
mobile; page through (spec US5).

### Tests for User Story 5 (write first, see them fail)

- [X] T057 [P] [US5] Add to test/order/CustomerOrderRepositoryTest.java: `findByCustomerId` pages newest first with `id DESC` for the same second; `itemCounts(ids)` sums quantities per order
- [X] T058 [P] [US5] Write test/account/AccountOrderServiceTest.java with the list cases of the "My orders" row of the plan's test plan (F7 example order, only own orders, guest orders never attached, 10/10/5 paging, page-number fallbacks, row texts, ✱ "Payment failed", paid cancelled card, ✱ "You have no orders yet.")
- [X] T059 [P] [US5] Write test/account/AccountOrdersPageTest.java (P path): the rows, the pager "Page 2 of 3", ✱ the empty state with a menu link, `<b>` escaped, visitor → login and back to "My orders", staff → 403

### Implementation for User Story 5

- [X] T060 [US5] Add `findByCustomerId(Long customerId, Pageable)` (sort `createdAt DESC, id DESC`) and `itemCounts(Collection<Long> orderIds)` (one `SUM(quantity) … GROUP BY order_id` query) to main/order/CustomerOrderRepository.java (research R10)
- [X] T061 [P] [US5] Create main/account/CustomerStatusLabel.java: CARD + CANCELLED + not paid → `UserMessages.PAYMENT_FAILED_LABEL`, otherwise `OrderStatus.customerLabel()` (research R12)
- [X] T062 [P] [US5] Create main/account/AccountOrderRow.java and main/account/AccountOrdersPage.java (number, `DubaiTime` text, "N items"/"1 item", `AedFormat` total, label, status key, paid text; page, total pages, previous/next)
- [X] T063 [US5] Create main/account/AccountOrderService.java `list(customerId, pageText)` using PageNumbers, 10 per page, two queries (depends on T060-T062)
- [X] T064 [US5] Create main/account/AccountOrderController.java `GET /account/orders` and res/templates/account/orders.html: a table from 768 px, cards below; status pills with the plain label; "Paid"/"Not paid"; the pager; the empty state with the "Browse the menu" button
- [X] T065 [P] [US5] Add the order-history row, card and pager styles to res/static/css/site.css (tokens only, reuse the existing pill classes)
- [X] T066 [P] [US5] Write test/account/AccountOrdersLoadTest.java: 10,000 orders (1,000 of them Sara's); page 1 and the last page each answer in under 1 s

**Checkpoint**: "My orders" works on its own; T057-T059 and T066 green.

---

## Phase 8: User Story 6 - Open one of my orders, and only mine (Priority: P2) · Change 2 (F7)

**Goal**: a customer opens their own order; any other order number gives the same "Order not
found." 404.

**Independent Test**: open her own order, then another customer's, a guest order's, an unknown and a
malformed number (spec US6).

### Tests for User Story 6 (write first, see them fail)

- [X] T067 [P] [US6] Write test/account/AccountOrderPageTest.java with the "Own order only" cases of the plan's test plan (✱ identical 404 "Order not found." for `FB-0011` of another customer, a guest order, `FB-9999`, `FB-12`, `12`, `FB-0007x`, `../x`; the private link still opens; a status change shows "Being prepared"; `<b>` in the stored name or address shown as text (FR-038))
- [X] T068 [P] [US6] Add to test/order/OrderPageTest.java: the confirmation page output is unchanged after the fragment move (lines, totals, facts, the keep-private note)

### Implementation for User Story 6

- [X] T069 [US6] Add `findByOrderNumberAndCustomerId(String, Long)` to main/order/CustomerOrderRepository.java and `owned(customerId, orderNumberText)` to main/account/AccountOrderService.java: `^FB-\d{4,9}$` checked before any query, every miss → `OrderNotFoundException` (research R11)
- [X] T070 [US6] Move the order lines and facts markup from res/templates/order/confirmation.html into new res/templates/order/fragments.html and use the fragments there (T068 green, output unchanged)
- [X] T071 [US6] Add `GET /account/orders/{orderNumber}` to main/account/AccountOrderController.java and create res/templates/account/order.html from the fragments, with the CustomerStatusLabel pill and a "Back to My orders" link (no keep-private note)
- [X] T072 [US6] Add the F7 pages (orders, order) to the page lists of the web markup tests (as T055), add the account-order load case (an order page in under 1 s) to test/account/AccountOrdersLoadTest.java, and fix the markup if needed
- [X] T073 [US6] **Close Change 2 (F7)**:
  - visual check at 375/1280 px of My orders (two pages), My orders empty, and the account order page;
  - save the screenshots named in quickstart.md §7;
  - Lighthouse ≥ 90 (run afterwards, 2026-12-19: see Notes);
  - `./mvnw verify` green, with the real summary line reported;
  - commit (message `feat(F7): customer order history with ownership check`)

**Checkpoint**: Change 2 (F7) is complete.

---

## Phase 9: User Story 7 - Staff reset a customer's password (Priority: P3) · Change 3

**Goal**: staff reset a forgotten password; the customer must choose a new one within 24 hours,
and the account's other sessions end.

**Independent Test**: reset Sara while she is logged in elsewhere and while she is locked; log in
with the old and the temporary password; choose a new one (spec US7).

### Tests for User Story 7 (write first, see them fail)

- [X] T074 [P] [US7] Write test/admin/CustomerPasswordResetServiceTest.java with the "Staff reset rules" cases of the plan's test plan (12 readable characters passing the F6 rule; data-model.md CustomerAccount.must_choose_new_password set, CustomerAccount.temp_password_expires_at = now + 24 h, the lock and the count cleared; nothing else changed; no stored column holds the plain temporary password (SC-012); ✱ unknown email; the second reset wins)
- [X] T075 [P] [US7] Write test/admin/CustomerResetPageTest.java (**P path**): ✱ the question with the email; ✱ "No customer account has this email."; Yes → 303 `/admin/customers/reset/done` showing ✱ the temporary-password text once; reloading `/done` → 303 to the form with no password; the No link changes nothing; `Cache-Control: no-store`
- [X] T076 [P] [US7] Write test/admin/CustomerResetFetchTest.java (**F path**): lookup JSON found and not found; reset JSON with ✱ the text; unknown → 404 JSON; visitor → 401; customer → 403; no CSRF → 403
- [X] T077 [P] [US7] Write test/account/NewPasswordServiceTest.java and test/account/NewPasswordPageTest.java with the "New password" cases of the plan's test plan (✱ weak; ✱ "Choose a password different from the temporary one."; on success the temporary password stops working and the customer goes to the remembered target with the cart kept; not needed → 303 `/account`)
- [X] T078 [P] [US7] Add the forced-password and expiry cases to test/account/CustomerSessionServiceTest.java (`GO_TO_NEW_PASSWORD` for each not-allowed request kind, `CONTINUE` for the allowed ones, `EXPIRED` at and after CustomerAccount.temp_password_expires_at) and the matching HTTP answers to test/account/CustomerSessionFilterTest.java: the menu, cart, checkout and `/account/orders` → 303 `/account/new-password`; a cart-add fetch → 409 `{"redirect":"/account/new-password"}`; `/logout` and static files allowed; an expired temporary password → session ended (page → `/login`, fetch → 401); a reset ends Sara's other session, while saving her own new password keeps her current session
- [X] T079 [P] [US7] Add to test/web/StaffPagesMarkupTest.java: the staff header has the "Customer passwords" link, the reset pages have labels and `no-store`, and the `<dialog>` has `aria-labelledby`; write test/web/CartScriptTest.java (new) checking that res/static/js/cart.js follows `answer.redirect`

### Implementation for User Story 7

- [X] T080 [US7] Create main/admin/CustomerPasswordResetService.java: `find(email)` and `reset(email)` with `findByEmailForUpdate`. The password has 12 characters from `SecureRandom` over `A-Z a-z 2-9` without `I l O o 0 1`, with at least one letter and one digit. Set data-model.md CustomerAccount.password_hash (via CustomerPasswordHasher), .must_choose_new_password = true, .temp_password_expires_at = now + 24 h, and .failed_attempts = 0 and .locked_until = NULL. Return the plain password to the caller only; log "account N: password reset" only (research R13; makes T074 green)
- [X] T081 [US7] Add `temporaryPasswordExpired(Instant now)` to main/account/CustomerAccount.java (true when data-model.md CustomerAccount.must_choose_new_password is set and `now` is at or after CustomerAccount.temp_password_expires_at); the one place for this rule, used here and in T087. Extend main/account/CustomerLoginService.java and test/account/CustomerLoginServiceTest.java: a matching temporary password for which `temporaryPasswordExpired(now)` is true counts as a wrong password; add the two temporary-password cases (23:59 → success; ✱ 24:00 → "Wrong email or password." and counted)
- [X] T082 [US7] Create main/admin/CustomerResetController.java: `GET /admin/customers/reset`, `POST …/lookup` and `POST /admin/customers/reset`, each plain and fetch, plus `GET …/done` with a one-time flash value; `Cache-Control: no-store` on every answer (contracts/account-routes.md "Staff reset"; makes T075, T076 green)
- [X] T083 [P] [US7] Create res/templates/admin/customer-reset.html, res/templates/admin/customer-reset-question.html and res/templates/admin/customer-reset-done.html. Add the "Customer passwords" link to the staff nav in res/templates/layout.html. Screen text comes from contracts/account-routes.md.
- [X] T084 [P] [US7] Extend res/static/js/admin.js: the lookup via `fetch` opens the existing `<dialog>` with the question; "Yes" posts in the background and shows the one-time text in a `role="status"` region; "No" closes the dialog; when the answer is not JSON, fall back to the plain form
- [X] T085 [US7] Create main/account/NewPasswordService.java: the F6 password rule; refuse a password equal to the temporary one (✱); on save, update data-model.md CustomerAccount.password_hash, set .must_choose_new_password = false and .temp_password_expires_at = NULL; log the account id only
- [X] T086 [US7] Add `GET`/`POST /account/new-password` to main/account/AccountController.java (on success: `CustomerSessions.logIn` refreshes the stamp of this session, then 303 to the remembered target or `/`) and create res/templates/account/new-password.html (title "Choose a new password", label "New password", `autocomplete="new-password"`)
- [X] T087 [US7] Extend main/account/CustomerSessionService.java per research R5. While data-model.md CustomerAccount.must_choose_new_password is set, the listed requests → `CONTINUE` and any other → `GO_TO_NEW_PASSWORD`. When `CustomerAccount.temporaryPasswordExpired(now)` (T081) is true → `EXPIRED`. Extend main/account/CustomerSessionFilter.java to apply the two new answers. `GO_TO_NEW_PASSWORD`: pages → 303 to `/account/new-password`, remembering a safe `GET` target in the session; fetch → 409 `{"redirect":"/account/new-password"}`. `EXPIRED`: invalidate the session; pages → `/login`, fetch → 401. Makes T078 green.
- [X] T088 [P] [US7] Update res/static/js/cart.js: when the JSON answer has `redirect`, go there with `window.location.assign` (checkout.js already does)
- [X] T089 [US7] Add the new pages (new password, the three staff reset views) to the web markup test lists (as T055) and fix the markup if needed
- [X] T090 [US7] **Close Change 3**:
  - visual check at 375/1280 px of Choose a new password (with an error), the staff reset form with "No customer account has this email.", the reset question dialog, and the temporary password shown;
  - save the screenshots named in quickstart.md §7;
  - Lighthouse ≥ 90 (run afterwards, 2026-12-19: see Notes);
  - `./mvnw verify` green, with the real summary line reported;
  - commit (message `feat(F6): staff reset of customer passwords with forced new password`)

**Checkpoint**: all seven stories work; each change was committed on its own.

---

## Phase 10: Polish & Cross-Cutting Concerns

**Purpose**: checks across all three changes. Run after Change 3, or add each part to the change
it touches.

- [X] T091 [P] Write test/account/AccountLoggingTest.java with the "Logs" cases of the plan's test plan (sign-up, login right/wrong/locked, detail save, reset, new password and a customer order: the log holds the account id only)
- [X] T092 [P] Confirm test/menu/SampleDataTest.java still passes with no change to res/data.sql (no customers, no orders, at least one sold-out and one hidden dish; research R18)
- [X] T093 Go through every step of specs/004-customer-accounts/quickstart.md §3-§6 against a local run and note any difference in specs/004-customer-accounts/tasks.md Notes; fix the code, never the expected result. For SC-001, also time two things at 375 px: a first-time sign-up (target under 2 minutes), and the taps from a full cart to a filled-in checkout after logging in (target 1 tap, no typing). Write both results in Notes.
- [X] T094 Run `/speckit-analyze` for spec ↔ plan ↔ tasks consistency and resolve any finding before the final `./mvnw verify`; report its real summary line

---

## Dependencies & Execution Order

### Phase dependencies

- **Setup (Phase 1)** → **Foundational (Phase 2)** blocks every story.
- **Change 1**:
  - US1 (Phase 3) first.
  - US2 (Phase 4) needs US1's `CustomerSessions` (T026) for its success handler tests, and is
    otherwise independent.
  - US3 (Phase 5) needs a customer login (US2) to test the prefill.
  - US4 (Phase 6) needs US2.
  - T056 closes the change.
- **Change 2**: US5 (Phase 7) needs Change 1 committed. US6 (Phase 8) needs US5's repository and
  service (T060, T063). T073 closes the change.
- **Change 3**: US7 (Phase 9) needs Change 1 (login, filter) and can be built before or after
  Change 2. T090 closes the change.
- **Polish (Phase 10)** after the changes it covers.

### Within each story

Tests first (fail) → forms and value types → services (business rules) → controllers → templates,
CSS and JS → markup tests → the close-the-change task.

### Parallel opportunities

- Phase 2: T002-T007 (tests) together; then T009, T010, T011, T013, T014, T015, T016, T018 and T020
  together. T008 before T017 is not required, but T012 needs T011, and T019 needs T018.
- US1: T021-T023 together; T024, T028 and T029 alongside T025.
- US2: T030-T035 together; T037 and T038 together after T036.
- US4: T047-T049 together; T050, T053 and T054 together.
- US5: T057-T059 and T066 together; T061, T062 and T065 together.
- US7: T074-T079 together; T083, T084 and T088 together.
- US5/US6 (Change 2) and US7 (Change 3) can be built in parallel by two people once Change 1 is
  committed. They touch different files except `CustomerSessionFilter` (US7 only) and the web
  markup test lists (merge both).

## Parallel Example: User Story 1

```text
Task: "Write test/account/SignUpServiceTest.java …"          (T021)
Task: "Write test/account/SignUpConcurrencyTest.java …"      (T022)
Task: "Write test/account/SignUpPageTest.java …"             (T023)
# then
Task: "Create SignUpForm and SignUpResult …"                  (T024)
Task: "Create res/templates/account/signup.html …"           (T028)
Task: "Add the account form styles to site.css …"            (T029)
```

## Implementation Strategy

### MVP first (Change 1, F6)

1. Phase 1 → Phase 2 (all existing tests green after the security split).
2. US1 + US2: accounts that can sign up, log in, log out and lock → **stop and validate**.
3. US3 + US4: the reason customers want accounts (no retyping) → close Change 1 (T056).

### Incremental delivery

- **Change 2 (F7)**: My orders and the ownership check (T073).
- **Change 3**: the staff reset and "Choose a new password" (T090).

Each change is shippable alone and reported with its real `mvnw verify` line.

## Notes

- Baseline (T001, 2026-12-19, `master` at `0972eb0`): `Tests run: 661, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS.
- [P] = different files, no dependency on an unfinished task.
- Commit at the end of each change (T056, T073, T090) only; never commit a red build.
- If a task reveals a conflict between the spec, the plan, CLAUDE.md and `docs/REQUIREMENTS.md`,
  stop and ask (constitution Governance).
- T091 (2026-12-19): `AccountLoggingTest` runs sign-up, login (right, wrong, locked), detail save, a
  customer order, a staff reset and a new password over HTTP; the captured log holds
  `Customer account <id>` lines and the order number only. 3 tests, all pass.
- T092 (2026-12-19): `SampleDataTest` passes (3 tests) with `data.sql` unchanged.
- T093 (2026-12-19): quickstart §3-§6 run against a local H2 run in headless Chrome at 375 px
  (staff steps in a second browser): **37 of 37 checks match**; no code change needed.
  - Difference in the guide, not in the app: §3.4 locks Sara for 15 minutes, and §4.1 then logs in
    as Sara. The lock steps were run on a second account (`omar@example.com`), so §4 could go on;
    a hint was added to quickstart §3.4. Expected results unchanged.
  - SC-001, full cart to filled-in checkout after logging in: **1 tap** ("Go to checkout"), name and
    mobile filled in, nothing to type. Target met.
  - SC-001, first-time sign-up: the form needs 4 fields (address optional) and one button; the
    automated run took 1.8 s from opening the page to being logged in. **Not timed with a person**,
    so the "under 2 minutes" target is not measured here; it needs one hand-timed try.
  - The app log of the run held no email, password, mobile, name or address.
- T094 (2026-12-19), `/speckit-analyze` after implementation: 4 findings.
  - **Lighthouse** (T056, T073, T090): not run when those changes were committed. **Run afterwards on
    2026-12-19** (Lighthouse 12.8.2, local H2 run, phone and desktop settings). Pages: sign up, log in,
    checkout (visitor and customer), My account, My orders, an account order, Choose a new password,
    staff Customer passwords. Every page scored **accessibility 100**, **best practices 100** and
    **performance 100** on both settings. SEO was 91, and 54 on the account order page and the staff
    page. Two causes, neither from this feature:
    - no page has a `<meta name="description">` (shared layout, all features);
    - the account order page and staff pages are kept out of search engines on purpose (`noindex`, R16).
    One audit with no weight in the score flags the header cart button (from F2): its `aria-label`
    ("Cart: 1 item · 65.00 AED") does not contain its visible text. Not changed here. The staff
    question and the one-time password views can't be opened by a plain GET, so they were not audited.
  - **Markup tests** (T055, T072, T089): the new pages were not added to the page lists of
    `AccessibilityMarkupTest`, `LookAndFeelMarkupTest`, `PageStatesTest` and `SelfHostedAssetsTest`.
    The same rules are checked for every new page in `test/web/AccountPagesMarkupTest.java` (customer
    pages) and `StaffPagesMarkupTest` (staff pages): viewport and `lang`, labels, no inline styles,
    CSRF, local scripts, tokens.
  - **`../x` on an order address** (plan test plan "Own order only", T067): Spring Security's
    firewall refused it with 400, so it was not the identical 404 page. **Resolved (product owner,
    2026-12-19: make it 404):** `config/RejectedOrderAddressConfig` answers a refused `/orders/…` or
    `/account/orders/…` address with 404 and the same "Order not found." page; other refused addresses
    keep 400. `AccountOrderPageTest` expects 404, and `RejectedOrderAddressTest` compares the pages
    on a running server.
  - **SC-001 sign-up time** not timed with a person (see T093).
- Final `./mvnw verify` (2026-12-19, after the 404 change): `Tests run: 1037, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS.
