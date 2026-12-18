---

description: "Task list for Checkout and Card Payment (F3, F4)"
---

# Tasks: Checkout and Card Payment (F3, F4)

**Input**: Design documents from `specs/002-checkout-and-payment/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/ui-routes.md,
quickstart.md

**Tests**: REQUIRED. Constitution Principle II and CLAUDE.md require tests for the happy path,
every rule, every "When it goes wrong" line, the edge cases and wrong input. Every test has a
plain-language `@DisplayName`. Server behaviour is tested on **both** the plain-form path and
the `fetch` (JSON) path. Write each story's tests first and watch them fail before implementing.

**Organization**: tasks are grouped by user story from spec.md:

- US1: place a cash-on-delivery order (P1);
- US4: come back to my order later (P3);
- US2: pay by card on the provider's page (P2);
- US3: failed, cancelled or faked payments never count as paid (P2).

**Delivery** (plan.md "Delivery order"): the phases are listed in **execution order**, which
follows the two changes. They are not in strict priority order.

- **Change 1 = F3**: Phases 1-5 (Setup, Foundational, US1, US4, F3 check).
- **Change 2 = F4**: Phases 6-9 (F4 setup, US2, US3, F4 check). US2 and US3 ship together,
  because a card payment without the US3 failure handling must never be released.

**Approvals**:
- `stripe-java` 35.0.0 was approved by the product owner on 2026-12-18 (plan.md "Approvals
  needed").
- The screen text in contracts/ui-routes.md "Screen text not in requirements" and the three
  Complexity Tracking items in plan.md still need the product owner's OK. Use the proposed
  wording until then.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: US1-US4 from spec.md
- Paths:
  - main code: `src/main/java/com/freshbite/...` and `src/main/resources/...`
  - tests: `src/test/java/com/freshbite/...`

  (plan.md "Project Structure")
- In Bash use `./mvnw`; commands for the user are written for cmd (`mvnw`).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: confirm the toolchain and a green baseline, then add the configuration that both
changes need.

- [X] T001 Set `JAVA_HOME` to `C:\Program Files\Java\jdk-22` (Bash: `/c/Program Files/Java/jdk-22`), put its `bin` first on `PATH`, and run `./mvnw -B verify`. Write down the real baseline summary line (expected: 145 tests, 0 failures, 0 errors). Stop and tell the user if the baseline is not green.
- [X] T002 Add the following to src/main/resources/application.properties (no secrets):
  - `server.servlet.session.tracking-modes=cookie` (research.md R12);
  - `server.servlet.session.cookie.same-site=lax` (research.md R12);
  - `spring.jpa.properties.hibernate.jdbc.time_zone=UTC` (R13);
  - `spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 10000` (H2 lock wait, R3).
- [X] T003 [P] Add `spring.datasource.hikari.connection-init-sql=SELECT 1` to src/main/resources/application-mysql.properties. It overrides the H2-only statement from T002 (research.md R3).
- [X] T004 [P] Create src/main/java/com/freshbite/config/TimeConfig.java with a `Clock` bean (`Clock.systemUTC()`). Services and the 30-minute job read the time only through this bean, so tests can fix it (research.md R10).

**Checkpoint**: `./mvnw verify` is still green with the same test count.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: the order tables, the stock lock, the shared messages and helpers used by every
story.

**⚠️ CRITICAL**: no user-story work starts until this phase is complete.

### Tests for the foundation (write first, see them fail)

- [X] T005 [P] Write DubaiTimeTest in src/test/java/com/freshbite/common/DubaiTimeTest.java:
  - `2026-12-18T10:05:00Z` → `18 Dec 2026, 14:05 Dubai time`;
  - midnight around the date line: `2026-12-18T20:30:00Z` → `19 Dec 2026, 00:30 Dubai time`;
  - the same output with the JVM default time zone set to `America/New_York` and the default locale set to `ar-AE` (research.md R13).
- [X] T006 [P] Write OrderStatusTest in src/test/java/com/freshbite/order/OrderStatusTest.java:
  - the six customer labels exactly as in data-model.md "Enum: OrderStatus" (FR-019a);
  - the transitions this feature allows (AWAITING_PAYMENT → NEW, AWAITING_PAYMENT → CANCELLED) are allowed;
  - NEW → AWAITING_PAYMENT and CANCELLED → NEW are refused (data-model.md "State transitions").
- [X] T007 [P] Write CustomerOrderRepositoryTest in src/test/java/com/freshbite/order/CustomerOrderRepositoryTest.java (`@DataJpaTest`, profile `test`):
  - an order with two lines saves and reads back by data-model.md `CustomerOrder.publicId`;
  - a second order with the same `CustomerOrder.publicId` is refused (unique);
  - `CustomerOrder.total` `160.00` and `OrderLine.unitPrice` `65.00` keep scale 2;
  - `CustomerOrder.createdAt` round-trips as the same `Instant`;
  - `findByStripeSessionId` finds a card order;
  - lines come back in insert order (data-model.md `CustomerOrder.lines`).
- [X] T008 [P] Add tests to src/test/java/com/freshbite/menu/MenuItemRepositoryTest.java: `findAllByIdInForUpdate` returns only the requested dishes, in id order, including hidden ones (research.md R3).
- [X] T009 [P] Write ApplicationPropertiesTest in src/test/java/com/freshbite/config/ApplicationPropertiesTest.java. It reads the properties files under src/main/resources as text and checks:
  - none contains `sk_test_`, `sk_live_`, `rk_` or `whsec_` values (SEC-1);
  - application.properties sets `tracking-modes=cookie` and `same-site=lax`;
  - application-mysql.properties replaces the H2 `SET LOCK_TIMEOUT` statement (research.md R3).
- [X] T010 [P] Add tests to src/test/java/com/freshbite/cart/CartServiceTest.java: `empty(cart)` removes every line, and the header summary then shows `0 items · 0.00 AED` (data-model.md "Session data").

### Implementation for the foundation

- [X] T011 Add the F3 messages to src/main/java/com/freshbite/common/UserMessages.java, word for word from data-model.md "Exact messages used by this feature": `NAME_INVALID`, `MOBILE_INVALID`, `ADDRESS_INVALID`, `NO_LONGER_AVAILABLE` (formatted with `Locale.ROOT`) and `ORDER_NOT_FOUND`.
- [X] T012 [P] Create src/main/java/com/freshbite/common/DubaiTime.java per research.md R13 (Asia/Dubai, `d MMM yyyy, HH:mm` with `Locale.ENGLISH`, plus " Dubai time").
- [X] T013 [P] Create src/main/java/com/freshbite/order/OrderStatus.java: the six codes, each with its customer label, and `canMoveTo` for this feature's transitions only (data-model.md "Enum: OrderStatus", "State transitions").
- [X] T014 [P] Create src/main/java/com/freshbite/order/PaymentMethod.java: `CASH` ("Cash on delivery") and `CARD` ("Card") (data-model.md "Enum: PaymentMethod").
- [X] T015 Create the `@Entity` src/main/java/com/freshbite/order/CustomerOrder.java mapped to `customer_order`. Map exactly data-model.md `CustomerOrder.id`, `CustomerOrder.publicId`, `CustomerOrder.orderNumber`, `CustomerOrder.customerId`, `CustomerOrder.customerName`, `CustomerOrder.mobile`, `CustomerOrder.address`, `CustomerOrder.status`, `CustomerOrder.paymentMethod`, `CustomerOrder.paid`, `CustomerOrder.stripeSessionId`, `CustomerOrder.total`, `CustomerOrder.createdAt` and `CustomerOrder.lines`, with their column names, lengths, precision, nullability and unique constraints. Also:
  - the `(status, created_at)` index;
  - no public setters for the price or the total;
  - `toString` without the name, mobile or address (PRI-3).
- [X] T016 Create the `@Entity` src/main/java/com/freshbite/order/OrderLine.java mapped to `order_line`. Map exactly data-model.md `OrderLine.id`, `OrderLine.order`, `OrderLine.menuItemId`, `OrderLine.itemName`, `OrderLine.unitPrice` and `OrderLine.quantity`, plus the derived `OrderLine.lineTotal()` (scale 2).
- [X] T017 Create src/main/java/com/freshbite/order/CustomerOrderRepository.java with:
  - `findByPublicId`;
  - `findByStripeSessionId`;
  - `findByIdForUpdate` (`@Lock(PESSIMISTIC_WRITE)`, research.md R9);
  - `findAwaitingPaymentCreatedBefore(Instant)` (status AWAITING_PAYMENT, research.md R10).
- [X] T018 Add `findAllByIdInForUpdate(Collection<Long> ids)` to src/main/java/com/freshbite/menu/MenuItemRepository.java (`@Lock(PESSIMISTIC_WRITE)`, ordered by id, research.md R3).
- [X] T019 [P] Add the `customer_order` and `order_line` tables to src/main/resources/db/mysql/schema.sql exactly as in data-model.md "MySQL schema additions".
- [X] T020 [P] Add `public void empty(Cart cart)` to src/main/java/com/freshbite/cart/CartService.java (data-model.md "Session data"). `Cart` gets no public setters.
- [X] T021 Create src/main/java/com/freshbite/common/OrderNotFoundException.java. Map it to HTTP 404 and the view `order/not-found` (a `@ControllerAdvice` in `common`). Create src/main/resources/templates/order/not-found.html with the site layout, the text `Order not found.`, a "Back to the menu" button, and no order data (contracts/ui-routes.md "Error pages").

**Checkpoint**: `./mvnw verify` green; T005-T010 pass.

---

## Phase 3: User Story 1 - Place a cash-on-delivery order (Priority: P1) 🎯 MVP

**Goal**: a visitor with a filled cart checks out with name, mobile and address, pays cash on
delivery, and lands on the confirmation page. The stock is reduced and the cart is empty.

**Independent Test**: quickstart.md step 2 (rows 2.1-2.9), and `OrderServiceTest`,
`OrderConcurrencyTest`, `CheckoutPageTest` and `CheckoutFetchTest` green.

### Tests for User Story 1 (write first, see them fail)

- [X] T022 [P] [US1] Write CheckoutValidationTest in src/test/java/com/freshbite/order/CheckoutValidationTest.java with every **Name**, **Address** and **All fields** case in plan.md "Test plan" (✱ exact messages). This covers data-model.md `CheckoutForm.name` → `CustomerOrder.customerName` and `CheckoutForm.address` → `CustomerOrder.address`, including 80 Arabic letters counted as 80.
- [X] T023 [P] [US1] Write MobileNumbersTest in src/test/java/com/freshbite/order/MobileNumbersTest.java with every **Mobile** case in plan.md "Test plan" (data-model.md `CheckoutForm.mobile` → `CustomerOrder.mobile`, the international form).
- [X] T024 [P] [US1] Write OrderServiceTest in src/test/java/com/freshbite/order/OrderServiceTest.java (`@SpringBootTest`, profile `test`, its own dishes) with every **Order rules** case in plan.md "Test plan":
  - happy path;
  - a price change before and after ordering;
  - ✱ a hidden dish, ✱ stock 0, ✱ only N left, and ✱ an empty cart;
  - 0 orders, stock unchanged and cart unchanged after every refusal;
  - a forced failure after the stock change rolls everything back (a test-only failing bean);
  - `FB-0001`/`FB-0002`, and `FB-10000` for id 10000;
  - the UUID is version 4 and unique over 1,000 orders;
  - the stored mobile is `+971…`;
  - total = Σ lines.
- [X] T025 [P] [US1] Write OrderConcurrencyTest in src/test/java/com/freshbite/order/OrderConcurrencyTest.java:
  - `@RepeatedTest(5)`: 20 threads behind a `CountDownLatch`, each with its own `Cart`, order the last Om Ali → exactly 1 order, 19 × ✱ `Om Ali is no longer available.`, stock 0;
  - two orders locking the same two dishes in opposite cart order both finish, with no deadlock (research.md R3, SC-003).
- [X] T026 [P] [US1] Write CheckoutPageTest in src/test/java/com/freshbite/order/CheckoutPageTest.java (MockMvc, **plain-form path**) with every **Checkout page, plain** case in plan.md "Test plan" that does not involve a card:
  - the GET markup, including the cash-only payment fieldset with a legend in Change 1;
  - ✱ empty cart;
  - 303 to `/orders/{uuid}`;
  - ✱ field errors with `aria-invalid`, `aria-describedby` and `autofocus`, and the typed values kept;
  - ✱ sold-out line and ✱ only-N-left line marks;
  - the same token twice gives one order; an unknown token gives 0 orders;
  - ignored `total`/`price`/`unitPrice`;
  - `paymentMethod=BITCOIN` → 400;
  - no CSRF → 403 with the cart unchanged;
  - no `cc-*`/`card*`/`cvc` inputs;
  - no redirect ever contains `#`;
  - after `GET /checkout`, the same session's cart is changed (1 Koshari added, Basbousa removed) before the post → the order contains the cart as it was at the post, and the confirmation page and total match it (spec edge case "changes the cart in another tab").
