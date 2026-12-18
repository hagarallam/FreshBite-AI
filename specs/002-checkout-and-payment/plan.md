# Implementation Plan: Checkout and Card Payment (F3, F4)

**Branch**: `002-checkout-and-payment` (spec directory name; no git branch created, work is on
`master`) | **Date**: 2026-12-18 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-checkout-and-payment/spec.md`

## Summary

Visitors with a filled cart check out as guests. They give their name, UAE mobile and delivery
address and choose cash on delivery or card (F3).

- **Placing the order** is one database transaction in `OrderService`:
  - lock the dish rows in id order;
  - check hidden, sold-out and "only N left";
  - copy names and prices into `order_line`;
  - reduce the stock;
  - give the order a `FB-0007` number and a random UUID link.

  The session cart is emptied only after the commit.
- **Card orders** (F4) are created as AWAITING_PAYMENT, and the provider session is created
  inside the same transaction. If Stripe cannot be reached, nothing exists. An order becomes
  paid only when `PaymentService` has asked the provider itself, on return or through the
  signed `checkout.session.completed` webhook.
- **Failed payments**: Cancel, Back, or more than 30 minutes unpaid all cancel the order, return
  the stock and expire the provider session. After a Cancel or Back, the dishes go back into the
  visitor's cart.
- **Payment port**: one `PaymentGateway` port with a Stripe implementation and a clearly labelled
  practice implementation for local runs without a key.
- **Pages**: Thymeleaf pages built with the existing design tokens. `checkout.js` posts with
  `fetch` and the CSRF token and gets JSON back. The same form works as a normal post with
  JavaScript off.

## Technical Context

**Language/Version**: Java 21 (compiled with `--release 21`; local JDK 22, see the
[quickstart](quickstart.md#prerequisites))

**Primary Dependencies**: Spring Boot 4.2 starters already in the project (`webmvc`,
`thymeleaf`, `data-jpa`, `security`, and the test starters). **New: `com.stripe:stripe-java`
35.0.0** (part of the fixed stack; approved by the product owner on 2026-12-18; see
[Approvals needed](#approvals-needed-before-implementation) and research R1. No other new library.

**Storage**: H2 in memory (default profile, local runs and tests); MySQL 8.4 in the `mysql`
profile (`ddl-auto=validate`, `${FRESHBITE_DB_PASSWORD}`). New tables `customer_order` and
`order_line` ([data-model.md](data-model.md)); `menu_item.stock` is updated under a row lock.
The cart and the checkout tokens are kept in the `HttpSession`.

**Testing**: JUnit 5, AssertJ, Mockito, MockMvc for both the plain-form and fetch paths,
`@SpringBootTest` with H2 for the transaction and lock tests, and `ApplicationContextRunner` for
the startup guards. The JDK `HttpServer` stands in for the Stripe API (research R14). A
`FakePaymentGateway` and a fixed `Clock` are used. Every test has a plain-language
`@DisplayName`. Gate: `mvnw verify`.

**Target Platform**: Linux or Windows server with JDK 21+ and embedded Tomcat; mobile-first
browsers from 375 px.

**Project Type**: server-rendered web application (one Maven module), packaged by feature.

**Performance Goals**: "Place order" answers in under 3 s, not counting the time on Stripe's
page (PERF-2, SC-002). 20 simultaneous orders for the last portion end with exactly one order
(SC-003).

**Constraints**:
- No card data anywhere (SEC-5).
- No secrets in files (SEC-1).
- CSRF on every form except the signed webhook (SEC-3).
- Exact F3/F4 messages.
- 375 px with no sideways scrolling.
- Inputs at least 48 px.
- Tokens only, no inline styles.
- No `#anchor` redirects.
- Stripe client timeouts: connect 1 s, read 2 s.

**Scale/Scope**: a small kitchen, up to a few hundred orders a day. New pages: checkout,
confirmation, practice payment, payment not confirmed, order not found. 9 new routes.

