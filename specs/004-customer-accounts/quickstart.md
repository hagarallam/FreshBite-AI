# Quickstart: Customer Accounts and Order History (F6, F7)

**Date**: 2026-12-19 | **Plan**: [plan.md](plan.md)

How to build, run and check this feature by hand. Routes and screen text are in
[contracts/account-routes.md](contracts/account-routes.md); rules, states and exact messages are
in [data-model.md](data-model.md). Commands are for the **Windows Command Prompt (cmd)**.

## Prerequisites

- JDK 21 or newer (on this machine, set `JAVA_HOME` to JDK 22 first):

  ```cmd
  set JAVA_HOME=C:\Program Files\Java\jdk-22
  set PATH=%JAVA_HOME%\bin;%PATH%
  ```

- Google Chrome, for the visual check and Lighthouse.
- There are **no sample customer accounts** ([research R18](research.md#r18-sample-data)); you sign
  up during the checks. Use made-up details only.

## 1. Build and test

```cmd
mvnw verify
```

Expected: `BUILD SUCCESS` and `Tests run: N, Failures: 0, Errors: 0, Skipped: 0`. Report the real
line, never a guess. One class at a time, for example `mvnw test -Dtest=CustomerLoginServiceTest`.

## 2. Run locally

```cmd
set FRESHBITE_ADMIN_PASSWORD=local-staff-only-2026
mvnw spring-boot:run
```

Open http://localhost:8080.

## 3. Sign up, log in, log out (User Stories 1 and 2)

1. Add 2 × Koshari to the cart. Press **Sign up** in the header (at 375 px: **Account** → **Sign
   up**). Enter "Sara Hassan", `sara@example.com`, `0551234567`, `Fresh2026bite`, no address →
   you are logged in, back on the page you came from, and the cart still holds 2 × Koshari.
2. Log out → the cart is empty. Sign up again with `SARA@example.com ` → "An account with this
   email already exists. Log in instead."
3. Try `fresh2026` as a password on a new sign-up → "Use 10 to 64 characters with at least one
   letter and one number."; `sara@` as email → "Enter a valid email address."
4. Log in with a wrong password 4 times → "Wrong email or password." each time; the 5th → "Too many
   attempts. Try again in 15 minutes."; the right password now → the same lock message. (Do this step with a second account, e.g.
   `omar@example.com`, so Sara is not locked for §4.)
5. Open http://localhost:8080/admin/orders while logged in as Sara → the friendly 403 page.

## 4. Checkout and My account (User Stories 3 and 4)

1. Logged out, open checkout: the line "Have an account? Log in" is above the form. Use it → after
   login you are back on checkout, the cart is kept and the form is filled in.
2. Change the address for this order only, place a cash order → "My account" still shows the old
   default address.
3. In "My account" save mobile `0507654321` → "Your details are saved." appears without the page
   moving; with JavaScript off the same save reloads the page with the same message.

## 5. My orders (User Stories 5 and 6)

1. Place three orders as Sara (one card order cancelled on the practice payment page) and one guest
   order while logged out with Sara's mobile.
2. "My orders" lists Sara's three orders newest first; the cancelled card order reads "Payment
   failed"; the guest order is not there.
3. Open one order, then change the number in the address bar to the guest order's number and to
   `FB-9999` → "Order not found." both times, identical pages.

## 6. Staff reset and "Choose a new password" (User Story 7)

1. In another browser (or a private window) log in as staff at `/admin/login`, open **Customer
   passwords**, enter `sara@example.com` → "Reset the password for sara@example.com?" → **Yes** →
   the one-time text with the temporary password. Reload → the password is not shown again.
2. Sara's first browser: the next click logs her out. Log in with the temporary password → "Choose a
   new password"; try opening the menu → back on that page. Type the temporary password →
   "Choose a password different from the temporary one."; save a new valid password → you go on.
3. Enter an unknown email on the staff page → "No customer account has this email."

The 24-hour expiry and the 15-minute lock end are checked by the automated tests with a test clock,
not by waiting.

## 7. Visual check (375 px and 1280 px)

Check each page against UI-1 to UI-12: no sideways scrolling at 375 px; labels above inputs at
least 48 px tall; errors under their field in the danger colour with focus on the first wrong
field; visible focus outline; the page never moves by itself; Lighthouse accessibility ≥ 90.

Save the screenshots in `docs/screenshots/`:

| Page / state | Files |
|---|---|
| Header, visitor (375 px with the Account menu open) | `header-visitor-375.png`, `header-visitor-1280.png` |
| Header, customer | `header-customer-375.png`, `header-customer-1280.png` |
| Sign up | `signup-375.png`, `signup-1280.png` |
| Sign up with errors | `signup-errors-375.png`, `signup-errors-1280.png` |
| Log in | `login-375.png`, `login-1280.png` |
| Log in, wrong password | `login-error-375.png`, `login-error-1280.png` |
| Log in, locked | `login-locked-375.png`, `login-locked-1280.png` |
| Checkout, visitor with the log-in line | `checkout-login-line-375.png`, `checkout-login-line-1280.png` |
| Checkout, filled in for a customer | `checkout-customer-375.png`, `checkout-customer-1280.png` |
| My account | `account-375.png`, `account-1280.png` |
| My account, saved | `account-saved-375.png`, `account-saved-1280.png` |
| My account with errors | `account-errors-375.png`, `account-errors-1280.png` |
| My orders (two pages) | `account-orders-375.png`, `account-orders-1280.png` |
| My orders, empty | `account-orders-empty-375.png`, `account-orders-empty-1280.png` |
| Account order page | `account-order-375.png`, `account-order-1280.png` |
| Choose a new password (with an error) | `new-password-375.png`, `new-password-1280.png` |
| Staff reset form with "No customer account has this email." | `admin-reset-375.png`, `admin-reset-1280.png` |
| Staff reset question (dialog) | `admin-reset-dialog-375.png`, `admin-reset-dialog-1280.png` |
| Staff reset, temporary password shown | `admin-reset-done-375.png`, `admin-reset-done-1280.png` |
| "Order not found." (existing page) | no new file; `order-not-found-*` already covers it |

## 8. MySQL profile (optional)

For a database made before F6, run the one-off statements commented in `schema.sql` (see
[data-model.md](data-model.md#mysql-schema-additions)). Then:

```cmd
set FRESHBITE_DB_PASSWORD=your_local_db_password
set FRESHBITE_ADMIN_PASSWORD=local-staff-only-2026
mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```