- [X] T027 [P] [US1] Write CheckoutFetchTest in src/test/java/com/freshbite/order/CheckoutFetchTest.java (MockMvc with `X-Requested-With: fetch`, **fetch path**) with every **Checkout, fetch** case in plan.md "Test plan" that does not involve a card:
  - 200 `{ok, redirect}`;
  - 422 `fieldErrors` ✱, `lineErrors` ✱ and `cartEmpty` ✱;
  - the same token twice gives the same redirect;
  - no CSRF → 403;
  - no `Exception`/`SQL`/stack trace in any JSON body (contracts/ui-routes.md "Background request");
  - the cart is changed between `GET /checkout` and the post → the order matches the cart at the post (same case as T026).
- [X] T028 [P] [US1] Add tests to src/test/java/com/freshbite/cart/CartPageTest.java:
  - `GET /cart` with an orderable line shows a link `Go to checkout` to `/checkout`, and the note `Cash on delivery or card.`;
  - a cart whose lines are all marked shows no checkout link;
  - the old text `opens with the checkout feature` is gone (FR-001, contracts/ui-routes.md "Cart page change").
- [X] T029 [P] [US1] Write OrderLoggingTest in src/test/java/com/freshbite/order/OrderLoggingTest.java (`OutputCaptureExtension`): placing a cash order logs the order number, but not the name, mobile or address (FR-036, PRI-3).
- [X] T030 [P] [US1] Write CheckoutLoadTest in src/test/java/com/freshbite/order/CheckoutLoadTest.java (`RANDOM_PORT`, JDK `HttpClient` with a cookie jar and the CSRF token from the page):
  - one cash order end to end answers in under 3 s;
  - 20 parallel cash orders for different dishes all answer in under 3 s (PERF-2, SC-002);
  - in Change 2 (after T058), a card order with `FakePaymentGateway` answers in under 3 s.
