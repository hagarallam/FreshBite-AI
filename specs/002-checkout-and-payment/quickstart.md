# Quickstart: Checkout and Card Payment (F3, F4)

**Date**: 2026-12-18 | **Plan**: [plan.md](plan.md)

How to build, run and check this feature by hand. The routes and messages are in
[contracts/ui-routes.md](contracts/ui-routes.md); the tables and states are in
[data-model.md](data-model.md). Commands are for the **Windows Command Prompt (cmd)**.

## Prerequisites

- JDK 21 or newer. On this machine `java` on the `PATH` is JDK 11, which is too old, so set
  `JAVA_HOME` first:

  ```cmd
  set JAVA_HOME=C:\Program Files\Java\jdk-22
  set PATH=%JAVA_HOME%\bin;%PATH%
  ```

- Google Chrome, for the visual check and Lighthouse.
- For step 4 only: a Stripe account in **test mode**, plus (optional) the Stripe CLI, to
  forward the webhook to your machine. The Stripe CLI is a developer tool on your computer, not
  a project library.

## 1. Build and test

```cmd
mvnw verify
```

Expected: `BUILD SUCCESS` and a line `Tests run: N, Failures: 0, Errors: 0, Skipped: 0`.
Report the real line; never a guess.

One class at a time, for example: `mvnw test -Dtest=OrderServiceTest`.

## 2. Cash order (User Story 1), no Stripe needed

```cmd
mvnw spring-boot:run
```

Open http://localhost:8080 and check:

| # | Do | Expect |
|---|---|---|
| 2.1 | Add 2 × Koshari and 1 × Basbousa; open the cart; press **Go to checkout** | Checkout lists both lines and `160.00 AED` |
| 2.2 | Name `Mona Ahmed`, mobile `0501234567`, address `12 Al Wasl Rd, Dubai`, keep **Cash on delivery**, press **Place order** | Confirmation `Order FB-0001` (first order after start), status **Received**, `Cash on delivery`, `Not paid`, `160.00 AED`, mobile shown as `+971501234567`, time in Dubai time; the header cart shows 0 items |
| 2.3 | Look at the lines on the confirmation page | `2 × Koshari 65.00 AED = 130.00 AED`, `1 × Basbousa 30.00 AED = 30.00 AED` |
| 2.4 | Press the browser **Reload** on the confirmation page | The same page; no second order (FR-017) |
| 2.5 | Copy the confirmation address, open it in another browser (or a private window) | The same order. Then try `/orders/1`, `/orders/FB-0001` and the link with one character changed: each shows **Order not found.** (404) |
| 2.6 | Fill a cart, then send the form with name `A`, mobile `0531234567` and address `abcd` | All three exact F3 messages under their fields, red borders, focus on Name, the typed values kept, no order |
| 2.7 | Add 5 × Om Ali (5 left). In a second browser buy 3 Om Ali. Back in the first browser, press **Place order** | `Sorry, only 2 left.`, the Om Ali line marked, quantity still 5, no order (FR-012a) |
| 2.8 | Empty cart: open http://localhost:8080/checkout | `Your cart is empty.` and **Browse the menu** |
| 2.9 | Repeat 2.2 and 2.6 with JavaScript turned off (DevTools → Command menu → "Disable JavaScript") | Same results through normal page loads |

The stock levels are not shown on the site. The stock changes are checked by the tests
(`OrderServiceTest`, `OrderConcurrencyTest`), not by hand.

## 3. Card order with the practice payment page (no Stripe key)

Leave `FRESHBITE_STRIPE_SECRET_KEY` empty. The console log says the simulated gateway is in use.

| # | Do | Expect |
|---|---|---|
| 3.1 | Checkout with **Card** | The **Practice payment: no real money is taken.** page with `160.00 AED`; no card fields |
| 3.2 | Press **Pay 160.00 AED (practice)** | Confirmation, status **Received**, `Paid` |
| 3.3 | New card order; press **Cancel payment** | Back on checkout with **Payment failed. Try another card or choose cash on delivery.**; the cart has the same dishes again; name, mobile and address filled in |
| 3.4 | New card order; on the practice page press the browser **Back** | The same as 3.3 (section 9, "Press Back") |
| 3.5 | Open http://localhost:8080/payment/return?session_id=cs_test_fake | **We could not confirm your payment.**; no order changes |
| 3.6 | New card order; leave the practice page open for more than 30 minutes, then press **Pay** | **We could not confirm your payment.**; the order page shows **Cancelled**, `Not paid` |