**Unknowns**: none left. Every item is settled in [research.md](research.md) (R1-R16). Two items
there were marked "check at implementation": the exact `StripeClient` builder methods, and
Stripe's 30-minute minimum for `expires_at`. Both are settled (research.md R1, R5).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Pre | Post |
|---|---|---|---|
| **I. Security and Privacy** | **Input checks**: every input is checked in `CheckoutService` (R8). Payment method: only `CASH`/`CARD`. Unknown parameters are not bound. **Money**: prices and totals come from locked `menu_item` rows (R3); the browser's values are ignored (FR-013). **Private link**: guests reach orders only through a UUID; plain ids, order numbers and changed links all give "Order not found." 404 (R6). **Card data**: none; payment happens only on Stripe's page; no `cc-*` inputs (test); nothing card-related is logged. **Secrets** come only from `FRESHBITE_STRIPE_SECRET_KEY` and `FRESHBITE_STRIPE_WEBHOOK_SECRET`; startup guards refuse a live key outside `prod` and an empty key or webhook secret in `prod` (R2). **CSRF** stays on everywhere except the signature-checked webhook (R9, R12). **Privacy**: `Referrer-Policy: same-origin`, `noindex`, cookie-only sessions; logs hold the order number only (PRI-3); no personal data is sent to Stripe (R5). Errors use the friendly pages (SEC-7). | ✅ | ✅ |
| **II. Tested Quality** | The [Test plan](#test-plan) maps every acceptance scenario, FR, edge case, wrong input and "When it goes wrong" line to a test. Both the fetch and plain-form paths are tested. Done = `mvnw verify` green, with the real summary line reported. No test is skipped or weakened. | ✅ | ✅ |
| **III. Simplicity, fixed stack** | Only the stack's Stripe library is added (approved 2026-12-18). The Stripe stand-in, the concurrency test and the timing use the JDK only. Rules live only in `CheckoutService`, `OrderService`, `PaymentService` and `CartService`; controllers translate HTTP. Nothing from F5-F8: no staff list, no account prefill, no email. One feature per change ([Delivery order](#delivery-order)). | ✅ | ✅ (library approved 2026-12-18) |
| **IV. Dubai locale** | AED `BigDecimal` scale 2 through `AedFormat`; Stripe gets fils (`movePointRight(2)`) in `aed`. The mobile is checked per R-2 and stored as `+9715…` (FR-006). Times are shown in Asia/Dubai (R13). English only. Mobile-first, labels on every input, keyboard reachable. | ✅ | ✅ |
| **V. Order and payment integrity** | **Transaction**: one transaction covers order + lines + stock + provider session; the cart is emptied after the commit (R4, R5). **Locking**: `PESSIMISTIC_WRITE` row locks in id order, checked by the 20-thread test (R3). **Copies**: names and prices copied into `order_line` (R-5). **Status**: AWAITING_PAYMENT → NEW only after the server confirms `payment_status = paid` (return or signed webhook). The return URL is never trusted. Cancellations return the stock (R9, R10). Confirmations are idempotent under an order-row lock. | ✅ | ✅ |
| **VI. Experience, look and feel** | New pages use the existing tokens and components (R16). **Errors**: under each field, red border, focus on the first wrong field. **Busy button** that cannot be pressed twice. The page never jumps; no `#anchor` redirects. `fetch` + CSRF + JSON with a plain-form fallback (R15). Motion follows `prefers-reduced-motion`. **Visual check**: 375/1280 px screenshots and Lighthouse ≥ 90 for each new page ([quickstart §5](quickstart.md#5-visual-check-375-px-and-1280-px)). | ✅ | ✅ |
| **Workflow** | The spec, plan and design live in `specs/002-checkout-and-payment/`. The exact messages are listed in [data-model.md](data-model.md#exact-messages-used-by-this-feature). New screen text is listed for approval in [contracts](contracts/ui-routes.md#screen-text-not-in-requirements). | ✅ | ✅ |

**Result**: passes. The product owner approved the Stripe library on 2026-12-18. Three trade-offs are
written down in [Complexity Tracking](#complexity-tracking) for the product owner to approve.

## Approvals needed before implementation

1. **Add `com.stripe:stripe-java` 35.0.0 to `pom.xml`** (SEC-8, CLAUDE.md "add a library").
   **Approved by the product owner on 2026-12-18** (`/speckit-tasks approved`).
   - **Written reason**: F4 requires Stripe Checkout, and the constitution and REQUIREMENTS §8
     name "the Stripe Java library" as part of the fixed stack. The library gives us:
     - the checked webhook signature (`Webhook.constructEvent`);
     - typed Checkout Session calls with Stripe's pinned API version;
     - Stripe's own error types.

     Writing these by hand would be new security-sensitive code.
   - **Scope**: used only in `payment/StripePaymentGateway` and `payment/StripeWebhookController`.
   - **Without approval**: F3 (cash) can still ship. F4 would run only on the practice payment
     page.
2. **Screen text** that is not in `docs/REQUIREMENTS.md` (headings, labels, buttons, the
   keep-private note, the practice banner): see the
   [list](contracts/ui-routes.md#screen-text-not-in-requirements).

## Project Structure

### Documentation (this feature)

```text
specs/002-checkout-and-payment/
├── spec.md
├── plan.md              # this file
├── research.md          # Phase 0: decisions R1-R16
├── data-model.md        # Phase 1: customer_order, order_line, states, messages, MySQL DDL
├── quickstart.md        # Phase 1: build, run, by-hand checks, Stripe test mode, screenshots
├── contracts/
│   └── ui-routes.md     # Phase 1: routes, fetch JSON, plain-form results, security, screen text
├── checklists/
│   └── requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
pom.xml                                   # + stripe-java 35.0.0 (after approval, change 2 only)
src/main/java/com/freshbite/
├── FreshBiteApplication.java             # + @EnableScheduling (change 2)
├── config/
│   ├── SecurityConfig.java               # + new public routes, webhook CSRF exemption, Referrer-Policy
│   └── TimeConfig.java                   # Clock bean (UTC) for tests and the 30-min job
├── common/
│   ├── UserMessages.java                 # + NAME_INVALID … ORDER_NOT_FOUND (exact texts)
│   ├── DubaiTime.java                    # Instant → "18 Dec 2026, 14:05 Dubai time"
│   └── OrderNotFoundException.java       # → 404 "Order not found."
├── menu/
│   └── MenuItemRepository.java           # + findAllByIdInForUpdate (PESSIMISTIC_WRITE, id order)
├── cart/
│   ├── CartService.java                  # + empty(cart), refill(cart, lines) (FR-030)
│   └── (templates: cart.html gets the real "Go to checkout" link)
├── order/
│   ├── CustomerOrder.java                # @Entity customer_order
│   ├── OrderLine.java                    # @Entity order_line
│   ├── OrderStatus.java                  # enum + customer labels (FR-019a)
│   ├── PaymentMethod.java                # CASH, CARD + display names
│   ├── CustomerOrderRepository.java      # findByPublicId, findByStripeSessionId, findByIdForUpdate, findExpiredUnpaid
│   ├── CheckoutForm.java                 # request fields only
│   ├── CheckoutErrors.java               # field → message, line → message
│   ├── MobileNumbers.java                # R-2 check + toInternational
│   ├── CheckoutService.java              # validate(form): FR-005 … FR-008
│   ├── OrderService.java                 # placeOrder(...): FR-010 … FR-018, FR-021; cancel + return stock
│   ├── PlaceOrderResult.java             # placed(order, redirect) | refused(errors) | cardUnavailable
│   ├── OrderView.java, OrderLineView.java# what the confirmation page shows
│   ├── CheckoutController.java           # GET/POST /checkout (plain + fetch), one-time tokens
│   └── OrderPageController.java          # GET /orders/{publicId}
└── payment/                              # change 2 (F4)
    ├── PaymentGateway.java               # createCheckout, status, expire
    ├── CheckoutSession.java, ProviderStatus.java, PaymentUnavailableException.java
    ├── StripePaymentGateway.java         # StripeClient; aed; fils; expires_at; no personal data
    ├── SimulatedPaymentGateway.java      # in-memory sim_ sessions (local only)
    ├── PaymentGatewayConfig.java         # picks one; startup guards (R2)
    ├── PaymentService.java               # confirmReturn, cancelByCustomer, markPaid, cancelExpiredUnpaid
    ├── UnpaidOrderJob.java               # @Scheduled every 60 s (FR-040)
    ├── PaymentController.java            # GET /payment/return, /payment/cancel
    ├── StripeWebhookController.java      # POST /payment/webhook (signature)
    └── SimulatedPaymentController.java   # /payment/simulated/** (only with the simulated gateway)
src/main/resources/
├── application.properties                # + session tracking-modes=cookie, hibernate jdbc time_zone=UTC,
│                                         #   H2 lock timeout, freshbite.stripe.* = ${FRESHBITE_STRIPE_…:}
├── application-mysql.properties          # + connection-init-sql=SELECT 1 (overrides the H2 lock timeout, R3)
├── db/mysql/schema.sql                   # + customer_order, order_line
├── templates/
│   ├── checkout.html
│   ├── order/confirmation.html
│   ├── order/not-found.html
│   ├── payment/not-confirmed.html
│   ├── payment/simulated.html
│   └── cart.html                         # checkout link (FR-001)
└── static/
    ├── css/site.css                      # + checkout layout, fields, pay choice, status pills, notices
    └── js/checkout.js                    # fetch + CSRF, busy state, field errors, fallback
src/test/java/com/freshbite/
├── common/DubaiTimeTest.java
├── order/CheckoutValidationTest.java
├── order/MobileNumbersTest.java
├── order/OrderStatusTest.java
├── order/OrderServiceTest.java
├── order/OrderConcurrencyTest.java
├── order/CheckoutPageTest.java           # plain-form path
├── order/CheckoutFetchTest.java          # fetch path (JSON)
├── order/OrderPageTest.java
├── order/CheckoutLoadTest.java           # PERF-2
├── order/OrderLoggingTest.java           # no address, mobile, name or card data in logs
├── payment/FakePaymentGateway.java       # test helper
├── payment/PaymentServiceTest.java
├── payment/UnpaidOrderJobTest.java
├── payment/PaymentPageTest.java          # return, cancel, Back, cart refill (MockMvc)
├── payment/StripePaymentGatewayTest.java # JDK HttpServer stub of the Stripe API
├── payment/StripeWebhookTest.java
├── payment/SimulatedPaymentPageTest.java
├── payment/PaymentGatewayConfigTest.java # startup guards
├── cart/CartServiceTest.java             # + empty/refill cases
└── web/…                                 # ErrorPageTest, AccessibilityMarkupTest, LookAndFeelMarkupTest,
                                          #   DesignTokensTest, PageStatesTest: + the new pages
src/test/resources/application-test.properties  # + fake webhook secret for signature tests (not a real key)
```

**Structure Decision**: one Maven module, packaged by feature. New sibling packages `order`
(F3) and `payment` (F4) join `menu` and `cart`. Shared helpers go in `common`; security and the
clock go in `config`. Nothing existing moves.

## Delivery order

CLAUDE.md asks for one feature per change, so this plan ships as two changes from one spec:

1. **Change 1: F3 (User Stories 1 and 4)**.
   - The `order` package and the new tables.
   - The row lock and stock changes, the checkout page (cash only), the confirmation page and
     private link, and the order-not-found page.
   - The cart's "Go to checkout" link, `checkout.js`, the CSS, and the security additions for
     `/checkout` and `/orders/*`.
   - The F3 tests and screenshots.
   - No payment choice yet: the checkout shows "Cash on delivery" as the only option, so no card
     route exists.
2. **Change 2: F4 (User Stories 2 and 3)**, after the library approval.
   - `stripe-java`, the `payment` package, and the Card choice on checkout.
   - The practice page, the return/cancel/Back handling, the webhook, the cart refill and the
     30-minute job.
   - The startup guards, the F4 tests and screenshots, and the real Stripe test-mode run
     (quickstart §4).

Each change ends with `mvnw verify` and its real summary line, and a visual check of the pages
it adds or changes at 375 px and 1280 px, with screenshots saved in `docs/screenshots/`.

## Test plan

Every test has a plain-language `@DisplayName`. ✱ = exact message asserted.
P = plain-form path, F = fetch path. Where a case is marked P+F, both paths are tested.

| Area | Test class | Cases |
|---|---|---|
| Name | `CheckoutValidationTest` | 2 and 80 characters accepted; ✱ 1 and 81 refused; `"  Mona  "` stripped; ✱ only spaces; accepted `Mona Ahmed`, `منى أحمد`, `Anne-Marie O'Neil`, `Anne-Marie O’Neil`, `Dr. Ali`; ✱ refused `12`, `!!`, `A1`, `<b>Mona</b>`, `A.` (one letter); 80 Arabic letters counted as 80 |
| Mobile | `MobileNumbersTest` | accepted `0501234567`, `0521234567`, `0541234567`, `0551234567`, `0561234567`, `0581234567`, `+971501234567`, `  +971501234567  `; ✱ refused `0531234567`, `0571234567`, `050123456`, `05012345678`, `050 123 4567`, `00971501234567`, `971501234567`, `041234567`, `٠٥٠١٢٣٤٥٦٧` (Arabic-Indic digits), empty; `0501234567` → `+971501234567`; `+971501234567` kept |
| Address | `CheckoutValidationTest` | 5 and 300 characters accepted; ✱ 4 and 301 refused; stripped before counting; only spaces refused |
| All fields | `CheckoutValidationTest` | all three wrong → three ✱ messages in the order name, mobile, address; the typed values are returned unchanged for redisplay |
| Order rules | `OrderServiceTest` | **Happy path**: 2 × Koshari + 1 × Basbousa, cash → NEW, not paid, total `160.00`, two lines with copied names and prices, stock −2 and −1, cart empty after commit (FR-010, FR-018). **Price changes**: a price changed after adding to the cart → the new price used (FR-013); a price changed after ordering → the order and total are unchanged (FR-014). **Refusals**: ✱ hidden dish → `Fatta is no longer available.`; ✱ stock 0 → `Om Ali is no longer available.`; ✱ 5 in the cart, 3 left → `Sorry, only 3 left.` with the quantity still 5; ✱ empty cart. After **every** refusal: 0 orders, all stock unchanged, cart unchanged (SC-004). **Rollback**: a failure forced after the stock change rolls back everything and leaves the cart untouched (FR-010). **Numbers and links**: `FB-0001` then `FB-0002`; id 10000 → `FB-10000`; the public id is a v4 UUID and unique over 1,000 orders. **Stored values**: the mobile is stored as `+971…`; the name and address are stripped. **Total**: total = Σ lines (SC-007) |
| Concurrency | `OrderConcurrencyTest` | `@RepeatedTest(5)`: 20 threads, stock 1 → exactly 1 order, 19 × ✱ `Om Ali is no longer available.`, stock 0, never negative (FR-011, SC-003). Two orders locking the same two dishes in opposite cart order → both finish, with no deadlock |
| Checkout page, plain | `CheckoutPageTest` | **P**: GET shows the lines, the total, labels for name, mobile and address, the radios in a fieldset with a legend, Cash checked, the hidden token. **P**: ✱ an empty cart shows `Your cart is empty.` and no form. **P**: a valid cash order → 303 to `/orders/{uuid}` and the cart is empty. **P**: each ✱ field message under its field with `aria-invalid` and `aria-describedby`, the typed values kept, `autofocus` on the first wrong field, 0 orders. **P**: ✱ sold-out line message and the line marked. **P**: ✱ only-N-left line marked. **P**: the same token posted twice → one order, the second post gets 303 to the same page (FR-017). **P**: an unknown token → the page again, 0 orders. **P**: `total`, `price` and `unitPrice` parameters are ignored. **P**: `paymentMethod=BITCOIN` → 400 friendly page, 0 orders. **P**: no CSRF → 403, 0 orders, cart unchanged. **P**: no input named or with `autocomplete` `cc-*`/`card*`/`cvc` (FR-003) |
| Checkout, fetch | `CheckoutFetchTest` | **F**: valid → 200 `{"ok":true,"redirect":"/orders/…"}`. **F**: invalid fields → 422 with ✱ `fieldErrors` for each field. **F**: ✱ refused line → 422 `lineErrors[{dishId,message}]`. **F**: ✱ empty cart → 422 with `cartEmpty:true`. **F**: ✱ card provider unreachable → 503, 0 orders, cart kept (change 2). **F**: the same token twice → the same redirect, one order. **F**: no CSRF → 403. **F**: the JSON never contains stack traces or SQL |
| Confirmation | `OrderPageTest` | Opens with the UUID in a new session: number, lines, total, `Cash on delivery`, `Not paid`, the label `Received`, Dubai time, name, `+971…` mobile, address, and the keep-private note (FR-019, FR-019a, FR-020). ✱ `Order not found.` with 404 for `/orders/12`, `/orders/FB-0012`, a UUID with one character changed, an upper-case UUID and a random unknown UUID; the 404 body has none of the real order's data. The name `<b>Mona</b>` stored through the repository shows escaped. `noindex` meta present. `Referrer-Policy: same-origin` header present. The status labels for all 6 statuses never show the codes |
| Status | `OrderStatusTest` | the 6 labels exactly as in FR-019a; AWAITING_PAYMENT → NEW and → CANCELLED allowed; NEW → AWAITING_PAYMENT refused; CANCELLED → NEW refused |
| Time | `DubaiTimeTest` | `2026-12-18T10:05:00Z` → `18 Dec 2026, 14:05 Dubai time`; same output whatever the JVM default time zone or locale |
| Cart refill | `CartServiceTest` | `refill` puts the lines back; replaces a smaller quantity and never doubles; capped at 20; a sold-out dish comes back marked ✱ `Sorry, Hawawshi is not available right now.` and left out of the total; `empty` clears everything |
| Payment rules | `PaymentServiceTest` | **Card placement**: card → AWAITING_PAYMENT, stock reduced, session id stored, cart emptied after commit (FR-021). **Provider down**: ✱ `Card payment is unavailable right now. Please choose cash on delivery.`, 0 orders, stock and cart unchanged (FR-029). **Return**: provider PAID → NEW + paid (FR-024); OPEN → ✱ `We could not confirm your payment.` and unchanged; ✱ unknown session id `cs_test_fake` → message, nothing changed (FR-025); PAID confirmed twice → paid once, the stock never changes again (FR-027). **Cancel**: ✱ `Payment failed. Try another card or choose cash on delivery.`, CANCELLED, not paid, stock +2, `expire` called, cart refilled (FR-028, FR-030); if the provider already says PAID → marked paid, not cancelled. **Paid after cancel** → stays CANCELLED, paid = true, session id kept, stock not taken again (FR-031). **Back**: a pending order on `GET /checkout` is handled as cancel. **Not paid by return URL**: opening the return address never marks paid when the provider says OPEN (SC-006) |
| 30-minute job | `UnpaidOrderJobTest` | fixed `Clock`: at 29:59 not cancelled; at 30:00 CANCELLED, stock returned, `expire` called, cart **not** refilled (FR-040); provider PAID at 30:00 → marked paid instead; provider unreachable → skipped, tried again next run; cash orders never touched |
| Payment pages | `PaymentPageTest` | `GET /payment/return` with PAID → 303 to `/orders/{uuid}`, the page shows `Received` and `Paid`; with OPEN → 303 with ✱ flash; `GET /payment/cancel?order=` → 303 to `/checkout` with ✱ `Payment failed…`, name, mobile and address filled in, cart refilled; cancel from another session → order cancelled but that session's cart untouched and no details shown; ✱ unknown `order` → 404 `Order not found.`; an AWAITING_PAYMENT order page shows `Waiting for payment` (US3 #4) |
| Stripe adapter | `StripePaymentGatewayTest` | Against the JDK `HttpServer` stub: `currency=aed`; `unit_amount=6500` for 65.00 and `3000` for 30.00, with quantities; total 16000 fils (FR-022); `mode=payment`; `expires_at` = placed + 1860 s (research.md R5); the success URL contains `{CHECKOUT_SESSION_ID}`; the cancel URL contains the public id; `client_reference_id`; the request contains **no** name, mobile or address; `payment_status=paid` → PAID, `unpaid` → OPEN, `status=expired` → CLOSED; closed port or 500 → `PaymentUnavailableException`; the secret key is never in a log line |
| Webhook | `StripeWebhookTest` | A valid signed `checkout.session.completed` (paid) → 200 and the order paid. ✱ Bad signature, missing header or timestamp older than 5 minutes → 400, nothing changed. The same event twice → paid once. `checkout.session.expired` or another type → 200, ignored. No CSRF token needed for the webhook, while `POST /checkout` without CSRF is still 403. No webhook secret configured → 404 |
| Practice page | `SimulatedPaymentPageTest` | The page shows the banner, `160.00 AED` and the two buttons; no `<input>` apart from `_csrf`; Pay → the return path → paid; Cancel → ✱ `Payment failed…`; after expiry, Pay → ✱ `We could not confirm your payment.` and still not paid; pay without CSRF → 403; with a Stripe key set, `/payment/simulated/x` → 403/404 |
| Startup guards | `PaymentGatewayConfigTest` | `prod` + empty key → fails to start; `prod` + key + empty webhook secret → fails; not `prod` + `sk_live_…` → fails; empty key locally → simulated gateway; `sk_test_…` → Stripe gateway; the properties files contain no `sk_`/`whsec_` values; the `mysql` profile replaces the H2 `SET LOCK_TIMEOUT` statement |
| Logs | `OrderLoggingTest` | Output captured while placing, paying and cancelling orders contains the order number, but not the name, mobile, address, `4242` or any `sk_test` value (FR-036, PRI-3) |
| Speed | `CheckoutLoadTest` | `RANDOM_PORT`: a cash order placed end to end answers in under 3 s; 20 parallel cash orders for different dishes all answer in under 3 s (PERF-2, SC-002) |
| Errors and markup | `ErrorPageTest`, `AccessibilityMarkupTest`, `LookAndFeelMarkupTest`, `DesignTokensTest`, `PageStatesTest` | New pages: viewport meta; every input has a `<label for>`; the radios are in a fieldset with a legend; no `style=""`; `checkout.js` is local (no CDN); new CSS uses only `var(--fb-…)`; inputs `min-height` ≥ 48 px; ✱ the order-not-found 404 has no `Exception`, `SQL` or stack trace; the checkout states (empty, errors, refused line, busy, payment failed) each have their markup hooks; the busy button has `aria-busy` |
| Sample data | `SampleDataTest` (001) | still at least one sold-out and one hidden dish; `data.sql` has no orders |

Automated checks cover every rule that can be read from the HTML, CSS and JSON. How the pages
really look at 375 px and 1280 px, the Lighthouse score and the real Stripe test-mode run are
checked by hand or with the browser checker kept outside the repository
([quickstart §4-5](quickstart.md#4-card-payment-with-stripe-test-mode)). A task records the
results and the screenshots.

## Complexity Tracking

| Item | Why needed | Simpler alternative rejected because |
|---|---|---|
| The Stripe API is called **inside** the place-order transaction, which holds the stock row locks (research R5) | Stripe unreachable must mean "no order is created" (FR-029), and a rollback guarantees that exactly | Creating the order first and deleting it on a Stripe failure leaves a short window where the order exists, and needs clean-up code. The short timeouts (1 s connect, 2 s read) bound the lock time. **Needs product-owner OK.** |
| The real Stripe hosted page (test cards, 3-D Secure, Back) is checked **by hand** in test mode (quickstart §4); the automated tests use a local stub of the Stripe API (Principle II) | Driving Stripe's real page needs a browser-test library and network access to Stripe in the build | The stub tests check every field we send and every answer we handle; the section 9 run checks Stripe's side. **Needs product-owner OK.** |
| The visual check at 375/1280 px and Lighthouse use a headless-Chrome script kept **outside** the repository, as in 001 | Adding a browser-test library to the build needs SEC-8 approval | Same reason as 001: a library for a few pages costs more upkeep than it saves. **Needs product-owner OK** (already accepted for 001). |
