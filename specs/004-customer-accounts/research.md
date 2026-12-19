# Research: Customer Accounts and Order History (F6, F7)

**Date**: 2026-12-19 | **Spec**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md)

Every unknown from the Technical Context is settled here. Each decision says what was chosen, why,
and what else was considered. Names of classes are a guide for the tasks, not a promise.

---

## R1. Two logins on one site: two security filter chains

**Decision**: split today's single `SecurityFilterChain` into two beans in `SecurityConfig`:

1. `@Order(1)` **staff chain**, `securityMatcher("/admin", "/admin/**")`: exactly today's staff
   rules (staff provider, `/admin/login`, `/admin/logout`, ADMIN on everything, staff entry point,
   staff request cache). Behaviour unchanged.
2. `@Order(2)` **site chain** for every other address: today's public list, plus the new customer
   pages; `formLogin` at `/login` with the customer provider only; `logout` at `/logout`;
   `ROLE_CUSTOMER` on `/account/**`; `denyAll()` for anything not listed.

Both chains keep the default session-based context store, so **one browser session holds one
login**: a customer opening `/admin/**` is authenticated without ADMIN → 403 (F5 rule, already
tested with `@WithMockUser(roles = "CUSTOMER")`); staff opening `/account/**` have no CUSTOMER role →
403 (FR-019). Each chain has its own `ProviderManager` with no parent, so staff credentials can
never log in at `/login` and customer credentials can never log in at `/admin/login`.

**Rationale**: two login pages, two credential stores and two logout addresses are exactly what
separate chains are for; the staff rules are moved, not rewritten, so the F5 tests guard them.

**Alternatives considered**: one chain with two `formLogin` configurations (Spring allows only one
per chain); one shared provider that tries both stores (a customer email `admin` could then reach
the staff check, and the two lock rules would mix).

## R2. Passwords up to 64 characters in any alphabet vs. bcrypt's 72-byte limit

**Finding**: Spring Security 7.2's `BCrypt` refuses passwords longer than 72 bytes ("password
cannot be more than 72 bytes"; checked in `spring-security-crypto-7.2.0.jar`). F6 allows 64
characters and the spec counts letters of any alphabet; 64 Arabic letters are 128 bytes in UTF-8.
Older bcrypt code silently ignored bytes after 72, which breaks the edge case "two passwords that
differ only in their last character are different".

**Decision**: a small `CustomerPasswordHasher` hashes customer passwords as
`bcrypt(cost 12, Base64(SHA-256(UTF-8 password)))`. The input to bcrypt is always 44 ASCII bytes,
so every character counts and the limit is never reached. The **stored value is a standard bcrypt
hash** (`$2a$12$…`, 60 characters), so SEC-2 holds. The staff password keeps today's plain
`BCryptPasswordEncoder(12)`; nothing in F5 changes. The hasher is a plain component, not a
`PasswordEncoder` bean, so it cannot replace the staff encoder by accident.

**Rationale**: whole-password checking with no new library and no change to the F6 rule.

**Alternatives considered**: limit passwords to 72 bytes (changes the F6 rule and gives confusing
errors for non-English letters); Argon2 or PBKDF2 (SEC-2 says bcrypt; Argon2 needs a new library).
**Needs product-owner OK** (Complexity Tracking).

## R3. Login check, the 5-tries lock and the 24-hour temporary password

**Decision**: `CustomerLoginService.check(email, password)` holds every rule and returns
`Success(account) | Wrong | Locked`. `CustomerAuthenticationProvider` only adapts it to Spring
Security. Order of checks, in one transaction with the account row locked
(`SELECT … FOR UPDATE`):

1. Normalise the email (strip, lower case with `Locale.ROOT`). No account → run one bcrypt check
   against a fixed dummy hash (so the answer takes as long as for a real account) → `Wrong`.
2. `locked_until` in the future → `Locked`; the try is **not counted** and the lock is **not**
   made longer (Clarifications 2026-12-19).
3. `locked_until` in the past → clear it and set `failed_attempts` to 0 first.
4. Password matches and the account is not a temporary password past `temp_password_expires_at`
   → `failed_attempts = 0` → `Success`.