- [X] T031 [P] [US1] Extend the markup tests in src/test/java/com/freshbite/web/ for `GET /checkout` and the confirmation page:
  - AccessibilityMarkupTest: viewport meta; a `<label for>` for name, mobile and address; the radios in a fieldset with a legend; `autocomplete` `name`/`tel`/`street-address`; `inputmode="tel"`.
  - LookAndFeelMarkupTest: no `style=""`; `/js/checkout.js` served locally; the CSS for `.field`, `.pay-choice`, `.status-pill` and `.checkout-layout` exists.
  - DesignTokensTest: the new CSS uses only `var(--fb-…)` for colours, spacing, radii and shadows; inputs have `min-height` at least 48 px.
  - PageStatesTest: the checkout states empty, field errors, refused line and busy hook (`aria-busy`) have their markup.
  - ErrorPageTest: the order-not-found 404 contains no `Exception`, `SQL` or stack trace.

### Implementation for User Story 1

- [X] T032 [P] [US1] Create src/main/java/com/freshbite/order/CheckoutForm.java with data-model.md `CheckoutForm.name`, `CheckoutForm.mobile`, `CheckoutForm.address`, `CheckoutForm.paymentMethod` and `CheckoutForm.checkoutToken`, kept as typed. Create src/main/java/com/freshbite/order/CheckoutErrors.java (field → message and dishId → message, in check order). Bind only these fields in the controller (`@InitBinder setAllowedFields`).
- [X] T033 [P] [US1] Create src/main/java/com/freshbite/order/MobileNumbers.java: the R-2 check and `toInternational`, per research.md R8 and data-model.md `CustomerOrder.mobile`.
- [X] T034 [US1] Create src/main/java/com/freshbite/order/CheckoutService.java with `validate(CheckoutForm)`, per research.md R8:
  - name: data-model.md `CustomerOrder.customerName`, with the letter and code-point rules;
  - mobile: through `MobileNumbers`;
  - address: data-model.md `CustomerOrder.address`;
  - payment method: data-model.md `CheckoutForm.paymentMethod`. Anything other than `CASH`/`CARD` raises an exception mapped to 400.

  It returns the stripped and normalised values for storage.
- [X] T035 [P] [US1] Create src/main/java/com/freshbite/order/PlaceOrderResult.java (placed / refused; the card-unavailable variant comes in US2). Also create src/main/java/com/freshbite/order/OrderView.java and OrderLineView.java with the formatted texts: AED through `AedFormat`, the status label, the `DubaiTime` time and the payment method name.
- [X] T036 [US1] Create src/main/java/com/freshbite/order/OrderService.java with `@Transactional placeOrder(Cart, CheckoutForm)`, following the steps of research.md R4:
  - empty cart → ✱ `CART_EMPTY`;
  - validate;
  - `findAllByIdInForUpdate` on the cart's dish ids;
  - for each line in cart order: hidden or stock 0 → ✱ `NO_LONGER_AVAILABLE`; quantity > stock → ✱ `ONLY_N_LEFT`; collect them all;
  - refused → throw so the transaction rolls back, and return `refused`;
  - otherwise build `CustomerOrder`:
    - data-model.md `CustomerOrder.publicId`, a UUID set before the save;
    - `CustomerOrder.status` NEW and `CustomerOrder.paid` false for cash (FR-018);
    - `CustomerOrder.createdAt` from the `Clock`;
  - build the lines, copying data-model.md `OrderLine.itemName` and `OrderLine.unitPrice` from the locked rows (R-5) with `OrderLine.quantity` and `OrderLine.menuItemId`;
  - set data-model.md `CustomerOrder.total` = Σ `OrderLine.lineTotal()`;
  - reduce the stock (data-model.md "Changes to `menu_item.stock`");
  - save and flush, then set data-model.md `CustomerOrder.orderNumber` = `FB-%04d` of `CustomerOrder.id` (research.md R6);
  - register `afterCommit` → `cartService.empty(cart)`;
  - log one INFO line with the order number only.

  Also add `@Transactional(readOnly = true) OrderView view(String publicId)`. It throws `OrderNotFoundException` unless `publicId` is a canonical lower-case UUID of an existing order (research.md R6).
- [X] T037 [US1] Create src/main/java/com/freshbite/order/CheckoutController.java:
  - `GET /checkout`: the empty-cart state, or the summary from `CartService.view` plus a form with a new one-time token, stored in session `checkoutTokens` (keep the last 5; data-model.md "Session data", research.md R7).
  - `POST /checkout`, plain form: 303 to `/orders/{publicId}`, or the page rendered again with errors, the typed values and the line marks. An already-used token → 303 to the same target. An unknown token → the page again with nothing created.
  - `POST /checkout` with `headers = "X-Requested-With=fetch"`: JSON 200 / 422 per contracts/ui-routes.md "Background request".
  - The controller only translates HTTP; every rule stays in the services.
- [X] T038 [US1] Create src/main/java/com/freshbite/order/OrderPageController.java: `GET /orders/{publicId}` → `order/confirmation` with `OrderView`, or `OrderNotFoundException` → 404 (contracts/ui-routes.md "GET /orders/{publicId}").
- [X] T039 [US1] Update src/main/java/com/freshbite/config/SecurityConfig.java: permit `GET /checkout`, `GET /orders/*` and `POST /checkout`; keep CSRF on and deny-by-default (contracts/ui-routes.md "Security configuration"; payment routes come in US2).
- [X] T040 [US1] Create src/main/resources/templates/checkout.html (layout, mobile-first):
  - the summary card with the lines, F2 marks and total, and a link back to `/cart`;
  - a form with a label above each field, the hint `e.g. 0501234567`, and a `fieldset` with `legend` `Payment` holding only `Cash on delivery` (checked);
  - a hidden token;
  - the `Place order` button;
  - each error in `<p id="{field}-error" class="field__error" role="alert">` under its field;
  - a `role="alert"` box for form-level messages;
  - the empty-cart state with `Your cart is empty.` and `Browse the menu`.

  Use the wording from contracts/ui-routes.md "Screen text not in requirements". All customer values go through `th:text`.
- [X] T041 [US1] Create src/main/resources/templates/order/confirmation.html:
  - `Order FB-0007`;
  - the status pill with the customer label only;
  - the payment method and `Paid`/`Not paid`;
  - the placed time in Dubai time;
  - the copied lines and total;
  - `Deliver to` with the name, the `+971…` mobile and the address;
  - a `role="alert"` box for the flash `paymentMessage` (contracts/ui-routes.md "GET /orders/{publicId}"; the keep-private note and `noindex` come in US4).
- [X] T042 [US1] Update src/main/resources/templates/cart.html: replace the disabled checkout button and its note with a primary link button `Go to checkout` to `/checkout`. Show it only when the cart has an orderable line, and change the note to `Cash on delivery or card.` (contracts/ui-routes.md "Cart page change"). Add a `hasOrderableLine` flag to `CartView` in src/main/java/com/freshbite/cart/CartView.java if it is missing.
- [X] T043 [US1] Add the checkout and confirmation components to src/main/resources/static/css/site.css, reusing the existing tokens (research.md R16):
  - `.checkout-layout`: one column below 1024 px; from 1024 px the form on the left and a sticky summary on the right;
  - `.field`, `.field__label`, `.field__hint`, `.field__error`, and `[aria-invalid="true"]` with a red border;
  - `.pay-choice` radio cards at least 48 px tall, with hover, pressed, focus and checked styles;
  - `.status-pill` variants for all 6 statuses;
  - `.order-lines`.

  Any new token goes at the top with the others, is named, and is used at least once. Animations respect `prefers-reduced-motion`. No width above 375 px.