## 4. Card payment with Stripe test mode

Use **test keys only** (`sk_test_…`). Never put a key in a file or in git (SEC-1). Type it only
in this cmd window. The application refuses to start outside `prod` with a live key.

```cmd
set FRESHBITE_STRIPE_SECRET_KEY=sk_test_your_test_key
set FRESHBITE_STRIPE_WEBHOOK_SECRET=whsec_from_stripe_listen
mvnw spring-boot:run
```

Optional, in a second cmd window, to receive the webhook locally:

```cmd
stripe listen --forward-to localhost:8080/payment/webhook
```

(`stripe listen` prints the `whsec_…` secret to use above.)

Run REQUIREMENTS section 9. Check the test card numbers again at docs.stripe.com/testing
before teaching.

| Case | Card / action | Expect |
|---|---|---|
| Success | `4242 4242 4242 4242`, any future date, any CVC | Stripe shows `AED 160.00`; back on FreshBite: **Received**, `Paid` |
| Declined | `4000 0000 0000 0002`, then press Stripe's back arrow | **Payment failed…**; the cart refilled; the order **Cancelled**, `Not paid` |
| 3-D Secure | `4000 0025 0000 3155`, approve the test pop-up | `Paid` |
| Customer cancels | Press Back on Stripe's page | **Payment failed…**; the stock returned |
| Fake return | Open `/payment/return?session_id=cs_test_fake` | **We could not confirm your payment.** |
| Webhook only | Pay with `4242…` and close the tab before the redirect | With `stripe listen` running, reopen the order link: `Paid` |
| Provider down | Set `FRESHBITE_STRIPE_SECRET_KEY=sk_test_invalid` and restart, or unplug the network, then order with **Card** | **Card payment is unavailable right now. Please choose cash on delivery.**; no order; the cart kept |

In the Stripe dashboard (test mode), check that the Checkout Session shows the currency `aed`,
the amount `16000` (fils), and no customer name, mobile or address.

## 5. Visual check (375 px and 1280 px)

Check each page against UI-1 to UI-12: no sideways scrolling at 375 px; labels above inputs;
inputs at least 48 px; errors under their fields in the danger colour; the focus outline is
visible; the page never moves by itself; Lighthouse accessibility at least 90. Save the
screenshots in `docs/screenshots/`:

| Page / state | Files |
|---|---|
| Checkout (filled cart) | `checkout-375.png`, `checkout-1280.png` |
| Checkout with field errors | `checkout-errors-375.png`, `checkout-errors-1280.png` |
| Checkout with a refused line (only N left / no longer available) | `checkout-refused-375.png`, `checkout-refused-1280.png` |
| Checkout busy ("Placing order…") | `checkout-loading-375.png`, `checkout-loading-1280.png` |
| Checkout, empty cart | `checkout-empty-375.png`, `checkout-empty-1280.png` |
| Checkout after a failed payment | `checkout-payment-failed-375.png`, `checkout-payment-failed-1280.png` |
| Checkout with JavaScript off, errors | `nojs-checkout-errors-375.png`, `nojs-checkout-errors-1280.png` |
| Confirmation, cash (Received) | `order-cash-375.png`, `order-cash-1280.png` |
| Confirmation, card waiting / paid / cancelled | `order-awaiting-…`, `order-paid-…`, `order-cancelled-…` (both widths) |
| Confirmation with "We could not confirm your payment." | `order-not-confirmed-375.png`, `order-not-confirmed-1280.png` |
| Payment not confirmed (unknown session) | `payment-not-confirmed-375.png`, `payment-not-confirmed-1280.png` |
| Practice payment page | `payment-practice-375.png`, `payment-practice-1280.png` |
| Order not found | `order-not-found-375.png`, `order-not-found-1280.png` |
| Cart with the new **Go to checkout** button | `cart-375.png`, `cart-1280.png` (replace the 001 files) |

## 6. MySQL profile (optional)

Apply the new tables in `src/main/resources/db/mysql/schema.sql` by hand (see
[data-model.md](data-model.md#mysql-schema-additions-srcmainresourcesdbmysqlschemasql)), then:

```cmd
set FRESHBITE_DB_PASSWORD=your_local_db_password
mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

The application starts only if the tables match the entities (`ddl-auto=validate`).