5. Otherwise (wrong password, or an expired temporary password) → `failed_attempts + 1`; at 5 →
   `locked_until = now + 15 min`, `failed_attempts = 0` → `Locked` (the 5th try already shows the
   lock message); else `Wrong`.

The row lock makes parallel wrong tries count one by one (no lost counts). Time comes from the
injected `Clock`, so tests use the existing `MutableClock`.

**Rationale**: the same rule shape as `StaffLoginGuard`, but kept in the `customer` row
(section 7 lists `failed attempts` and `locked until`), so a restart does not clear it (FR-015).

**Alternatives considered**: Spring's `AccountStatusUserDetailsChecker` with `isAccountNonLocked`
(does not count tries or end the lock by time on its own); counting in memory (lost on restart,
against FR-015).

## R4. Ending a customer's sessions after a staff reset

**Decision**: at login the session stores a **stamp**: the SHA-256 of the account's current password
hash, inside the `CustomerPrincipal` (`id`, `stamp`). On every request with a customer login,
`CustomerSessionFilter` (after Spring Security) asks `CustomerSessionService.decide(principal,
requestKind)`, which loads the account by id (a primary-key read) and compares stamps. **The rules
live in the service** (constitution Principle III); the filter only turns the answer
(`CONTINUE`, `END_AS_VISITOR`, `GO_TO_NEW_PASSWORD`, `EXPIRED`) into the HTTP response. A missing account or a different stamp → the session is invalidated and the
request continues **as a visitor** (an account page then goes to `/login`). When the customer
saves a new password themselves, their own session's stamp is updated, so only their **other**
sessions end.

**Rationale**: a reset changes the hash, so every other session ends on its next request with no
session registry and no new column. The stamp is a hash of a hash; the bcrypt hash itself never
sits in the session.

**Alternatives considered**: Spring's `SessionRegistry` with `expireNow()` (in memory, only works
with concurrent-session control switched on, and misses sessions from before a restart); a
`session_version` column (works, but section 7 would change again for no gain).

## R5. "Choose a new password" before anything else

**Decision**: the same `CustomerSessionService.decide` (applied by `CustomerSessionFilter`) handles
a logged-in account with `must_choose_new_password = true`. Whether a temporary password has
expired is one method, `CustomerAccount.temporaryPasswordExpired(now)`, used here and by the login
check (R3):

- temporary password past `temp_password_expires_at` → invalidate the session; a page request
  goes to `/login` (303), a fetch request gets 401;
- otherwise only these are let through: `GET`/`POST /account/new-password`, `POST /logout`, static
  files (`/css`, `/js`, `/fonts`, `/images`, `/favicon.ico`) and `/error`;
- any other page request → 303 to `/account/new-password` (a `GET` to a safe local path is
  remembered as "go on to" target, R7);
- any other **fetch** request → **409** with JSON `{"redirect": "/account/new-password"}`.
  `checkout.js` already follows `answer.redirect`; `cart.js` gets the same two lines.

**Rationale**: one place enforces FR-049 for every page, including the public menu and cart, so no
controller can forget it.

**Alternatives considered**: checks in each controller (easy to miss one); a separate
"half-logged-in" role (needs a second login step and more security config).

## R6. 30 minutes without activity

**Decision**: customers rely on the container session timeout that already exists
(`server.servlet.session.timeout=30m`, used for the F2 cart). Customer pages send no background
polling, so every request really is activity. A property test pins the value. The staff-only
`StaffActivityFilter` stays as it is.

**Rationale**: FR-018 says "30 minutes without a request from the customer", which is exactly the
container rule; no new code.

**Alternatives considered**: a customer version of `StaffActivityFilter` (only needed when a page
polls, which no customer page does).

## R7. Going back to the page the customer came from

**Decision**:
- **Refused account pages**: the site chain's request cache saves only non-fetch `GET /account/**`
  requests. After login (or sign-up, which shares the success step) the customer goes with 303 to
  that path and query only.
- **"Log in" / "Sign up" links** (header, checkout line, "already exists" link) carry
  `?from=<path>`. Only `/`, `/cart` and `/checkout` are accepted; anything else (full URLs, `//x`,
  `/orders/<uuid>`, `#anchors`) falls back to `/`. A private order link never goes into a query
  string (R-8).