- [X] T044 [US1] Create src/main/resources/static/js/checkout.js and include it only on checkout.html. Plain JavaScript in an IIFE (contracts/ui-routes.md "Background request", research.md R15):
  - read the CSRF meta tags;
  - on submit: `fetch` POST with `X-Requested-With: fetch`;
  - set the busy button (`Placing order…`, `aria-busy`, disabled) and ignore a repeat press;
  - 200 → `location.assign(redirect)`;
  - 422/503 → render the field errors, line marks and form message exactly like the server markup, set `aria-invalid`/`aria-describedby`, and focus the first wrong field. Never clear the typed values;
  - a non-JSON answer → `form.submit()`;
  - a network error → the 001 offline toast pattern.

  Never change `location.hash`.
- [X] T045 [US1] Run `./mvnw -B verify` and make T022-T031 pass by fixing the code, never the tests. Report the real summary line.

**Checkpoint**: US1 works on its own: a cash order is placed end to end with the plain form and
with `fetch`.

---

## Phase 4: User Story 4 - Come back to my order later (Priority: P3)

**Goal**: the confirmation page reopens through its private link in any browser; plain numbers,
order numbers and changed links never open an order.

**Independent Test**: quickstart.md row 2.5, and `OrderPageTest` green.

### Tests for User Story 4 (write first, see them fail)

- [X] T046 [P] [US4] Write OrderPageTest in src/test/java/com/freshbite/order/OrderPageTest.java with every **Confirmation** case in plan.md "Test plan":
  - opens in a new session with every field of FR-019 and the label `Received`;
  - ✱ `Order not found.` with 404 for `/orders/12`, `/orders/FB-0012`, one changed character, an upper-case UUID and an unknown UUID, and the 404 body contains none of the order's data;
  - a stored `<b>Mona</b>` is shown escaped;
  - the `noindex` meta is present;
  - the `Referrer-Policy: same-origin` header is present;
  - for all 6 statuses (set through the repository), the label shows and the code never does;
  - the keep-private note is present (FR-020).

### Implementation for User Story 4

- [X] T047 [US4] Add to src/main/resources/templates/order/confirmation.html:
  - `<meta name="robots" content="noindex">` (through a layout fragment parameter);
  - the `notice--private` box with the FR-020 text from contracts/ui-routes.md "Screen text not in requirements".

  Add the `.notice--private` style to src/main/resources/static/css/site.css using tokens.
- [X] T048 [US4] Set the header `Referrer-Policy: same-origin` for every response in src/main/java/com/freshbite/config/SecurityConfig.java (research.md R12).
- [X] T049 [US4] Make sure `OrderService.view` in src/main/java/com/freshbite/order/OrderService.java gives exactly the same 404 answer for a malformed, an upper-case and an unknown id. A malformed id is refused before any database query (research.md R6). Run `./mvnw -B verify` and report the real summary line.

**Checkpoint**: Change 1 (F3) is functionally complete.

---

## Phase 5: F3 check and release (Change 1)

**Purpose**: the visual check and a by-hand walk-through before Change 1 is called done.

- [ ] T050 Visual check of the F3 pages at **375 px and 1280 px**, using the headless-Chrome checker kept outside the repository (plan.md Complexity Tracking), against UI-1 to UI-12:
  - no sideways scrolling at 375 px;
  - labels above the inputs, inputs at least 48 px;
  - errors under their fields in the danger colour, with the first wrong field focused;
  - the busy button;
  - the page never moves by itself after a click, and no `#anchor`;
  - every state styled (empty, error, refused line, loading, success);
  - Lighthouse accessibility at least 90.

  Save the screenshots in docs/screenshots/:
  - `checkout-375.png`, `checkout-1280.png`;
  - `checkout-errors-*`;
  - `checkout-refused-*`;
  - `checkout-loading-*`;
  - `checkout-empty-*`;
  - `nojs-checkout-errors-*`;
  - `order-cash-*`;
  - `order-not-found-*`;
  - replace `cart-375.png` and `cart-1280.png`.

  (quickstart.md §5.) Fix every failure without changing a business rule or a message.
- [X] T051 Walk through quickstart.md §2 (rows 2.1-2.9) by hand or with the checker, including the JavaScript-off run, and record the results in this file under "Notes".
- [X] T052 Run `./mvnw -B verify` and report the real summary line (tests run, failures, errors). Give the user the commit suggestion for Change 1 on a feature branch, not `master`. Do not commit unless asked.

**Checkpoint**: Change 1 (F3) done.

---

## Phase 6: F4 setup (Change 2)

**Purpose**: the approved Stripe library, the configuration and the shared payment types.

- [X] T053 Add `com.stripe:stripe-java` `35.0.0` to pom.xml (approved 2026-12-18, plan.md "Approvals needed"). Run `./mvnw -B -q dependency:tree -Dincludes=com.stripe` and check that no other new direct dependency was added.
- [X] T054 [P] Add `freshbite.stripe.secret-key=${FRESHBITE_STRIPE_SECRET_KEY:}` and `freshbite.stripe.webhook-secret=${FRESHBITE_STRIPE_WEBHOOK_SECRET:}` to src/main/resources/application.properties. Set **no** values (SEC-1, research.md R2).
- [X] T055 [P] Add `freshbite.stripe.webhook-secret=test-webhook-secret-not-real` to src/test/resources/application-test.properties. It is a test-only value without the `whsec_` prefix, so T009 still passes (research.md R14).
- [X] T056 [P] Add the F4 messages to src/main/java/com/freshbite/common/UserMessages.java, word for word from data-model.md "Exact messages used by this feature": `PAYMENT_FAILED`, `PAYMENT_NOT_CONFIRMED` and `CARD_UNAVAILABLE`.
- [X] T057 [P] Create src/main/java/com/freshbite/payment/PaymentGateway.java (`createCheckout`, `status`, `expire`), CheckoutSession.java (`sessionId`, `redirectUrl`), ProviderStatus.java (`PAID`, `OPEN`, `CLOSED`) and PaymentUnavailableException.java (research.md R2).
- [X] T058 [P] Create the test helper src/test/java/com/freshbite/payment/FakePaymentGateway.java. It can be scripted to return PAID, OPEN or CLOSED, to throw `PaymentUnavailableException`, and to record `createCheckout` and `expire` calls (research.md R14).

**Checkpoint**: `./mvnw verify` green; the dependency is present but not used yet.

---

## Phase 7: User Story 2 - Pay by card on the payment provider's page (Priority: P2)

**Goal**: a card order is created as AWAITING_PAYMENT. The visitor pays on Stripe's page (or on
the practice page), and the order becomes paid and NEW only after the server confirms it.

**Independent Test**: quickstart.md §3 rows 3.1-3.2 and §4 "Success", "3-D Secure" and "Webhook
only"; `PaymentServiceTest`, `StripePaymentGatewayTest`, `StripeWebhookTest` and
`SimulatedPaymentPageTest` (pay path) green.

### Tests for User Story 2 (write first, see them fail)

