# Quickstart: check Menu and Cart (F1, F2)

**Date**: 2026-12-16 | **Plan**: [plan.md](plan.md)

Commands are for Windows Command Prompt (cmd). Run them from the repository root.

## Prerequisites

- A JDK of version 21 or newer, with `JAVA_HOME` pointing at it. On this machine, use JDK 22
  (the `PATH` default is JDK 11, which is too old). In each new Command Prompt window:

  ```cmd
  set JAVA_HOME=C:\Program Files\Java\jdk-22
  set PATH=%JAVA_HOME%\bin;%PATH%
  mvnw -v
  ```

  `mvnw -v` must show `Java version: 22.0.1`. The code is still compiled for Java 21.
- No Maven install needed: the project uses the wrapper `mvnw`.
- Optional, for the `mysql` profile only: MySQL 8.4 on `localhost:3306`, with a database
  `freshbite` and a user `freshbite`.

## 1. Build and run every test

```cmd
mvnw verify
```

Expected: `BUILD SUCCESS` and a summary line `Tests run: N, Failures: 0, Errors: 0, Skipped: 0`.
Report the real numbers. The tests cover every scenario in [spec.md](spec.md); see the test list
in [plan.md](plan.md#test-plan).

One class at a time, for example:

```cmd
mvnw test -Dtest=CartServiceTest
```

## 2. Run locally with sample data (H2)

```cmd
mvnw spring-boot:run
```

Open http://localhost:8080. The fake sample dishes are listed in
[data-model.md](data-model.md#sample-data-datasql-local-h2-runs-only-all-fake).

| Step | Expected |
|---|---|
| Open the menu | Mains, Sandwiches, Desserts, Drinks in that order. Koshari `65.00 AED` with Add. Hawawshi shows `Sold out`, no Add. Fatta (hidden) is not shown. |
| Add Koshari twice and Basbousa once | The page doesn't reload or move; the button shows "Added ✓" and "[item] added to your cart." appears. Header: `3 items · 160.00 AED`. |
| Open the cart | Koshari × 2 `130.00 AED`, Basbousa × 1 `30.00 AED`, total `160.00 AED`. |
| Set Koshari to 21, then 0, then `abc` | `Choose 1 to 20.` each time; the cart is unchanged. |
| Add Om Ali 6 times (stock 5) | The 6th add shows `Sorry, only 5 left.`; the cart keeps 5. |
| Set Koshari to 20 (`1,300.00 AED`), then add one more Koshari from the menu | `Choose 1 to 20.` |
| Remove Basbousa | The total updates and the header matches. |
| Open http://localhost:8080/nothing-here | A friendly page, with no stack trace or technical text. |

## 3. Phone layout (manual: not automated, see research R12)

In the browser developer tools, choose a 375 px wide device and open the menu and the cart.

- No sideways scrolling on either page.
- Add, Remove and quantity controls are at least 44 px tall.
- Every quantity box has a visible label. Tab through the page: every control can be reached and
  used with the keyboard.

## 4. Run with MySQL (optional)

Create the table once (no sample data is loaded on MySQL):

```cmd
mysql -u freshbite -p freshbite < src\main\resources\db\mysql\schema.sql
```

Then:

```cmd
set FRESHBITE_DB_PASSWORD=your-local-password
mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

Expected: the app starts and the menu shows "Our menu is being updated. Please check back soon."
until dishes exist. To try the sample dishes on a **local** MySQL only, run `data.sql` the same
way as the schema file.

## 5. Things that must never happen

- A price or total sent in a form changes what is shown.
- A hidden or sold-out dish ends up in the cart.
- Any page shows a stack trace, SQL or an exception name.
- A cart form posted without the CSRF token changes the cart. It must give the 403 page.