- After "Choose a new password", the customer goes to the remembered target from R5, or `/`.

**Rationale**: an allow-list can never become an open redirect, and the list covers every place the
spec names.

**Alternatives considered**: the `Referer` header (not sent by every browser, and the site's
`same-origin` referrer policy is for privacy, not for navigation); any local path (still needs
careful checking against `//` and `\` tricks).

## R8. Sign-up and the shared field rules

**Decision**:
- Move the name, mobile and address checks out of `CheckoutService` into a shared
  `ContactDetailsRules` in `common` (same code, same messages). `CheckoutService` calls it; the 002
  checkout tests guard that nothing changed.
- `SignUpService.signUp(form)` checks every field (email: strip, lower case, at most 254
  characters, `^[^@\s]+@[^@\s]+\.[^@\s]+$`, no control characters; password: 10-64 **code points**,
  at least one `Character.isLetter` code point and one ASCII digit `0-9`, never stripped), then
  saves. A duplicate email is caught twice: a lookup before saving and the unique key on
  `customer.email` when two sign-ups race (the `DataIntegrityViolationException` becomes the
  "already exists" message).
- After saving, the controller logs the new customer in the normal way: a new session id (the cart
  moves with it), the context saved through the `SecurityContextRepository`, then 303 to the R7
  target.
- `@InitBinder` allows only `name`, `email`, `mobile`, `password`, `defaultAddress` (no role, id or
  stamp can be posted, FR-011).

**Rationale**: the spec says the sign-up and account fields follow 002 FR-005 to FR-007 word for
word; one shared rule set guarantees it.

**Alternatives considered**: copying the checks (two places to keep in step); Bean Validation
annotations (cannot express "letters of any alphabet with at least 2 letters" and the exact
messages as simply, and the project does not use it today).

## R9. Checkout for a logged-in customer

**Decision**:
- `GET /checkout`: when the payment-failure path (002) has its own prefill, that wins (it is this
  order's values). Otherwise, for a logged-in customer, the form is filled from the account
  (`defaultAddress` may be empty). The payment method starts on "Cash on delivery", as for guests.
- `OrderService.placeOrder(cart, form, baseUrl, customerId)`: `customerId` is the logged-in
  account's id or `null`; it is written to `customer_order.customer_id` in the same transaction.
  The account's details are never changed by checkout (FR-022).
- Visitors see the line "Have an account? Log in" (link `/login?from=/checkout`) above the form;
  logged-in customers do not.

**Rationale**: smallest change to the 002 code; the link is decided at the moment of placing
(FR-023), so a card order stays linked even if the session ends while the customer is on Stripe.

## R10. "My orders" list

**Decision**:
- `AccountOrderService.list(customerId, pageText)`: page text that is not a number, 0 or negative
  → page 1; past the last page → last page (same helper as the staff list).
- One query for the page: `WHERE customer_id = ? ORDER BY created_at DESC, id DESC`, 10 rows. One
  grouped query for the item counts of those 10 orders (`SUM(quantity) … GROUP BY order_id`).
- New index `ix_order_customer (customer_id, created_at, id)`.

**Rationale**: two short queries whatever the page; ids grow with order numbers (`FB-%04d` comes
from the id), so `id DESC` gives "higher order number first" for orders in the same second.

## R11. Opening one order from the account

**Decision**: `GET /account/orders/{orderNumber}`.
- The path value must match `^FB-\d{4,9}$` before any query.
- The only query is `findByOrderNumberAndCustomerId(number, loggedInId)`: the ownership check
  is part of the query itself.
- Every miss throws the existing `OrderNotFoundException`. The existing advice then shows the
  same "Order not found." page with 404, for another customer's order, a guest order, an unknown
  number and a malformed value alike.
- The private link `/orders/{publicId}` is not touched.

**Rationale**: no code path can load another customer's order and then forget to check it.

## R12. Customer status labels and "Payment failed"

**Decision**: one method, `CustomerStatusLabel.of(order)`:
- a CARD order that is CANCELLED and not paid → "Payment failed";
- every other order → the 002 label from `OrderStatus.customerLabel()`.

It is used by "My orders" and the account order page. The 002 confirmation page behind the private
link stays as it is (spec FR-031, FR-033).

## R13. Staff reset of a customer password

**Decision**: under the staff chain (ADMIN), in the `admin` package:
- `GET /admin/customers/reset`: the email form.
- `POST /admin/customers/reset/lookup`: a POST, so the email never appears in a URL, history or
  access log. It answers with the question "Reset the password for sara@example.com?" (Yes form, No
  link), or "No customer account has this email."
- `POST /admin/customers/reset` (email + CSRF): `CustomerPasswordResetService.reset(email)` locks
  the row, makes a 12-character password from `SecureRandom` and saves the hash. It also sets
  `must_choose_new_password`, sets `temp_password_expires_at = now + 24 h` and clears the lock and
  the count.
  - The temporary password uses the alphabet `A-Z a-z 2-9` without `I l O o 0 1`, so it is easy to
    read out on the phone, and always has at least one letter and one digit.
  - **Plain path**: the temporary password goes into a one-time flash attribute, then 303 to
    `GET /admin/customers/reset/done`, which shows it once with `Cache-Control: no-store`. A
    reload shows the form again, not the password, and never resets again.
  - **Fetch path** (`admin.js`): the lookup opens the same `<dialog>` as the order cancel. "Yes"
    posts in the background and the answer JSON carries the text, which is shown in the page.
- Logs hold the account id and "password reset" only.

**Rationale**: matches the F5 patterns (question, dialog, PRG, fetch + plain) and the spec edge
cases for reload and Back. The temporary password sits in server memory only between the POST and
the next GET.

**Alternatives considered**: show the password in the POST answer itself (a reload would post
again and reset a second time); look up with `GET ?email=` (the email ends up in logs and history).

## R14. Header links at 375 px and 1280 px

**Decision**: from 640 px the header shows the links inline ("Log in", "Sign up" or "My orders",
"My account", "Log out" as a POST form with CSRF). Below 640 px they sit in a `<details>`
disclosure labelled "Account" next to the cart button, which needs no JavaScript and keeps every
tap target at 44 px or more. A `@ControllerAdvice` (`AccountHeaderAdvice`) adds `customerLoggedIn`
to every non-staff page. Staff pages keep their own header.

**Rationale**: brand + 3 links + cart button do not fit in 375 px without sideways scrolling
(USE-1); `<details>` works with JavaScript off.

## R15. Account details saved in the background

**Decision**:
- **Fetch path** (`account.js`): `POST /account` with `X-Requested-With: fetch` and the CSRF
  token.
  - Valid → 200 with JSON `{saved, message, name, mobile, defaultAddress}`; the page shows "Your
    details are saved." in a `role="status"` region that does not move the page.
  - Invalid → 422 with `fieldErrors`; errors go under their fields, the first wrong field gets
    focus, nothing is saved.
- **Plain path**: valid → 303 `/account` with the flash message; invalid → 200 with the errors and
  the typed values.

Sign-up, login, logout and "Choose a new password" are plain form posts only. They move to another
page anyway, so a background request would add code without helping the customer.

## R16. Logs and privacy

**Decision**: customer logins, locks, sign-ups, detail saves, resets and new passwords are logged
with the internal account id only. The email typed, passwords, temporary passwords, mobiles and
addresses are never logged (FR-037, PRI-3). `CustomerAccount.toString()` prints the id only.
Account pages send `Cache-Control: no-store`, so Back after logout does not show them from the
browser's cache.

## R17. Database

**Decision**:
- **H2**: `ddl-auto=create-drop` builds the `customer` table from the entity.
- **MySQL**: `db/mysql/schema.sql` gains `CREATE TABLE customer` (before `customer_order`), the
  foreign key `fk_order_customer`, and `ix_order_customer`.
- For a database made before F6, a commented `ALTER TABLE` block shows the steps, as F5 did for
  its index.
- Full DDL in [data-model.md](data-model.md#mysql-schema-additions).

## R18. Sample data

**Decision**: `data.sql` gets **no** sample customer accounts and no orders. A sample account would
need its password written down in the repository or the quickstart (SEC-1 spirit), and signing up
takes seconds. The existing sold-out (Hawawshi) and hidden (Fatta) dishes stay; `SampleDataTest`
keeps checking them.