- [X] T059 [P] [US2] Write PaymentGatewayConfigTest in src/test/java/com/freshbite/payment/PaymentGatewayConfigTest.java (`ApplicationContextRunner`), with every **Startup guards** case in plan.md "Test plan":
  - `prod` + an empty key fails;
  - `prod` + a key + an empty webhook secret fails;
  - not `prod` + `sk_live_x` fails;
  - an empty key gives the simulated gateway;
  - `sk_test_x` gives the Stripe gateway;
  - the key never appears in the log output.
- [X] T060 [P] [US2] Write StripePaymentGatewayTest in src/test/java/com/freshbite/payment/StripePaymentGatewayTest.java with every **Stripe adapter** case in plan.md "Test plan", against a JDK `com.sun.net.httpserver.HttpServer` stub:
  - `currency=aed`, fils amounts and the 16000 total (FR-022), `mode=payment`, `expires_at` = placed + 1860 s (settled at implementation, research.md R5);
  - the success URL with `{CHECKOUT_SESSION_ID}`, the cancel URL with the public id, `client_reference_id`;
  - **no** name, mobile or address in the request;
  - the status mapping;
  - a closed port or a 500 → `PaymentUnavailableException`;
  - the stub waits 3 s before answering → `PaymentUnavailableException` in under 2.5 s (the read timeout, research.md R5).
- [X] T061 [P] [US2] Write PaymentServiceTest in src/test/java/com/freshbite/payment/PaymentServiceTest.java (`@SpringBootTest` with `FakePaymentGateway` as a `@Primary` test bean) covering the **Payment rules** cases **Card placement**, **Provider down**, **Return** and **Not paid by return URL** in plan.md "Test plan". Check data-model.md `CustomerOrder.status` AWAITING_PAYMENT → NEW, `CustomerOrder.paid`, and that `CustomerOrder.stripeSessionId` is stored (FR-021, FR-024, FR-025, FR-027, FR-029, SC-006).
- [X] T062 [P] [US2] Write StripeWebhookTest in src/test/java/com/freshbite/payment/StripeWebhookTest.java (MockMvc; the test builds HMAC-SHA256 `Stripe-Signature` headers with the T055 secret) with every **Webhook** case in plan.md "Test plan":
  - signed and paid → 200 and the order paid;
  - ✱ a bad or missing signature, or a stale timestamp → 400 and no change;
  - the same event twice → paid once;
  - other event types → 200 and ignored;
  - no CSRF needed for the webhook, while `POST /checkout` without CSRF is still 403;
  - no webhook secret → 404.
- [X] T063 [P] [US2] Write SimulatedPaymentPageTest in src/test/java/com/freshbite/payment/SimulatedPaymentPageTest.java covering the **Practice page** pay cases in plan.md "Test plan":
  - the banner, `160.00 AED` and the two buttons;
  - no `<input>` apart from `_csrf`;
  - Pay → `/payment/return` → paid;
  - pay without CSRF → 403;
  - with a Stripe key set, `/payment/simulated/x` is not served.
- [X] T064 [P] [US2] Write the return cases of PaymentPageTest in src/test/java/com/freshbite/payment/PaymentPageTest.java:
  - `GET /payment/return` with PAID → 303 to `/orders/{uuid}`, showing `Received` and `Paid`;
  - with OPEN, in the session that placed the order → 303 with the ✱ flash `We could not confirm your payment.`;
  - with OPEN, from another session → 200 not-confirmed page with ✱ `We could not confirm your payment.`, no `Location` header, and no order data in the body;
  - with PAID, from another session → 303 to the order (a timed-out session still reaches it);
  - ✱ an unknown `session_id=cs_test_fake` → the not-confirmed page, nothing changed;
  - an AWAITING_PAYMENT order page shows `Waiting for payment`.
- [X] T065 [P] [US2] Add card cases to src/test/java/com/freshbite/order/CheckoutPageTest.java and src/test/java/com/freshbite/order/CheckoutFetchTest.java:
  - **P**: card → 303 to the gateway URL;
  - **F**: card → 200 `{ok, redirect}` with the gateway URL;
  - **P+F**: ✱ provider unreachable → `Card payment is unavailable right now. Please choose cash on delivery.` (P: 200 page with the alert; F: 503), 0 orders, stock unchanged, cart kept;
  - **P+F**: the same token twice while AWAITING_PAYMENT → the same payment URL;
  - the `Card` radio is present.

### Implementation for User Story 2

- [X] T066 [P] [US2] Create src/main/java/com/freshbite/payment/StripePaymentGateway.java on `StripeClient` (research.md R1, R5):
  - connect timeout 1 s, read timeout 2 s, 0 retries;
  - a Checkout Session with `mode=payment`, `allowed_payment_method_types=[card]` (research.md R1), one line item per data-model.md `OrderLine` (`currency=aed`, `unit_amount` = `OrderLine.unitPrice` in fils via `movePointRight(2).intValueExact()`, `quantity` = `OrderLine.quantity`, the name from `OrderLine.itemName`);
  - `client_reference_id` = `CustomerOrder.publicId`, and `metadata.order_number`;
  - `expires_at` = `CustomerOrder.createdAt` + 30 min + 60 s (research.md R5);
  - the success and cancel URLs from the current request;
  - `status` maps `payment_status`/`status` to PAID/OPEN/CLOSED;
  - `expire` ignores "already expired";
  - every `StripeException` or I/O error → `PaymentUnavailableException`;
  - never log the key or Stripe objects.

  First check the exact builder methods of 35.0.0 for the API base, timeouts and retries (research.md R1 "To check at implementation") and the 30-minute `expires_at` minimum.
- [X] T067 [P] [US2] Create src/main/java/com/freshbite/payment/SimulatedPaymentGateway.java: an in-memory `ConcurrentHashMap` of `sim_` + UUID sessions holding OPEN/PAID/EXPIRED, the amount in fils and the expiry time from the `Clock`. `redirectUrl` is `/payment/simulated/{sessionId}`; `markPaidByVisitor` and `cancel` are used by its controller; an unknown session → CLOSED (research.md R11).
- [X] T068 [US2] Create src/main/java/com/freshbite/payment/PaymentGatewayConfig.java. It chooses the gateway from `freshbite.stripe.secret-key`, applies every startup guard of research.md R2, and logs which gateway is in use without the key.
- [X] T069 [US2] Extend src/main/java/com/freshbite/order/OrderService.java and PlaceOrderResult.java for `CARD`:
  - the same transaction as cash, but data-model.md `CustomerOrder.status` = AWAITING_PAYMENT;
  - after the order number is set, call `PaymentGateway.createCheckout` **inside** the transaction and store data-model.md `CustomerOrder.stripeSessionId`;
  - `PaymentUnavailableException` → roll back everything and return `cardUnavailable` (✱ `CARD_UNAVAILABLE`, research.md R5, FR-029).
- [X] T070 [US2] Create src/main/java/com/freshbite/payment/PaymentService.java with:
  - `confirmReturn(sessionId)`: unknown → not confirmed; gateway PAID → `markPaid`; otherwise not confirmed;
  - `markPaid(sessionId)`: `findByIdForUpdate`, then AWAITING_PAYMENT → NEW with data-model.md `CustomerOrder.paid` = true; an order already NEW and paid → no change (FR-027);
  - one INFO log line with the order number only (research.md R9).
