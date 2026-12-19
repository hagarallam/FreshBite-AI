# Implementation Plan: Customer Accounts and Order History (F6, F7)

**Branch**: `004-customer-accounts` (spec directory name; no git branch created, work is on
`master`) | **Date**: 2026-12-19 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/004-customer-accounts/spec.md`

## Summary

Customers can sign up, log in at `/login` and log out. Their checkout is filled in, they edit their
name, mobile and default address, and "My orders" shows only the orders they placed while logged
in. Guest checkout is unchanged. Staff can reset a forgotten password from a staff page; the
customer must then choose their own password.

**How it is built**:

- **Two security filter chains** (R1): the F5 staff chain moves unchanged into its own bean for
  `/admin/**`, and a site chain handles everything else with its own customer login. One session
  holds one login, so a customer gets 403 on `/admin` and staff get 403 on `/account`.
- **Business rules** live in new services in a new `account` package:
  - `SignUpService`: sign-up checks and saving;
  - `CustomerLoginService`: password check, the 5-tries/15-minutes lock in the `customer` row, the
    24-hour temporary password;
  - `AccountService`: account details;
  - `AccountOrderService`: "My orders", owned-order lookup, the "Payment failed" label;
  - `NewPasswordService`: "Choose a new password".

  `CustomerPasswordResetService` (staff reset) goes in `admin`. Name, mobile and address rules
  move from `CheckoutService` into a shared `ContactDetailsRules`, so sign-up, account and checkout
  give the same messages (R8).
- **Passwords** are stored as `bcrypt(Base64(SHA-256(password)))`, so all 64 characters in any
  alphabet count. Spring Security 7.2's bcrypt refuses passwords over 72 bytes (R2).
- **`CustomerSessionService`** decides, and **`CustomerSessionFilter`** applies, a check of every
  logged-in request against the account row (R4, R5):
  - a staff reset ends the account's other sessions;
  - an account waiting for a new password can only reach "Choose a new password" (fetch requests
    get a 409 with a redirect);
  - an expired temporary password ends the session.
- **Ownership is part of the query**: `findByOrderNumberAndCustomerId`. Every miss gives the
  existing "Order not found." 404 page (R11).
- **Checkout**: the form is filled from the account, and `customer_id` is written when the order is
  placed. Visitors see "Have an account? Log in" (R9).
- **Pages** reuse the design tokens. Below 640 px the header puts the account links in a
  `<details>` "Account" menu (R14).
- **JavaScript**: `account.js` saves the account details with `fetch` and CSRF (R15). `admin.js`
  gets the reset question dialog (R13). `cart.js` follows a `redirect` answer (R5).

  Every form also works as a plain post with a 303 redirect, and no redirect contains `#`.

## Technical Context

**Language/Version**: Java 21 (`--release 21`; the local JDK is 22, see
[quickstart](quickstart.md#prerequisites)).

**Primary Dependencies**: Spring Boot 4.2.0 starters already in `pom.xml` (`webmvc`, `thymeleaf`,
`data-jpa`, `security`, the test starters with `spring-security-test`). bcrypt and SHA-256 come from
Spring Security's crypto module and the JDK. **No new library.**

**Storage**:
- H2 in memory (default profile, local runs and tests); MySQL 8.4 in the `mysql` profile
  (`ddl-auto=validate`, `${FRESHBITE_DB_PASSWORD}`).
- **New table `customer`** (section 7, with the two fields added on 2026-12-19).
- `customer_order.customer_id` gets a foreign key and the index `ix_order_customer`
  ([data-model.md](data-model.md)).
- Sessions stay in memory (one copy of the site in version 1).

**Testing**:
- JUnit 5, AssertJ, MockMvc with `spring-security-test` (`csrf()`, `user()`), and
  `@SpringBootTest` on H2 for row locks and races.
- The existing `MutableClock` for the 15-minute lock and the 24-hour expiry.
- Every test has a plain-language `@DisplayName`.
- **Both the plain-form and the fetch path** are tested for every POST that has both: account
  save, staff lookup and reset, checkout for a customer, and the 409 redirect while a new password
  is needed.
- Gate: `mvnw verify`.

**Target Platform**: Linux or Windows server with JDK 21+ and embedded Tomcat. Customers use phones
(from 375 px) and laptops (1280 px).

**Project Type**: server-rendered web application, one Maven module, packaged by feature.

**Performance Goals**:
- F6 and F7 state no number. Targets: "My orders" and an account order page answer in under 1 s
  with 10,000 orders in the database, 1,000 of them one customer's (`AccountOrdersLoadTest`).
- A login takes one bcrypt check (cost 12, about a quarter of a second), the same for a known and an
  unknown email.
- PERF-1 (menu) and PERF-2 (place order) must not get slower; the filter adds one primary-key read
  per request **only for logged-in customers**.

**Constraints**:
- Exact messages from F3/F6/F7 ([data-model.md](data-model.md#exact-messages-used-by-this-feature)).
- No secrets in files (SEC-1); bcrypt hashes only (SEC-2); CSRF on every form, logout included
  (SEC-3); ownership check on the server (SEC-4); server-side checks on every field (SEC-6).
- No emails, passwords, mobiles or addresses in logs (PRI-3).
- 375 px with no sideways scrolling; inputs at least 48 px; tap targets at least 44 px; tokens only;
  no inline styles; no `#anchor` redirects; `prefers-reduced-motion` respected.

**Scale/Scope**:
- A few hundred customers, a few hundred orders a day.
- New pages: 6 customer pages (sign-up, login, account, my orders, account order, choose a new
  password) and 3 staff reset views. Changed: header, checkout.
- 15 new routes and 2 changed (checkout) ([contracts/account-routes.md](contracts/account-routes.md)).

**Unknowns**: none left. Every decision is in [research.md](research.md) (R1-R18).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Pre | Post |
|---|---|---|---|
| **I. Security and Privacy** | **Access**: deny by default stays in both chains. `/account/**` needs CUSTOMER, `/admin/**` needs ADMIN, and each login has its own provider with no parent, so neither can log in through the other (R1). **Passwords**: bcrypt hashes only (R2), never shown, logged or kept after an error. **Login**: the same message and the same timing for a wrong password and an unknown email; the lock is kept in the row and not extended (R3). **Sessions**: a new session id at login; a reset ends other sessions (R4); idle 30 min (R6). **Ownership**: in the query, with the same 404 for every miss (R11, SEC-4). **Input**: every field checked on the server; only allowed fields are bound (R8). **Redirects**: allow-list only (R7). **CSRF** on every form. **Privacy**: logs hold account ids only; the reset lookup uses POST, so emails never appear in URLs; `no-store` on account and reset pages (R13, R16). | ✅ | ✅ |
| **II. Tested Quality** | The [test plan](#test-plan) maps every acceptance scenario, FR, edge case, F6/F7 "When it goes wrong" line and clarification to a named test, plain and fetch paths both. Done = `mvnw verify` green and the real summary line reported. No existing test is removed or weakened (see [Approvals](#approvals-needed-before-implementation) item 3). | ✅ | ✅ |
| **III. Simplicity, fixed stack** | No new library. Rules only in `*Service` classes; controllers translate HTTP. Not built: reset by email, social login, "Order again", PDF invoices, customer-side cancel, account deletion, email or password change in "My account", a saved cart. One spec ships as **three changes**, one feature each ([Delivery order](#delivery-order)). | ✅ | ✅ |
| **IV. Dubai locale** | Times through `DubaiTime`, money through `AedFormat`, mobiles through the R-2 rule (saved `+9715…`). English only. Mobile-first: the header menu below 640 px, order rows as cards on phones, labels on every input. | ✅ | ✅ |
| **V. Order and payment integrity** | Checkout still places the order, reduces stock and empties the cart in one transaction. The only addition is `customer_id`, written in that same transaction (R9). Order copies (name, price, delivery details) are never changed by account edits (R-5, FR-027). Card orders: no change to payment confirmation; the "Payment failed" label is display only (R12). | ✅ | ✅ |
| **VI. Experience, look and feel** | Same tokens and components. Errors appear under each field with a red border, and focus goes to the first wrong field. "Your details are saved." appears in a `role="status"` region without moving the page. The reset question reuses the F5 `<dialog>`. Everything works with JavaScript off. No `#anchor`. Reduced motion respected. **Visual check**: screenshots at 375/1280 px and Lighthouse ≥ 90 ([quickstart §7](quickstart.md#7-visual-check-375-px-and-1280-px)). | ✅ | ✅ |
| **Workflow** | Spec, plan and design live in `specs/004-customer-accounts/`. All agreed texts were added to `docs/REQUIREMENTS.md` (sections 2, 3.2, F3, F6, 7) on 2026-12-19 and committed as `0972eb0`. Requirements, spec and CLAUDE.md agree. | ✅ | ✅ |

**Result**: passes. Three trade-offs are written down in [Complexity Tracking](#complexity-tracking);
the product owner approved them on 2026-12-19.

## Approvals needed before implementation

**All approved by the product owner on 2026-12-19** (items 1-5 and the Complexity Tracking
trade-offs). Item 1 is done: the requirements changes are committed on their own as `0972eb0`.

1. **Commit the `docs/REQUIREMENTS.md` changes of 2026-12-19 on their own, first.** Two of those
   texts were my proposals and have not been confirmed explicitly:
   - "No customer account has this email."
   - "Temporary password for sara@example.com: [password]. Read it to the customer now. It is
     shown only once and works for 24 hours."
2. **Spec correction made while planning**: a logged-in customer's checkout now starts on "Cash on
   delivery", the same as for guests (US3 #1, FR-021). The spec had said "no payment method chosen",
   which contradicted the existing F3 checkout.
3. **Existing tests are only added to, never weakened.**
   - `SecurityConfig` is split into two chains; every F5 access test must still pass unchanged.
   - The checkout tests guard the move of the name, mobile and address rules into
     `ContactDetailsRules`.
   - The markup tests (`AccessibilityMarkupTest`, `LookAndFeelMarkupTest`, `DesignTokensTest`,
     `PageStatesTest`, `SelfHostedAssetsTest`) get the new pages added to their lists.
4. **Screen text** that is not in the requirements (headings, labels, buttons, the header's
   "Account" menu, the staff link "Customer passwords"): see the
   [list](contracts/account-routes.md#screen-text-not-in-the-requirements).

## Project Structure

### Documentation (this feature)

```text
specs/004-customer-accounts/
├── spec.md
├── plan.md               # this file
├── research.md           # Phase 0: decisions R1-R18
├── data-model.md         # Phase 1: customer table, login states, field rules, messages, DDL
├── quickstart.md         # Phase 1: build, run, by-hand checks, screenshots
├── contracts/
│   └── account-routes.md # Phase 1: routes, access, plain and fetch results, screen text
├── checklists/
│   └── requirements.md
└── tasks.md              # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
docs/REQUIREMENTS.md                       # 2026-12-19 additions (Approvals item 1: own commit, first)
src/main/java/com/freshbite/
├── config/
│   └── SecurityConfig.java                # split: staffChain (@Order 1, /admin/**, unchanged rules)
│                                          #        siteChain (@Order 2, /login, /logout, /account/** CUSTOMER)
├── common/
│   ├── UserMessages.java                  # + F6/F7 texts (data-model "Exact messages")
│   ├── ContactDetailsRules.java           # NEW: name, mobile, address rules moved from CheckoutService
│   ├── SafeReturnPath.java                # NEW: allow-list for ?from= (R7)
│   └── PageNumbers.java                   # moved from AdminOrderService.parsePage: "abc/0/-1 → 1" (F5 tests guard it)
├── order/
│   ├── CheckoutService.java               # uses ContactDetailsRules (behaviour unchanged)
│   ├── CheckoutController.java            # prefill from the account; passes customerId; login line flag
│   ├── OrderService.java                  # placeOrder(..., Long customerId)
│   ├── CustomerOrder.java                 # customerId set at creation; @Index ix_order_customer
│   └── CustomerOrderRepository.java       # + findByCustomerId(Pageable), itemCounts(ids),
│                                          #   findByOrderNumberAndCustomerId
├── account/                               # NEW (F6, F7)
│   ├── CustomerAccount.java               # entity, table customer
│   ├── CustomerAccountRepository.java     # findByEmail, findByIdForUpdate, findByEmailForUpdate
│   ├── CustomerPasswordHasher.java        # bcrypt(Base64(SHA-256)) (R2)
│   ├── CustomerPrincipal.java             # (id, stamp) in the session (R4)
│   ├── SignUpService.java, SignUpForm.java, SignUpResult.java
│   ├── CustomerLoginService.java          # check(): Success | Wrong | Locked (R3)
│   ├── CustomerAuthenticationProvider.java
│   ├── CustomerLoginFailureHandler.java   # message + typed email → 303 /login
│   ├── CustomerLoginSuccessHandler.java   # saved request → ?from= → / (R7)
│   ├── CustomerSessions.java              # logIn(): new session id + context saved (sign-up, new password)
│   ├── CustomerSessionService.java        # decide(): CONTINUE | END_AS_VISITOR | GO_TO_NEW_PASSWORD | EXPIRED (R4, R5)
│   ├── CustomerSessionFilter.java         # applies decide() to the HTTP answer; no rules of its own
│   ├── AccountService.java, AccountForm.java, AccountUpdateResult.java
│   ├── NewPasswordService.java
│   ├── AccountOrderService.java           # list, owned order, CustomerStatusLabel (R10-R12)
│   ├── AccountOrderRow.java, AccountOrdersPage.java
│   ├── AccountHeaderAdvice.java           # customerLoggedIn on non-staff pages
│   ├── SignUpController.java, CustomerLoginController.java
│   ├── AccountController.java             # /account (plain + fetch), /account/new-password
│   └── AccountOrderController.java        # /account/orders, /account/orders/{orderNumber}
└── admin/
    ├── CustomerPasswordResetService.java  # find, reset, temporary password (R13)
    └── CustomerResetController.java       # /admin/customers/reset[...] (plain + fetch)
src/main/resources/
├── db/mysql/schema.sql                    # + customer, fk_order_customer, ix_order_customer, one-off notes
├── templates/
│   ├── layout.html                        # header account links; <details> "Account" below 640 px
│   ├── checkout.html                      # "Have an account? Log in" line for visitors
│   ├── order/fragments.html               # NEW: order lines + facts shared by the confirmation and account pages
│   ├── order/confirmation.html            # uses the fragments (output unchanged)
│   ├── account/signup.html, login.html, account.html, orders.html, order.html, new-password.html
│   └── admin/customer-reset.html, customer-reset-question.html, customer-reset-done.html
└── static/
    ├── css/site.css                       # + account menu, auth forms, order-history rows/cards, status region
    └── js/account.js (NEW), admin.js (+ reset dialog), cart.js (+ follow {redirect})
src/test/java/com/freshbite/
├── account/…                              # see Test plan, incl. CustomerSessionServiceTest, CustomerSessionFilterTest
├── admin/CustomerReset*Test.java, CustomerPasswordResetServiceTest.java
├── common/ContactDetailsRulesTest.java, SafeReturnPathTest.java
├── order/…                                # checkout for customers, repository queries
└── web/…                                  # markup tests extended to the new pages; new AccountHeaderTest,
                                           #   CartScriptTest, MySqlSchemaFileTest
```

**Structure Decision**: one Maven module, packaged by feature. A new sibling package `account`
joins `menu`, `cart`, `order`, `payment` and `admin`. The staff reset sits in `admin` because it is
a staff page, but it uses `CustomerAccountRepository` and `CustomerPasswordHasher` from `account`.
Nothing existing is renamed. The only moves are the contact-detail rules and the page-number helper
(into `common`) and the order page fragments; existing tests guard all three.

## Delivery order

One spec, **three changes**, one feature each (CLAUDE.md), each ending with `mvnw verify` and its
real summary line:

0. **Docs**: commit the `docs/REQUIREMENTS.md` additions of 2026-12-19 on their own (Approvals
   item 1).
1. **Change 1, F6 (Stories 1-4)**:
   1. `ContactDetailsRules` move (checkout tests green);
   2. `customer` table, hasher, `SignUpService`, login service and lock, two security chains,
      `CustomerSessionFilter` (stamp check only), header;
   3. the checkout prefill, `customer_id` and the "Have an account? Log in" line;
   4. "My account" (plain + fetch);
   5. markup tests, visual check and screenshots for these pages.
2. **Change 2, F7 (Stories 5-6)**: queries and index, `AccountOrderService`, the two pages, the
   order fragments, the load test, the visual check.
3. **Change 3, staff reset and new password (Story 7)**: `CustomerPasswordResetService`, the staff
   pages and dialog, the forced "Choose a new password" step in `CustomerSessionFilter`, the
   24-hour expiry in the login check, `cart.js` redirect handling, the visual check.

## Test plan

Every test has a plain-language `@DisplayName`. ✱ = exact message asserted. P = plain-form path,
F = fetch path.

| Area | Test class | Cases |
|---|---|---|
| Shared rules | `ContactDetailsRulesTest` (+ existing `CheckoutValidationTest` unchanged) | ✱ The 002 name, mobile and address cases moved as they are; sign-up and checkout give identical messages for the same input |
| Sign-up rules | `SignUpServiceTest` | F6 example accepted; email stored lower case and stripped; ✱ `sara@`, `sara.example.com`, empty, 255 characters, a space inside, a control character → invalid; ✱ duplicate in any case → already exists; ✱ password `fresh2026` (9), `freshbitekitchen` (no digit), `2026202620` (no letter), 65 characters → weak; 10 and 64 accepted; `سارة٢٠٢٦abc1` (Arabic letters + digit) accepted; Arabic-Indic digits alone do not count as a number; spaces kept; ✱ name/mobile/address F3 messages; blank address → none; several wrong at once → every error, nothing saved; stored hash is bcrypt (`$2a$12$`, 60 chars) and not the password; two passwords differing only in the 64th character are different (R2) |
| Sign-up race | `SignUpConcurrencyTest` | `@RepeatedTest(5)`: two sign-ups with the same email at once → exactly one account; ✱ the other gets "already exists" |
| Sign-up pages | `SignUpPageTest` | **P**: valid → 303 to `from` target, logged in (session holds `CustomerPrincipal`), session id changed, cart kept; ✱ errors → 200 under fields, `aria-invalid`, first wrong field `autofocus`, values kept, password field empty; `role=ADMIN`/`id` parameters ignored (FR-011); logged in → 303 `/account`; no CSRF → 403; `from=https://evil.example`, `//evil`, `/orders/<uuid>` → `/` |
| Login rules | `CustomerLoginServiceTest` | Right password → success, count 0; ✱ wrong → Wrong; unknown email → Wrong (and a bcrypt check still runs); 4 wrong → open; ✱ 5th → Locked; locked + right → Locked; tries during the lock do not change `locked_until` (10:00 lock, tries 10:05 and 10:14, open at 10:15); 3 wrong then right → count 0; another account unaffected; temporary password at 23:59 after reset → success; ✱ at 24:00 → Wrong and counted; count and lock survive a fresh context load (stored in the row) |
| Login race | `CustomerLoginConcurrencyTest` | 10 parallel wrong tries → locked, no lost counts |
| Login pages | `CustomerLoginPageTest` | **P**: `/login` correct → 303 `/`, or the saved `/account/orders`, or `from=/checkout`; ✱ wrong password and unknown email give **identical** status and body; typed email kept, password empty; ✱ lock message; session id changes; logout → session ended, cart empty, 303 `/`; no CSRF on login or logout → 403; staff credentials at `/login` → ✱ wrong; customer credentials at `/admin/login` → ✱ "Wrong username or password."; customer wrong tries do not move the staff lock and the reverse |
| Access | `AccountAccessTest` | Visitor: `/account`, `/account/orders`, `/account/orders/FB-0001`, `/account/new-password` → login, then lands on that page; visitor fetch `POST /account` → 401; staff → 403 on `/account/**`, `/signup`, `GET /login`; customer → 403 on every `/admin` route (GET and POST, the F5 rule now with a real customer login); unknown `/account/x` → 404 for a customer; `/`, `/cart`, `/checkout`, `/orders/{publicId}` still public for all; account pages send `Cache-Control: no-store` |
| Session rules | `CustomerSessionServiceTest` (every decision, with `MutableClock`) + `CustomerSessionFilterTest` (the HTTP answers) | Stamp changed by a reset → next request as visitor (account page → login, menu → shown as visitor); own new password keeps own session, ends the other; account removed from the DB (test only) → treated as visitor; while a new password is needed: menu, cart, checkout, `/account/orders` → 303 `/account/new-password`; cart add fetch → 409 `{"redirect":…}`; `/logout` and static files allowed; expired temporary password → session ended, page → `/login`, fetch → 401 |
| Idle timeout | `ApplicationPropertiesTest` (+1 case) | `server.servlet.session.timeout` is 30 minutes (FR-018, R6) |
| Checkout | `CheckoutAccountTest` | **P+F**: logged-in GET → name, `+971…`, default address filled, Cash on delivery selected, no log-in line; no default address → address empty; visitor → ✱ line "Have an account? Log in" with `/login?from=/checkout`; customer order (cash and card) → `customer_id` set; guest order → null; changed address used for the order and the account unchanged; ✱ wrong field → F3 message, no order; the payment-failure prefill still wins over the account values |
| Account details | `AccountServiceTest`, `AccountPageTest`, `AccountFetchTest` | Rules: mobile `0507654321` → `+971507654321`; blank address → none; ✱ each F3 message; all-or-nothing; orders keep their own details (FR-027); email cannot be changed (extra `email` ignored); `<b>` in a saved name or address is shown as text (FR-038). **P**: valid → 303 `/account`, ✱ "Your details are saved." once; ✱ errors → 200 with values kept. **F**: 200 JSON with ✱ message and saved values; ✱ 422 `fieldErrors`, nothing saved; no CSRF → 403; visitor → 401 |
| My orders | `AccountOrderServiceTest`, `AccountOrdersPageTest` | Sara's FB-0004, FB-0009, FB-0012 → listed FB-0012, FB-0009, FB-0004 (F7 example); another customer's and guest orders never listed, including a guest order with Sara's mobile placed before and after she signed up; 25 → 10/10/5; `abc`, `0`, `-1` → 1; `99` → last; same second → higher number first; row: number, `18 Dec 2026, 13:30 Dubai time`, "3 items"/"1 item", `160.00 AED`, labels for every status, `Paid`/`Not paid`; ✱ unpaid cancelled card → "Payment failed"; paid cancelled card → "Cancelled" + Paid; ✱ empty → "You have no orders yet." with a menu link; `<b>` in an address escaped |
| Own order only | `AccountOrderPageTest` | Own order → lines, copied prices, total, payment, label, time, delivery details as stored on the order; ✱ another customer's order, a guest order, `FB-9999`, `FB-12`, `12`, `FB-0007x`, `../x` → **identical** 404 "Order not found." page; the private link still opens for anyone; a status change shows on reload ("Being prepared"); `<b>` in the stored name or address is shown as text (FR-038) |
| Staff reset rules | `CustomerPasswordResetServiceTest` | Reset → 12 characters from the readable alphabet with ≥ 1 letter and ≥ 1 digit, passes the F6 rule; hash changed; flag set; expiry = now + 24 h; lock and count cleared; name/email/mobile/address/orders unchanged; ✱ unknown email → not found, nothing changes; two resets → only the second password works; no stored column holds the plain temporary password (SC-012) |
| Staff reset pages | `CustomerResetPageTest`, `CustomerResetFetchTest` | **P**: lookup → ✱ question with the email; ✱ unknown → "No customer account has this email."; Yes → 303 `/done` showing ✱ the one-time text; reload `/done` → 303 form and no password; No link changes nothing; `no-store` headers. **F**: lookup JSON found/not found; reset JSON with ✱ text; visitor → 401; customer → 403; no CSRF → 403 |
| New password | `NewPasswordServiceTest`, `NewPasswordPageTest` | Valid → hash replaced, flag off, expiry cleared, the temporary password no longer works, 303 to the remembered target with the cart kept; ✱ weak → F6 message; ✱ same as temporary → "Choose a password different from the temporary one."; when not needed → 303 `/account`; expired while on the page → session ended, `/login`; `cart.js` handles 409 `redirect` (markup/JS test checks the code path exists) |
| Logs | `AccountLoggingTest` | Captured logs during sign-up, login (right, wrong, locked), detail save, reset, new password and a customer order contain the account id only: no email typed, password, temporary password, mobile or address |
| Speed | `AccountOrdersLoadTest` | 10,000 orders (1,000 Sara's): page 1, last page and an order page each under 1 s |
| Markup and look | `AccessibilityMarkupTest`, `LookAndFeelMarkupTest`, `DesignTokensTest`, `PageStatesTest`, `SelfHostedAssetsTest`, `StaffPagesMarkupTest` | New pages: viewport meta, `lang="en"`, a label with `for` on every input, `autocomplete` (`email`, `new-password`, `current-password`, `name`, `tel`, `street-address`), no `style=""`, scripts local and deferred, `role="status"` regions, `<details>` menu with a `<summary>`, CSS only `var(--fb-…)`, inputs ≥ 48 px, buttons ≥ 44 px, reduced-motion block covers new animations; staff header has the new link |
| Schema | `MySqlSchemaFileTest` (new; no schema test exists yet) | Reads `db/mysql/schema.sql` as text: `customer` with every column of the entity, `uq_customer_email`, `ck_customer_failed`, `fk_order_customer`, `ix_order_customer`, and `customer` created before `customer_order` |
| Sample data | `SampleDataTest` (001) | Unchanged: at least one sold-out and one hidden dish; no customers, no orders |

Automated tests cover every rule that can be read from the HTML, CSS, JSON, database and logs. How
the pages really look at 375 px and 1280 px, the header menu, the dialog focus and the Lighthouse
score are checked with the browser checker kept outside the repository, or by hand. A task in each
change records the results and saves the screenshots in `docs/screenshots/`
([quickstart §7](quickstart.md#7-visual-check-375-px-and-1280-px)).

## Complexity Tracking

| Item | Why needed | Simpler alternative rejected because |
|---|---|---|
| Customer passwords are pre-hashed with SHA-256 before bcrypt (R2) | Spring Security 7.2's bcrypt refuses passwords over 72 bytes, and F6 allows 64 characters in any alphabet (up to 256 bytes). The stored value is still a standard bcrypt hash (SEC-2) | Capping passwords at 72 bytes changes the F6 rule; Argon2 needs a new library and SEC-2 names bcrypt. **Approved 2026-12-19.** |
| `CustomerSessionService`, through `CustomerSessionFilter`, reads the account row on every request of a logged-in customer (R4, R5) | It is the only way a staff reset can end sessions at once, and the only place that cannot be skipped for the "Choose a new password" rule | A session registry is in memory and needs extra security configuration; checks in each controller can be forgotten. Cost: one primary-key read, customers only. **Approved 2026-12-19.** |
| The temporary password sits in a one-time flash attribute between the reset POST and the next GET (R13) | Showing it in the POST answer would let a reload reset the password again | Asking staff to note it before confirming is not possible: it does not exist yet. **Approved 2026-12-19.** |
| The visual check at 375/1280 px and Lighthouse use the headless-Chrome checker kept outside the repository, as in 001-003 | Adding a browser-test library needs SEC-8 approval | **Already accepted for 001-003.** |
