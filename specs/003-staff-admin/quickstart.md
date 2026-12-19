# Quickstart: Staff Admin: Orders and Menu Items (F5)

**Date**: 2026-12-18 | **Plan**: [plan.md](plan.md)

How to build, run and check this feature by hand. The routes and texts are in
[contracts/admin-routes.md](contracts/admin-routes.md); the rules, states and examples are in
[data-model.md](data-model.md). Commands are for the **Windows Command Prompt (cmd)**.

## Prerequisites

- JDK 21 or newer (on this machine, set `JAVA_HOME` to JDK 22 first):

  ```cmd
  set JAVA_HOME=C:\Program Files\Java\jdk-22
  set PATH=%JAVA_HOME%\bin;%PATH%
  ```

- Google Chrome, for the visual check and Lighthouse.

## 1. Build and test

```cmd
mvnw verify
```

Expected: `BUILD SUCCESS` and a line `Tests run: N, Failures: 0, Errors: 0, Skipped: 0`.
Report the real line, never a guess. One class at a time, for example:
`mvnw test -Dtest=AdminOrderServiceTest`.

## 2. Run locally and log in

Choose a long staff password for this run (not a real one):

```cmd
set FRESHBITE_ADMIN_PASSWORD=local-staff-only-2026
mvnw spring-boot:run
```

Without `FRESHBITE_ADMIN_PASSWORD`, the console shows **once**:
`FreshBite staff login for this run: admin / <random password>`.

1. Place two or three **cash** orders on http://localhost:8080 (the menu, then the cart, then
   checkout). `data.sql` has no orders.
2. Open http://localhost:8080/admin/orders. You are sent to `/admin/login`.
3. Log in as `admin` with the wrong password: "Wrong username or password.", and the username is
   kept.
4. Log in correctly: you land on the order list, newest first, with times in Dubai time.

## 3. Orders (User Stories 2 and 3)

| Step | Expected |
|---|---|
| Press **Preparing**, then **Out for delivery**, then **Delivered** on one order | the pill changes each time, the page does not reload or move; after Delivered there are no buttons |
| On a NEW order press **Cancel**, then **No** | nothing changes |
| Press **Cancel**, then **Yes** | CANCELLED; the menu shows its dishes' stock back up |
| Open the order list in two tabs; cancel in tab 1, then press **Preparing** in tab 2 | "This status change is not allowed." and no change |
| Leave the list open and place a new cash order in another browser | within 30 s the notice "New orders: reload to see them" appears; the page does not move |
| With 21 or more orders | 20 per page; **Next** and **Previous** work; `?page=abc` shows page 1, `?page=999` the last page |
| Pay a card order on the practice page | it appears in the list only after it is paid |

## 4. Dishes (User Story 4)

| Input on Koshari | Expected |
|---|---|
| price `70.00`, **Save** | "Saved ✓"; the menu shows `70.00 AED`; older orders still show 65.00 |
| price `5.555` or `0` or `-5` | "Enter a price from 0.01 to 10,000.00 with up to 2 decimals." under the field; the price is unchanged |
| stock `20000` or `-1` | "Stock must be 0 to 10,000."; the stock is unchanged |
| stock `0` | the menu shows "Sold out" |
| On the menu: **Hidden** | the dish disappears from the menu; on Dishes it has the "Hidden" badge |

## 5. Security checks by hand

- Five wrong logins in a row: the 5th and every try for 15 minutes show "Too many attempts. Try
  again in 15 minutes.", even with the right password.
- Leave a staff page open for 31 minutes without touching it: the next click sends you to the
  login page (the 30-second checks do not keep the session alive).
- Log out: any `/admin` address sends you to the login page.
- With JavaScript turned off (Chrome DevTools, then "Disable JavaScript"): login, every status
  change, cancel (its own question page) and dish save all still work.

## 6. Visual check (375 px and 1280 px)

Check each page against UI-1 to UI-12:

- no sideways scrolling at 375 px;
- labels above inputs, and inputs at least 48 px tall;
- errors under their field in the danger colour;
- a visible focus outline;
- the page never moves by itself;
- Lighthouse accessibility at least 90.

Save the screenshots in `docs/screenshots/`:

| Page / state | Files |
|---|---|
| Staff login | `admin-login-375.png`, `admin-login-1280.png` |
| Staff login, wrong password | `admin-login-error-375.png`, `admin-login-error-1280.png` |
| Staff login, locked | `admin-login-locked-375.png`, `admin-login-locked-1280.png` |
| Order list (mixed statuses, two pages) | `admin-orders-375.png`, `admin-orders-1280.png` |
| Order list, empty | `admin-orders-empty-375.png`, `admin-orders-empty-1280.png` |
| Order list with the new-orders notice | `admin-orders-notice-375.png`, `admin-orders-notice-1280.png` |
| Order list with a refused change | `admin-orders-refused-375.png`, `admin-orders-refused-1280.png` |
| Order details | `admin-order-375.png`, `admin-order-1280.png` |
| Cancel question (dialog) | `admin-cancel-dialog-375.png`, `admin-cancel-dialog-1280.png` |
| Cancel question page (JavaScript off) | `nojs-admin-cancel-375.png`, `nojs-admin-cancel-1280.png` |
| Dishes | `admin-dishes-375.png`, `admin-dishes-1280.png` |
| Dishes with price and stock errors | `admin-dishes-errors-375.png`, `admin-dishes-errors-1280.png` |
| Dishes after "Saved ✓" | `admin-dishes-saved-375.png`, `admin-dishes-saved-1280.png` |
| 403 for a logged-in customer (existing page) | no new file; `error-403-*` already covers it |

## 7. MySQL profile (optional)

Add the new index to an existing database once (see
[data-model.md](data-model.md#mysql-schema-additions-srcmainresourcesdbmysqlschemasql)):

```sql
CREATE INDEX ix_order_created ON customer_order (created_at, id);
```

Then:

```cmd
set FRESHBITE_DB_PASSWORD=your_local_db_password
set FRESHBITE_ADMIN_PASSWORD=local-staff-only-2026
mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

To check the start-up guard, run with `-Dspring-boot.run.profiles=staging` and **no**
`FRESHBITE_ADMIN_PASSWORD`. The application must refuse to start, and the message names the
variable.