- [X] T071 [US2] Create src/main/java/com/freshbite/payment/PaymentController.java with `GET /payment/return` per contracts/ui-routes.md "GET /payment/return", and src/main/resources/templates/payment/not-confirmed.html (heading `Payment not confirmed`, ✱ `We could not confirm your payment.`, the `Back to the menu` button).
- [X] T072 [US2] Create src/main/java/com/freshbite/payment/StripeWebhookController.java: `POST /payment/webhook` reads the raw body and checks it with `Webhook.constructEvent` per contracts/ui-routes.md "POST /payment/webhook". It answers 404 when no webhook secret is set and never logs the body.
- [X] T073 [US2] Create src/main/java/com/freshbite/payment/SimulatedPaymentController.java (a bean only when the simulated gateway is active) and src/main/resources/templates/payment/simulated.html per contracts/ui-routes.md "Practice payment page": the banner, `Pay for order FB-0007`, the amount, the Pay and Cancel forms with CSRF, and **no** inputs. Add the `.practice-banner` style to src/main/resources/static/css/site.css using tokens.
- [X] T074 [US2] Update src/main/java/com/freshbite/config/SecurityConfig.java: permit `GET /payment/return`, `/payment/cancel` and `/payment/simulated/*`, and `POST /payment/simulated/*/pay`, `/payment/simulated/*/cancel` and `/payment/webhook`. Use `csrf.ignoringRequestMatchers("/payment/webhook")` **only** (contracts/ui-routes.md "Security configuration").
- [X] T075 [US2] Update src/main/java/com/freshbite/order/CheckoutController.java:
  - card success → plain 303 to the gateway URL / fetch 200 `{redirect}`;
  - `cardUnavailable` → plain page with the alert / fetch 503;
  - store session `pendingCardOrder` = data-model.md `CustomerOrder.publicId` (data-model.md "Session data").
- [X] T076 [US2] Add the `Card` radio to src/main/resources/templates/checkout.html, with its small text (`Pay securely on Stripe's page.`, or with the simulated gateway `Practice payment page (no real card).`), per contracts/ui-routes.md "Screen text not in requirements". Cash stays checked by default.
- [X] T077 [US2] Run `./mvnw -B verify` and make T059-T065 pass by fixing the code. Report the real summary line.

**Checkpoint**: a card order can be paid with the practice page and with the Stripe adapter
(stub); nothing is marked paid without the provider.

---

## Phase 8: User Story 3 - Failed, cancelled or faked payments never count as paid (Priority: P2)

**Goal**: a declined or cancelled card payment, a browser Back, or 30 minutes without payment
cancels the order, returns the stock and closes the payment page. After Cancel or Back the
dishes are back in the cart. A payment confirmed after cancellation never reopens the order.

**Independent Test**: quickstart.md §3 rows 3.3-3.6 and §4 "Declined", "Customer cancels" and
"Fake return"; `PaymentServiceTest` (cancel cases), `UnpaidOrderJobTest` and `PaymentPageTest`
green.

### Tests for User Story 3 (write first, see them fail)

- [X] T078 [P] [US3] Add the **Cart refill** cases in plan.md "Test plan" to src/test/java/com/freshbite/cart/CartServiceTest.java:
  - lines come back;
  - a smaller quantity is replaced and never doubled;
  - capped at 20;
  - a sold-out dish comes back marked ✱ `Sorry, Hawawshi is not available right now.` and is left out of the total (FR-030).
- [X] T079 [P] [US3] Add the **Cancel**, **Paid after cancel** and **Back** cases in plan.md "Test plan" to src/test/java/com/freshbite/payment/PaymentServiceTest.java:
  - ✱ `Payment failed. Try another card or choose cash on delivery.`;
  - data-model.md `CustomerOrder.status` CANCELLED, `CustomerOrder.paid` false, stock +2, `expire` called, cart refilled;
  - the provider already PAID → paid, not cancelled;
  - paid after cancel → CANCELLED + paid = true, `CustomerOrder.stripeSessionId` kept, stock unchanged (FR-028, FR-030, FR-031);
  - stock returned for a dish hidden in the meantime, capped at 10,000.
- [X] T080 [P] [US3] Write UnpaidOrderJobTest in src/test/java/com/freshbite/payment/UnpaidOrderJobTest.java with every **30-minute job** case in plan.md "Test plan", using a fixed `Clock`:
  - 29:59 → untouched;
  - 30:00 → CANCELLED, stock returned, `expire` called, the cart **not** refilled;
  - provider PAID → marked paid instead;
  - provider unreachable → skipped, then handled on the next run;
  - an error on order A does not stop order B;
  - `expire` answers "session already complete" → the order is marked paid, never cancelled;
  - cash orders never touched (FR-040, SC-009).
- [X] T081 [P] [US3] Add the cancel and Back cases to src/test/java/com/freshbite/payment/PaymentPageTest.java:
  - `GET /payment/cancel?order=` → 303 to `/checkout`; the page shows ✱ `Payment failed…`, the name, mobile and address filled in, and the cart refilled;
  - a cancel from another session → the order cancelled, but that session's cart untouched and no details shown;
  - ✱ an unknown `order` → 404 `Order not found.`;
  - a cancel for an order already paid or cancelled → 303 to `/orders/{uuid}` with no change;
  - **Back**: `GET /checkout` with a session `pendingCardOrder` still AWAITING_PAYMENT → ✱ `Payment failed…`, the order cancelled and the cart refilled;
  - `GET /`, `GET /cart` with a pending order → no change;
  - the session cookie in a response has `SameSite=Lax` (research.md R12);
  - **P+F**: placing a new order after the failure works with cash.
- [X] T082 [P] [US3] Add the cancel and expiry cases to src/test/java/com/freshbite/payment/SimulatedPaymentPageTest.java:
  - Cancel → ✱ `Payment failed…`;
  - after expiry, Pay → ✱ `We could not confirm your payment.` and still not paid (FR-028, FR-040).
- [X] T083 [P] [US3] Add the payment cases to src/test/java/com/freshbite/order/OrderLoggingTest.java: placing, paying, cancelling and expiring card orders logs no name, mobile, address, `4242` or `sk_test` value (FR-036).

### Implementation for User Story 3

- [X] T084 [P] [US3] Add `public void refill(Cart cart, Map<Long, Integer> lines)` to src/main/java/com/freshbite/cart/CartService.java: replace a smaller quantity, never add, cap at 20 (data-model.md "Session data", FR-030).
- [X] T085 [US3] Add `cancel(CustomerOrder)` to src/main/java/com/freshbite/order/OrderService.java: lock the order's dish rows in id order, add each data-model.md `OrderLine.quantity` back to stock (capped at 10,000), and set data-model.md `CustomerOrder.status` = CANCELLED (data-model.md "Changes to `menu_item.stock`"). Refused unless the status is AWAITING_PAYMENT in this feature.
- [X] T086 [US3] Extend src/main/java/com/freshbite/payment/PaymentService.java (research.md R9, R10):
  - A shared private step `settle(order)`, in the order of research.md R10:
    1. ask the gateway for the status, outside any transaction and without locks;
    2. if not PAID, call `expire`; if it answers "already complete", ask for the status again;
    3. then, in a separate transaction for this order only (`TransactionTemplate`): `findByIdForUpdate`, check the order is still AWAITING_PAYMENT (otherwise no change), and either `markPaid` or `OrderService.cancel`.
  - `cancelByCustomer(publicId)`: `settle`, then return the lines for the refill when the order was cancelled.
  - `markPaid` on a CANCELLED order: data-model.md `CustomerOrder.paid` = true, status kept, no stock change (FR-031).
  - `cancelExpiredUnpaid(Instant now)`: read `findAwaitingPaymentCreatedBefore(now − 30 min)` without locks, then `settle` each order. When the gateway is unreachable, or any other error happens, log it by order number, skip that order and continue with the rest. No cart refill.
