# Research: Checkout and Card Payment (F3, F4)

**Date**: 2026-12-18 | **Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md)

Each decision gives what was chosen, why, and what else was considered. Decisions from
`specs/001-menu-and-cart/research.md` (R1-R13) still apply: Spring Boot 4.2, Java 21 built with
JDK 22 (`--release 21`), no validation starter (rules in `*Service`), no migration tool (MySQL
schema applied by hand), plain JavaScript with `fetch` + CSRF and a plain-form fallback.

---

## R1. Stripe library and version

- **Decision**: add `com.stripe:stripe-java` **35.0.0** (the newest stable release on Maven
  Central, checked 2026-12-18; 35.1.0 is only a beta). Use the instance client `StripeClient`
  (not the global `Stripe.apiKey`), so tests can point it at a local stub server and the key is
  never global state.
- **Rationale**: the Stripe Java library with Stripe Checkout is part of the fixed stack
  (constitution Principle III, REQUIREMENTS section 8). It is still a **new dependency in
  `pom.xml`**, and CLAUDE.md and SEC-8 require the product owner's OK with a written reason
  before it is added. The written reason is in [plan.md](plan.md#approvals-needed-before-implementation).
- **Alternatives considered**: calling the Stripe REST API with the JDK `HttpClient` (no
  library). It was rejected because webhook signature checks, API versioning and error types
  would all be hand-written security code, and the stack names the Stripe library anyway.
- **To check at implementation**: the exact builder methods on `StripeClient` for the API base
  URL, the timeouts and the network retries. If 35.0.0 has no API base override, the stub-server
  tests in R14 use the library's `HttpClient` hook instead.
- **Settled at implementation (2026-12-18)**: 35.0.0 has `StripeClient.builder()` with
  `setApiBase`, `setConnectTimeout`, `setReadTimeout` and `setMaxNetworkRetries`; the stub-server
  tests use `setApiBase`. Card only is `SessionCreateParams.Builder.addAllowedPaymentMethodType(CARD)`
  (sent as `allowed_payment_method_types[0]=card`); 35.0.0 has no `addPaymentMethodType` on that
  builder.

## R2. One payment port, two implementations

- **Decision**: a `PaymentGateway` interface in `payment` with three operations:
  - `createCheckout(order)` returns `{sessionId, redirectUrl}`;
  - `status(sessionId)` returns `PAID`, `OPEN` or `CLOSED`;
  - `expire(sessionId)` stops the session so it can never be paid.

  Two implementations:
  - `StripePaymentGateway` is active when `FRESHBITE_STRIPE_SECRET_KEY` is set.
  - `SimulatedPaymentGateway` is active when the key is empty, except in the `prod` profile.

  A `PaymentGatewayConfig` picks one at startup and logs which one is in use, without the key.
- **Rationale**: the payment rules (FR-024 to FR-031, FR-040) live once in `PaymentService` and
  are tested against a fake gateway. The simulated page then follows exactly the same rules,
  as FR-032 requires.
- **Startup guards** (`PaymentGatewayConfig`; tested with `ApplicationContextRunner`):
  - `prod` profile with an empty key: refuse to start (FR-032, FR-033).
  - Not `prod`, with a key that does not start with `sk_test_` or `rk_test_`: refuse to start
    ("test keys outside production", REQUIREMENTS F4, CLAUDE.md never-break 17).
  - `prod` profile with a key but an empty `FRESHBITE_STRIPE_WEBHOOK_SECRET`: refuse to start,
    because production needs the webhook (REQUIREMENTS F4).
  - The key and the webhook secret are read only from `${FRESHBITE_STRIPE_SECRET_KEY:}` and
    `${FRESHBITE_STRIPE_WEBHOOK_SECRET:}`. No value appears in any properties file (SEC-1).
- **Alternatives considered**: `if (simulated)` branches inside the controllers. Rejected: it
  duplicates rules and is easy to get wrong.

## R3. Locking the stock rows (only one customer gets the last portion)

- **Decision**: add `MenuItemRepository.findAllByIdInForUpdate(ids)`, using
  `@Lock(PESSIMISTIC_WRITE)` and `@Query("select m from MenuItem m where m.id in :ids order by m.id")`.
  It runs inside the one `@Transactional` `OrderService.placeOrder`.
  - The rows are locked in **id order**, so two orders with the same dishes cannot deadlock.
  - All checks run on the locked rows: hidden, stock 0, less stock than the cart holds. Only then
    is the stock reduced.
  - Stock is changed through the entity (`stock = stock - quantity`) after the check, so it can
    never go below 0. The `CHECK (stock >= 0)` on `menu_item` is a second safety net.
- **Databases**:
  - MySQL InnoDB: `SELECT … FOR UPDATE`; the lock wait is `innodb_lock_wait_timeout`, 50 s by
    default.
  - H2 (local runs and tests) also supports `FOR UPDATE`. Its lock wait can be too short for 20
    waiting threads, so the default profile sets
    `spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 10000`. The `mysql` profile
    inherits `application.properties`, so `application-mysql.properties` overrides the same key
    with `SELECT 1` (harmless on MySQL). A test checks that the `mysql` profile does not carry
    the H2 statement.
- **Rationale**: REL-1, constitution V and CLAUDE.md never-break 5 ask for a row lock by name.
  A pessimistic lock gives a deterministic result for the 20-thread test (SC-003).
- **Alternatives considered**:
  - Optimistic `@Version` with retries: more code, and it can still refuse a buyer who would
    have fit.
  - `UPDATE … SET stock = stock - ? WHERE stock >= ?`: lock-free and correct, but it cannot tell
    "hidden" from "only N left" in one statement, and the constitution names a row lock.

## R4. Transaction boundaries and emptying the session cart

- **Decision**: `OrderService.placeOrder(cart, form)` is a single `@Transactional` method. In
  order, it:
  1. validates the form;
  2. reads and locks the dishes;
  3. checks every line;
  4. builds the order with the copied names and prices, and the total;
  5. reduces the stock;
  6. saves the order;
  7. sets the order number;
  8. for card only, creates the provider session (R5).

  The session cart is emptied only **after the commit**. The method registers
  `TransactionSynchronization.afterCommit(() -> cartService.empty(cart))`. If anything fails,
  the database rolls back and the cart is untouched (FR-010, SC-004).
- **Rationale**: the cart lives in the `HttpSession`, not in the database. "Empty the cart"
  therefore has to follow the database outcome.
- **Alternatives considered**: empty the cart first and put it back on error. Rejected because a
  crash between the two steps loses the cart.

## R5. Card orders: where the provider call happens

- **Decision**: the provider session is created **inside** the place-order transaction (step 8 of
  R4). If the provider cannot be reached or answers with an error, the gateway throws
  `PaymentUnavailableException`. The whole transaction rolls back, so no order exists, the stock
  is unchanged and the cart is kept. The visitor sees "Card payment is unavailable right now.
  Please choose cash on delivery." (FR-029).
  - The Stripe client gets short limits: connect timeout 1 s, read timeout 2 s, 0 network
    retries. The stock locks are held for at most about 3 s. With Stripe unreachable, "Place
    order" therefore takes about 3 s in the worst case, and the visitor sees the card-unavailable
    message (PERF-2). Stripe normally answers in well under a second.
- **Stripe Checkout session parameters**:
  - `mode=payment` and `allowed_payment_method_types=[card]` (the 35.0.0 name, settled in R1);
  - one line item per order line, `currency=aed`, `unit_amount` = unit price in **fils**
    (`price.movePointRight(2).intValueExact()`), with the quantity;
  - `client_reference_id` = the order's public id, and `metadata.order_number`;
  - `expires_at` = placed time + 30 minutes **+ 60 s** (settled at implementation). Stripe's
    shortest allowed expiry is 30 minutes, counted from Stripe's own creation time, which is a
    moment after ours, so exactly + 30 minutes could be refused. The 60 s margin does not change
    FR-040: the 30-minute job (R10) cancels the order and closes the Stripe page at 30:00;
  - `success_url=…/payment/return?session_id={CHECKOUT_SESSION_ID}` and
    `cancel_url=…/payment/cancel?order={publicId}`. The base URL comes from the current request
    (`ServletUriComponentsBuilder`), not from configuration.
  - **No** name, mobile, address or email is sent to Stripe (PRI-1: share only what is needed).
- **Rationale**: a rollback makes "no order is created" literally true. With the opposite design
  (create the order, call Stripe, then delete the order if Stripe fails), a gone-then-back order
  would be visible to the other steps for a moment.
- **Trade-off (Complexity Tracking)**: a network call inside a database transaction that holds
  row locks. For a small kitchen the short timeouts make this acceptable. It is written down so
  it can be revisited if order volume grows.

## R6. Order number and private link

- **Decision**:
  - **Order number**: `FB-` plus the database id, zero-padded to at least 4 digits
    (`String.format(Locale.ROOT, "FB-%04d", id)`), so after 9999 comes `FB-10000`. It is set right
    after the first `save`/`flush` in the same transaction and stored in the `order_number` column
    (unique) (FR-015).
  - **Private link**: `UUID.randomUUID()`, version 4 and 122 random bits from `SecureRandom`,
    stored as the `public_id` column (unique) and used as `/orders/{publicId}` (FR-016, R-8).
    The route accepts only a canonical 36-character UUID. Anything else, including `12`,
    `FB-0012` and a well-formed but unknown UUID, gives the same 404 page "Order not found."
    (the F7/SEC-4 text), with no details. The page cannot tell "malformed" from "unknown".
- **Rationale**: ids only grow and are unique, which is what FR-015 asks for. A number lost to a
  rolled-back insert leaves a gap, which FR-015 allows ("unique and increasing", not gap-free).
- **Alternatives considered**:
  - A separate counter table: extra locking for no benefit.
  - A MySQL generated column: not portable to H2 with `ddl-auto`.

## R7. Pressing "Place order" twice, and reload

- **Decision**: three layers.
  1. **One-time form token**. `GET /checkout` puts a random `checkoutToken` (UUID) in the form
     and in the session. `POST /checkout` must carry a token that the session issued and has not
     used yet. On success the session records `token → order publicId`. A second post with the
     same token does not create an order; it is sent to the same result (the order page, or the
     same payment URL while the order is still AWAITING_PAYMENT).
  2. **Post/Redirect/Get**. A placed order always ends in a `303 See Other` redirect, so a reload
     only reloads the confirmation page (FR-017).
  3. **In the page**. `checkout.js` sets the button to busy ("Placing order…", `aria-busy`,
     disabled) and ignores a repeat press (FR-038).

  A missing or unknown token (for example an old tab) is not an error for the visitor: the
  checkout page is shown again with the cart as it is now, and nothing is created.
- **Rationale**: the server rule (layer 1) works with JavaScript off and with two tabs. The
  empty cart after the first order is a fourth, natural guard.

## R8. Checking what the visitor typed (server side, SEC-6)

- **Decision**: `CheckoutService.validate(CheckoutForm)` returns a `CheckoutErrors` value (field →
  exact message), in the field order name, mobile, address. Rules:
  - **Name** (FR-005): `strip()`, then 2-80 **code points**, so Arabic counts per letter. It must
    match `^[\p{L}\p{M} .'’-]+$` (letters of any alphabet with their combining marks, space, dot,
    ASCII and typographic apostrophe, hyphen) and contain at least 2 `\p{L}`. Otherwise "Enter
    your name (2 to 80 characters)."
  - **Mobile** (FR-006, R-2): `strip()`, then `^(?:05|\+9715)[024568][0-9]{7}$`. The class
    `[0-9]` is ASCII-only, so Arabic-Indic digits, inner spaces, `00971` and `971` without `+`
    are refused. Otherwise "Enter a UAE mobile number, e.g. 0501234567 or +971501234567."
    `MobileNumbers.toInternational` replaces a leading `0` with `+971`.
  - **Address** (FR-007): `strip()`, then 5-300 code points. Otherwise "Enter your delivery
    address (5 to 300 characters)."
  - **Payment method** (FR-008): `CASH` or `CARD`. The page always has one choice selected
    (Cash on delivery by default). Only a tampered request can send anything else, and
    `docs/REQUIREMENTS.md` has no message for it, so the server answers **400 with the friendly
    error page** and creates nothing. No new wording is invented.
  - Values are kept exactly as typed so the page can show them again (F3: "what the user typed
    is kept after an error"). Only the stripped and normalised values are stored.
  - Output is always escaped by Thymeleaf (`th:text`); `th:utext` is never used for customer
    data.
- **Alternatives considered**: Bean Validation annotations. That needs the validation starter,
  which 001 R5 rejected, and it would put rules outside `*Service`.

## R9. Payment outcomes: return, cancel, Back, webhook

The decisions below all call `PaymentService`. Every change to an order's payment state first
loads the order with `findByIdForUpdate` (`PESSIMISTIC_WRITE` on the order row). This makes
concurrent confirmations (return page plus webhook) safe and idempotent (FR-027).

- **Return** `GET /payment/return?session_id=…`:
  - The order is found by `stripe_session_id`. An unknown id, like `cs_test_fake`, shows the
    "payment not confirmed" page with "We could not confirm your payment." and changes nothing
    (FR-025).
  - For a known order the server asks the gateway for `status(sessionId)`:
    - `PAID`: `markPaid` (AWAITING_PAYMENT → NEW, paid = true; an order that is already paid
      stays the same), then `303` to `/orders/{publicId}`.
    - Anything else, and this browser session placed the order (`pendingCardOrder`): `303` to
      `/orders/{publicId}` with the flash message "We could not confirm your payment."; the
      order stays AWAITING_PAYMENT.
    - Anything else, and another session (or none): the "payment not confirmed" page, with no
      redirect and no order data. The private link is never handed out for an unconfirmed
      payment.
    - `PAID` always redirects to the order, so a customer whose session timed out while paying
      still reaches it. The URL itself is never trusted (R-6).
- **Cancel** `GET /payment/cancel?order={publicId}` (Stripe's back/cancel link):
  - The gateway is asked first. If the session is already `PAID`, the order is marked paid and
    not cancelled.
  - Otherwise: `expire(sessionId)` (so the page can no longer take a payment, FR-028), then
    status CANCELLED, stock returned (R-4), and the dishes put back into **this visitor's**
    cart (FR-030).
  - Then `303` to `/checkout` with the flash message "Payment failed. Try another card or
    choose cash on delivery." The name, mobile and address of the cancelled order are filled in
    again, but only if this session placed that order.
- **Browser Back** from the provider page returns to `GET /checkout`. The session remembers its
  pending card order (`pendingCardOrder`). When `/checkout` is opened and that order is still
  AWAITING_PAYMENT, the server treats it as the cancel case above, and gets the same message,
  cart refill and expiry. This covers section 9's "Press Back".
  - This happens only on `/checkout`, so opening the menu or the cart in another tab does not
    cancel a payment that is in progress.
  - This page load and `GET /payment/cancel` are not forms, so they carry no CSRF token. They
    are protected by the `SameSite=Lax` session cookie (R12).
  - Like the 30-minute job (R10), cancelling asks the gateway first, outside any transaction,
    and then locks the order.
- **Declined card**: Stripe keeps the customer on its page to try again. Giving up is Back or
  Cancel, handled above. No extra code is needed.
- **Webhook** `POST /payment/webhook`:
  - The raw body is read as a `String`, and `Webhook.constructEvent(payload, Stripe-Signature,
    secret)` checks the signature with Stripe's default 5-minute tolerance.
  - A bad or missing signature gives 400 and no change.
  - `checkout.session.completed` with `payment_status=paid` gives `markPaid` by session id.
  - Other event types get 200 and are ignored.
  - The route is exempt from CSRF **only** for this path; the signature replaces the token
    (FR-035).
  - With no webhook secret configured (local runs) the route answers 404.
- **Paid after cancel** (FR-031): `markPaid` on a CANCELLED order sets `paid = true` and keeps
  `status = CANCELLED` and the session id, so staff can refund in the Stripe dashboard. The order
  is never reopened, and stock is not taken again. "Cancelled and paid" is the refund signal for
  F5; it needs no extra column.
- **Logging**: one INFO line per outcome, holding the order number and the outcome only. No
  name, mobile, address, card data or Stripe object dumps (PRI-3, FR-036).

## R10. Cancelling unpaid card orders after 30 minutes

- **Decision**: `@EnableScheduling` with `UnpaidOrderJob`: `@Scheduled(fixedDelay = 60 s)` calls
  `PaymentService.cancelExpiredUnpaid(now)`, where `now` comes from an injectable
  `java.time.Clock` bean. It reads the AWAITING_PAYMENT orders with
  `created_at <= now − 30 min`, without locks. For each one:
  1. Ask the gateway for the status, **outside any transaction and without locks**.
  2. If it is not `PAID`, call `expire` (an "already expired" answer is fine). If the gateway
     answers that the session is already complete, ask for the status again. A payment that
     arrived in between is marked paid, never cancelled.
  3. Then, in a **separate transaction for this order only** (`TransactionTemplate`), lock the
     order and check that it is still AWAITING_PAYMENT. Then either mark it paid, or cancel it
     (CANCELLED, stock returned). The cart is **not** refilled (FR-040).

  If the gateway cannot be reached, the order is skipped and tried again next minute. It is
  never cancelled without asking, so a paid order is never cancelled. If one order fails, it is
  logged by order number and skipped; the others still run. `PaymentService.cancelByCustomer`
  (R9) follows the same order: ask the gateway first, then lock.
  - The Stripe session's own `expires_at` (R5) is a second guard: Stripe itself stops accepting
    payment at 30 minutes.
  - The index `(status, created_at)` keeps the query cheap.
- **Rationale**: SC-009 allows 30 minutes plus at most 1 minute; a 60-second interval meets it.
  An injected `Clock` makes the 29:59 / 30:00 edges testable without waiting.
- **Alternatives considered**: the `checkout.session.expired` webhook only. It needs the webhook
  locally, and the simulated gateway has no webhooks.

## R11. The simulated (practice) payment page

- **Decision**: `SimulatedPaymentGateway` keeps sessions in a `ConcurrentHashMap`: id
  `sim_` + random UUID, with state OPEN, PAID or EXPIRED, the amount in fils and the expiry time.
  - `redirectUrl` is `/payment/simulated/{sessionId}`. That page shows a "Practice payment: no
    real money is taken" banner, the order number and the amount (for example `160.00 AED`), and
    two buttons. "Pay 160.00 AED (practice)" posts to `…/pay` and "Cancel payment" posts to
    `…/cancel`. Both forms carry CSRF.
  - **There is no card field of any kind.**
  - Pay sets PAID and redirects to `/payment/return?session_id=…`, so the **same** verify path
    as Stripe runs.
  - Cancel redirects to `/payment/cancel?order=…`.
  - An EXPIRED or unknown session shows the same "payment not confirmed" page and cannot be paid.
  - The controller bean exists only when the simulated gateway is active. With a real key, the
    `/payment/simulated/**` routes do not exist (403/404).
- **Trade-off**: the map is in memory, so a restart loses open practice sessions. Their orders
  then stay AWAITING_PAYMENT until the 30-minute job cancels them (status `CLOSED` when the
  session is unknown). This is acceptable for local runs.

## R12. Web security additions

- **Public routes** added to `SecurityConfig`; everything else stays deny-by-default:
  - `GET /checkout`, `/orders/*`, `/payment/return`, `/payment/cancel`,
    `/payment/simulated/*`;
  - `POST /checkout`, `/payment/simulated/*/pay`, `/payment/simulated/*/cancel` (CSRF on);
  - `POST /payment/webhook` (CSRF ignored for this one matcher).
- **`Referrer-Policy: same-origin`**: set for every response, so the order UUID in the address
  is never sent to another site (R-8).
- **`<meta name="robots" content="noindex">`** on the confirmation page.
- Spring Security's default `Cache-Control: no-store` stays on, so a shared computer's Back
  button does not show a cached confirmation page.
- **Session cookie `SameSite=Lax`** (`server.servlet.session.cookie.same-site=lax`):
  - Other sites cannot make background requests (images, frames, `fetch`) that carry the
    visitor's session. This protects the two page loads that change data: `GET /checkout` with
    a pending card order, and `GET /payment/cancel`.
  - Normal navigation from Stripe back to FreshBite still carries the cookie, which the return
    and cancel links need.
  - **Remaining risk (accepted):** another site can still send a visitor to `/checkout` with a
    normal link. The most this does is cancel that visitor's own unpaid card order (stock
    returned, cart refilled). No money moves and no data is shown.
- **Note carried over from 001 (not changed here)**: the session id can appear in links as
  `;jsessionid=` on a first visit. This feature adds private order pages, so the plan **adds**
  `server.servlet.session.tracking-modes=cookie` to stop it. That is one property, needs no new
  library, and makes the `;jsessionid=` stripping in `ErrorPageTest` unnecessary (the stripping
  stays; it does no harm).

## R13. Times shown in Dubai time

- **Decision**: store `created_at` as an `Instant` and set
  `spring.jpa.properties.hibernate.jdbc.time_zone=UTC`. Show it with
  `DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)` in `ZoneId.of("Asia/Dubai")`,
  plus the words "Dubai time", for example `18 Dec 2026, 14:05 Dubai time` (R-7). The formatter
  lives in `common/DubaiTime.java` and is tested with a fixed `Instant`.

## R14. How payments are tested without reaching Stripe

- **Rules**: `PaymentServiceTest` uses a `FakePaymentGateway` (test source) that is scripted to
  answer PAID, OPEN or CLOSED, or to throw `PaymentUnavailableException`.
- **The Stripe adapter**: `StripePaymentGatewayTest` starts the JDK's built-in
  `com.sun.net.httpserver.HttpServer` (no new library) as a stub of the Stripe API, and points
  `StripeClient` at it. It then checks:
  - the form fields sent (currency `aed`, `unit_amount` in fils, quantity, `expires_at`, the
    success/cancel URLs, `client_reference_id`, and no name, mobile or address);
  - the mapping of `payment_status`;
  - a closed port mapped to `PaymentUnavailableException`.
- **Webhook**: `StripeWebhookTest` builds valid and invalid `Stripe-Signature` headers itself
  (HMAC-SHA256 of `timestamp.payload` with a test secret from the test properties; not a real
  key).
- **Real Stripe test mode** (cards `4242…`, `4000 0000 0000 0002`, `4000 0025 0000 3155`, Back,
  fake return) is the manual run in [quickstart.md](quickstart.md#4-card-payment-with-stripe-test-mode),
  as REQUIREMENTS section 9 describes.
- **Concurrency**: `OrderConcurrencyTest` (`@SpringBootTest`, H2) sets a dish's stock to 1 and
  starts 20 threads behind a `CountDownLatch`, each with its own cart. It expects exactly 1
  order, 19 refusals with "[item] is no longer available.", and stock 0. It runs 5 times with
  `@RepeatedTest(5)` (SC-003).

## R15. Page behaviour, fetch and plain form (progressive enhancement)

- **Decision**: `POST /checkout` has two mappings, like the cart in 001:
  - **Plain form**: success gives `303` to the order page or to the payment page. On a refusal
    the checkout page is rendered again (HTTP 200), with the typed values, the errors under
    their fields and the line marks. There is no redirect, and never an `#anchor`.
  - **`X-Requested-With: fetch`**: answers JSON. Success is `200 {"ok":true,"redirect":"…"}`.
    A refusal is `422` with field errors, line errors and a message. Provider unreachable is
    `503`. See [contracts/ui-routes.md](contracts/ui-routes.md).
- **`static/js/checkout.js`**, plain JavaScript:
  - busy button;
  - shows each error under its field, adds `aria-invalid` and `aria-describedby`, and puts
    focus on the first wrong field with `focus({preventScroll:false})`. This is the one allowed
    scroll, because it is the result of the visitor's own press (UI-10);
  - on success, `location.assign(redirect)`;
  - on a network failure, the same offline toast pattern as `cart.js`;
  - on any non-JSON answer (for example a 403 from an expired CSRF token), it falls back to a
    normal `form.submit()`.
- **Rationale**: the user's planning input asks for both paths and tests for both.

## R16. Look and feel for the new pages

- **Decision**: reuse the existing tokens in `static/css/site.css`. Add new **components** only:
  - `.checkout-layout`: one column below 1024 px; from 1024 px, the form on the left and a
    sticky summary card on the right, like the cart page;
  - `.field`, `.field__label`, `.field__error`, `.field--invalid`: labels above, inputs at least
    48 px (`--fb-input-h`), a red border;
  - `.pay-choice`: two large radio cards in a `fieldset` with a `legend`;
  - `.status-pill` with one colour per status, from the existing soft tokens;
  - `.notice--private` for the keep-the-link-private box;
  - `.practice-banner`.

  New tokens are added only if a value has no token yet. Each one is named and listed in the
  task, and `DesignTokensTest` keeps every colour, space, radius and shadow inside variables.
- **Form hints**: `autocomplete="name"`, `autocomplete="tel"` with `inputmode="tel"`,
  `autocomplete="street-address"` on a `<textarea rows="3">`, `maxlength` 80/300 as hints only.
  The server still checks.
- **Cart page**: the disabled "Go to checkout (opens with the checkout feature)" button and its
  note become a real link to `/checkout` when the cart has an orderable line (FR-001).
- **Visual check**: the existing headless-Chrome checker (kept outside the repository, as in
  001) is extended with the new pages and states. Screenshots are saved in `docs/screenshots/`
  with the names listed in [quickstart.md](quickstart.md#5-visual-check-375-px-and-1280-px).