- [X] T087 [US3] Create src/main/java/com/freshbite/payment/UnpaidOrderJob.java (`@Scheduled(fixedDelay = 60000)` → `cancelExpiredUnpaid(clock.instant())`) and add `@EnableScheduling` to src/main/java/com/freshbite/FreshBiteApplication.java. Disable the schedule in src/test/resources/application-test.properties (for example `freshbite.jobs.unpaid-orders.enabled=false` checked by the job), so tests call the service directly.
- [X] T088 [US3] Add `GET /payment/cancel` to src/main/java/com/freshbite/payment/PaymentController.java per contracts/ui-routes.md "GET /payment/cancel":
  - when this session's `pendingCardOrder` matches: refill this session's cart, keep the cancelled order's name, mobile and address for the checkout prefill (flash), then clear `pendingCardOrder`;
  - 303 to `/checkout` with the flash `paymentMessage` = ✱ `PAYMENT_FAILED`.
- [X] T089 [US3] Update `GET /checkout` in src/main/java/com/freshbite/order/CheckoutController.java: if the session's `pendingCardOrder` is still AWAITING_PAYMENT, run the same cancel, refill and message as T088 (browser Back, research.md R9). Show the flash `paymentMessage` in a `role="alert"` box above the form, with the prefilled values, in src/main/resources/templates/checkout.html.
- [X] T090 [US3] Make the simulated sessions expire in src/main/java/com/freshbite/payment/SimulatedPaymentGateway.java and src/main/java/com/freshbite/payment/SimulatedPaymentController.java: `expire` sets EXPIRED, and an expired or past-time session cannot be paid and shows the not-confirmed page. Cancel → 303 to `/payment/cancel?order=…` (research.md R11).
- [X] T091 [US3] Run `./mvnw -B verify` and make T078-T083 pass by fixing the code. Report the real summary line.

**Checkpoint**: every case of the REQUIREMENTS section 9 payment test plan passes against the
fake and simulated gateways.

---

## Phase 9: F4 check and release (Change 2)

**Purpose**: the visual check, the real Stripe test-mode run and the final gate.

- [ ] T092 Visual check of the F4 pages and states at **375 px and 1280 px** with the headless-Chrome checker, against UI-1 to UI-12 (the same list as T050, plus Lighthouse at least 90). Save to docs/screenshots/:
  - `checkout-payment-failed-*`;
  - `order-awaiting-*`;
  - `order-paid-*`;
  - `order-cancelled-*`;
  - `order-not-confirmed-*`;
  - `payment-not-confirmed-*`;
  - `payment-practice-*`;
  - `checkout-375.png`, `checkout-1280.png` again with the Card choice.

  (quickstart.md §5.) Fix every failure without changing a business rule or a message.
- [ ] T093 Walk through quickstart.md §3 (rows 3.1-3.6) with the practice page, and record the results under "Notes".
- [ ] T094 Ask the user to run quickstart.md §4 (Stripe test mode, REQUIREMENTS section 9) with their own `sk_test_…` key, set only in their cmd window, and the optional `stripe listen`. Record the outcome of each case that they report. Never ask them to paste the key into the chat, and never write it to a file.
- [X] T095 Security pass over the changed files:
  - no `cc-`/card inputs;
  - no `th:utext` with customer data;
  - no secrets in tracked files (`git grep -n "sk_test_\|sk_live_\|whsec_"` returns only documentation placeholders);
  - CSRF exempt only for `/payment/webhook`;
  - every log statement holds the order number only.

  Fix whatever it finds.
- [X] T096 Check that spec.md, plan.md, data-model.md and contracts/ui-routes.md still match the code (routes, messages, statuses). Update the documents only where the implementation settled a "check at implementation" item (research.md R1, R5).
- [X] T097 Run `./mvnw -B verify` and report the real summary line (tests run, failures, errors). Give the user the commit suggestion for Change 2 on a feature branch, not `master`. Do not commit unless asked.

**Checkpoint**: Change 2 (F4) done.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies; T001 first.
- **Foundational (Phase 2)**: depends on Setup; blocks every story.
- **US1 (Phase 3)**: depends on Foundational.
- **US4 (Phase 4)**: depends on US1's confirmation page and `OrderService.view` (T036, T041).
- **F3 check (Phase 5)**: depends on US1 and US4. Ends Change 1.
- **F4 setup (Phase 6)**: depends on Change 1 being done.
- **US2 (Phase 7)**: depends on F4 setup and on US1's `OrderService`, `CheckoutController` and checkout.html.
- **US3 (Phase 8)**: depends on US2 (the same services, controllers and test classes); released together with US2.
- **F4 check (Phase 9)**: depends on US2 and US3. Ends Change 2.

### User Story Dependencies

- **US1 (P1)**: independent after Phase 2. It is the MVP.
- **US4 (P3)**: builds on US1's confirmation page. It only adds privacy hardening and its tests.
- **US2 (P2)**: needs US1's order placement. Its tests do not depend on US4.
- **US3 (P2)**: needs US2's payment port and `PaymentService`. It must ship with US2.

### Within Each User Story

- Tests first; see them fail.
- Value objects and enums → services → controllers → templates, CSS and JS.
- `./mvnw verify` at each checkpoint, reporting the real summary line.

### Parallel Opportunities

- **Phase 1**: T003 and T004 in parallel after T002.
- **Phase 2**:
  - T005-T010 (tests) in parallel;
  - T012, T013, T014, T019 and T020 in parallel;
  - T015 → T016 → T017 is a chain (entities, then the repository);
  - T018 is independent of the order entities;
  - T021 after T011.
- **US1**:
  - T022-T031 (tests) in parallel;
  - T032, T033 and T035 in parallel;
  - then T034 → T036 → T037/T038;
  - T040-T044 can be split between people after T037 (different files);
  - T039 any time after T037.
- **US4**: T047 and T048 in parallel after T046.
- **F4 setup**: T054-T058 in parallel after T053.
- **US2**:
  - T059-T065 (tests) in parallel;
  - T066 and T067 in parallel;
  - then T068 → T069 → T070 → T071/T072/T073;
  - T074-T076 after T071.
- **US3**:
  - T078-T083 (tests) in parallel;
  - T084 in parallel with T085;
  - then T086 → T087/T088 → T089;
  - T090 in parallel with T088.

---

## Parallel Example: User Story 1

```text
# Tests for US1 together:
Task: "Write CheckoutValidationTest in src/test/java/com/freshbite/order/CheckoutValidationTest.java"
Task: "Write MobileNumbersTest in src/test/java/com/freshbite/order/MobileNumbersTest.java"
Task: "Write OrderServiceTest in src/test/java/com/freshbite/order/OrderServiceTest.java"
Task: "Write OrderConcurrencyTest in src/test/java/com/freshbite/order/OrderConcurrencyTest.java"
Task: "Write CheckoutPageTest (plain form) in src/test/java/com/freshbite/order/CheckoutPageTest.java"
Task: "Write CheckoutFetchTest (fetch JSON) in src/test/java/com/freshbite/order/CheckoutFetchTest.java"

# Value objects alongside the tests:
Task: "Create CheckoutForm and CheckoutErrors in src/main/java/com/freshbite/order/"
Task: "Create MobileNumbers in src/main/java/com/freshbite/order/MobileNumbers.java"
```

## Parallel Example: User Story 2

```text
Task: "Write StripePaymentGatewayTest in src/test/java/com/freshbite/payment/StripePaymentGatewayTest.java"
Task: "Write StripeWebhookTest in src/test/java/com/freshbite/payment/StripeWebhookTest.java"
Task: "Write PaymentGatewayConfigTest in src/test/java/com/freshbite/payment/PaymentGatewayConfigTest.java"
Task: "Create StripePaymentGateway in src/main/java/com/freshbite/payment/StripePaymentGateway.java"
Task: "Create SimulatedPaymentGateway in src/main/java/com/freshbite/payment/SimulatedPaymentGateway.java"
```

## Parallel Example: User Story 3

```text
Task: "Add refill cases to src/test/java/com/freshbite/cart/CartServiceTest.java"
Task: "Write UnpaidOrderJobTest in src/test/java/com/freshbite/payment/UnpaidOrderJobTest.java"
Task: "Add cancel/Back cases to src/test/java/com/freshbite/payment/PaymentPageTest.java"
```

---

## Implementation Strategy

### MVP first (User Story 1, part of Change 1)

1. Phase 1: Setup (JAVA_HOME to JDK 22, baseline green).
2. Phase 2: Foundational.
3. Phase 3: US1.
4. **Stop and check**: the `./mvnw verify` summary line plus quickstart rows 2.1-2.2. Guests can
   place cash orders; this already replaces phone orders.

### Incremental delivery

1. **Change 1 (F3)**: Phases 1-5. Cash orders, the confirmation page and the private link,
   checked at 375/1280 px.
2. **Change 2 (F4)**: Phases 6-9. Card payment with every failure path, checked at 375/1280 px,
   and the Stripe test-mode run by the user.

Each change ends with the real `./mvnw verify` summary line and is committed on a feature branch
only when the user asks.

---

## Notes

- [P] = different files, no dependency on an unfinished task.
- Never delete, skip or weaken a test to make the build pass; fix the code (CLAUDE.md).
- Use the exact messages from data-model.md "Exact messages used by this feature". The other
  screen text comes from contracts/ui-routes.md and is waiting for the product owner's OK.
- Never put a Stripe key or webhook secret in a file, a test or the chat; test signatures use
  the non-secret T055 value.
- No `#anchor` redirects; the page never moves by itself, except the focus on the first wrong
  field after the visitor's own press (research.md R15).
- Results of T051, T093 and T094 are recorded here.

### Change 1 (F3) check results, 2026-12-18

- **T050 visual check** (headless-Chrome checker outside the repository, app on port 8090 with the
  fake `data.sql`): 85 checks passed, 0 failed, at 375 px and 1280 px, plus the JavaScript-off run.
  Checked: no sideways scrolling; labels above the boxes; boxes, the payment choice and Place order
  at least 48 px; text contrast; hover/pressed/focus/disabled styles; the summary first at 375 px
  and a sticky summary on the right at 1280 px; errors under their fields in the danger colour with
  red borders and focus on Name; the busy button (`Placing order…`, `aria-busy`, readable, does not
  move, a second press ignored); the offline toast; no `#anchor` anywhere.
  Screenshots in docs/screenshots/: `checkout-*`, `checkout-empty-*`, `checkout-errors-*`,
  `checkout-loading-*`, `checkout-refused-*`, `nojs-checkout-errors-*`, `order-cash-*`,
  `order-not-found-*`, and new `cart-375.png` / `cart-1280.png`.
  Fixed during the check (no rule or message changed): an empty gap at the top of the form, a
  double red bar on a refused line, and the total and header that kept a refused line when
  JavaScript was on (the fetch answer now carries `cart`, see contracts/ui-routes.md).
  **Not done: Lighthouse.** It is not installed on this machine, and installing it means
  downloading it from npm. Still to run by hand: Chrome DevTools → Lighthouse →
  Accessibility on /checkout and on an order page, at least 90 each.
- **T051 quickstart §2** (run with the same checker, about 45 s for both widths):
  - 2.1-2.8 all pass at 375 px and 1280 px. The first order after start was `FB-0001`.
  - In 2.7 a second customer (own cookies, CSRF and checkout token) bought 3 × Om Ali (375 px)
    or 10 × Molokhia with Rice (1280 px). Then `Sorry, only 2 left.` showed on the line and above
    the form, the quantity stayed 5, and the total and header left the line out.
  - 2.9 (JavaScript off): the 2.6 errors and the 2.2 order work through normal page loads, with
    no `#anchor`.
  - 2.5 also checked that `/orders/1`, `/orders/FB-0001` and a changed link answer 404.

### Change 2 (F4) implementation notes (2026-12-18)

- **Final verify**: `./mvnw -B verify` → `Tests run: 396, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS.
- **F3 tests changed because the requirement changed** (not weakened): `OrderServiceTest.cardNotYetOffered`,
  `CheckoutPageTest.cashOnly` and `CheckoutPageTest.cardNotYetOffered` expected card to be refused or
  absent "in this change (F3)". With F4, card is offered: they became `cashAndCard`, `cardGoesToPaymentPage`
  and `cardTwiceSameToken`, and card placement is covered in `PaymentServiceTest`. The F3 BITCOIN test
  sent `CASH,BITCOIN` by mistake (a second `param`); it now sends exactly `BITCOIN`.
- **T065 placement**: the provider-unreachable P+F cases are in `PaymentPageTest` (which has
  `FakePaymentGateway`); `CheckoutPageTest` and `CheckoutFetchTest` use the practice gateway for their card cases.
- **T073**: `SimulatedPaymentController` is a `@Controller` with `@Conditional(NoStripeKey)` on the class (a
  `@Bean` method would not stop component scanning from registering it). With a key set, its paths answer 404.
- **T074**: the CSRF exemption is a POST-only matcher for `/payment/webhook` (Spring Security 7 has no
  `(HttpMethod, String)` overload on `ignoringRequestMatchers`).
- **T092 (open)**: the headless-Chrome checker passed all 63 checks at 375 and 1280 px, and saved
  `checkout-*`, `payment-practice-*`, `order-not-confirmed-*`, `order-awaiting-*`, `order-paid-*`,
  `checkout-payment-failed-*`, `payment-not-confirmed-*` and `order-cancelled-*`. The practice heading broke
  "FB-0007" at the hyphen at 375 px; fixed with `white-space: nowrap`. **Lighthouse was not run** (not
  installed), so T092 stays open, as T050 does.
- **T093 (open)**: rows 3.1, 3.2, 3.3, 3.4 (real browser Back) and 3.5 passed in headless Chrome. Row 3.6
  (wait more than 30 minutes) was **not** walked live; it is covered only by automated tests
  (`SimulatedPaymentGatewayTest.expiresAfter30Minutes`, `SimulatedPaymentPageTest.expired`, `UnpaidOrderJobTest`).
- **T094 (open)**: Stripe test mode needs the user's own `sk_test_` key in their cmd window.
- **T095**: no `th:utext`; no card inputs; CSRF off only for `POST /payment/webhook`; every log line holds at
  most the order number (app log of the visual run scanned: 0 names, mobiles or addresses). Tracked files
  hold only made-up test keys (`sk_test_madeUpForTestsOnly`, `sk_live_madeUpForTestsOnly`) in three test classes.
- **Risk noted, not changed**: the Stripe return and cancel links are built from the request's host
  (research.md R5). Behind a proxy in production, forwarded headers must be configured so the links use
  the public address.
