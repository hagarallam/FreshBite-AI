# Quickstart: Sales Reports for Staff (F8)

**Date**: 2026-12-20 | **Plan**: [plan.md](plan.md) | **Routes**:
[contracts/report-routes.md](contracts/report-routes.md)

How to check F8 by hand once it is built. The exact rules are in [spec.md](spec.md) and
[data-model.md](data-model.md); they are not repeated here.

## Prerequisites

- JDK 21 or newer on the `PATH`. Use the Maven wrapper; no separate Maven is needed.
- A browser with developer tools (responsive mode), and Chrome Lighthouse for §5.
- For §6 only: MySQL 8.4 with the `freshbite` schema from `src/main/resources/db/mysql/schema.sql`.
  F8 adds nothing to the schema.

## 1. Build and test

Windows Command Prompt (cmd), in the project folder:

```bat
mvnw verify
```

Expected: `BUILD SUCCESS` and a summary line `Tests run: N, Failures: 0, Errors: 0, Skipped: 0`.
Report the real line. To run only the F8 tests:

```bat
mvnw test -Dtest=SalesReportServiceTest,SalesCsvWriterTest,AdminReportPageTest,AdminReportCsvTest,AdminReportAccessTest,SalesReportLoadTest
```

## 2. Run locally and get some orders

```bat
set FRESHBITE_ADMIN_PASSWORD=choose-a-local-password-1
mvnw spring-boot:run
```

Open http://localhost:8080/admin/login, log in as `admin`, and click **Reports**.

- **If the sample orders were approved** (plan approval item 2): the default report (today and
  the 6 days before) already shows orders on several days.
- **If not**: open http://localhost:8080 in a private window and place 3 or 4 **cash** orders
  (Koshari, Basbousa). They count today. Place one card order on the practice payment page and
  pay it, and leave another unpaid. Then cancel one cash order on the staff order list.

## 3. Report checks (User Stories 1-3)

| Do | Expect |
|---|---|
| Open **Reports** with no dates | Range: today and the 6 days before; 7 daily rows, oldest first; days without orders show `0`, `0.00 AED`, `0.00 AED`; a **Total** row at the bottom |
| Compare the Total row with the orders placed | Only cash orders and paid card orders that are not cancelled are counted; the unpaid card order and the cancelled order are not |
| Look at **Top 10 dishes** | Highest quantity first, with revenue from the prices the orders were placed at |
| Change Koshari's price on **Dishes**, then reload the report | Revenue does not change (R-5) |
| Look at **Cash and card** | Two rows; their orders and revenue add up to the Total row |
| Set From after To, then **Show report** | "The start date must be before the end date." under the fields; no tables; your dates are kept |
| Set a range of 367 days (for example 2025-01-01 to 2026-01-02) | "Choose a range of up to 366 days." |
| Set exactly 366 days (2024-01-01 to 2024-12-31) | The report is shown, with 366 rows |
| Open `/admin/reports?from=2026-13-45&to=2026-12-20` | "Enter a valid date." and the last-7-days report, with the fields showing that range |
| Choose a range with no orders (for example a month last year) | "No sales in this period."; zeros in the daily table and the Cash/Card rows; no top dishes |
| Choose a To date next week | Accepted with no message; future days show 0 |

## 4. CSV downloads (User Story 4) and access (User Story 5)

| Do | Expect |
|---|---|
| Click **Download daily sales (CSV)** and open it in a spreadsheet | File `freshbite-daily-sales-{from}-to-{to}.csv`; header `Date,Orders,Revenue (AED),Average order value (AED)`; one row per day including zeros; **no Total row**; numbers read as numbers |
| Click **Download top dishes (CSV)** | File `freshbite-top-dishes-…csv`; the same dishes and figures as the page |
| Search both files for a customer name, mobile or address you used | Not found; no order numbers either |
| Open `/admin/reports/daily-sales.csv?from=2026-12-07&to=2026-12-01` | No file; the report page with "The start date must be before the end date." |
| Log out, then open `/admin/reports` | Sent to the staff login; after login, back on the report |
| Log in as a customer (`/login`), then open `/admin/reports` and a CSV address | The friendly 403 page; no figures |

## 5. Visual check (375 px and 1280 px)

Check `/admin/reports` against UI-1 to UI-12 (UI-10 for staff pages) in the browser's responsive
mode, at **375 px** and **1280 px**:

- staff header with **Reports** highlighted; tokens only (spiced-orange button, cream page, white
  rounded cards with soft shadows);
- From/To labels above inputs at least 48 px tall; a pill-shaped "Show report" button at least
  44 px tall; a visible 3 px focus outline when tabbing;
- at 375 px: **no sideways scrolling of the page**; a wide table scrolls inside its own box;
- numbers right-aligned with even-width digits; amounts as `5,670.00 AED`;
- error state: the message in the danger colour under the fields, red borders, focus on From;
- nothing moves by itself; with "reduce motion" on, there are no transitions.

Save the screenshots in `docs/screenshots/`:

| File | State |
|---|---|
| `admin-reports-375.png`, `admin-reports-1280.png` | default report with orders |
| `admin-reports-empty-375.png`, `admin-reports-empty-1280.png` | "No sales in this period." |
| `admin-reports-error-375.png`, `admin-reports-error-1280.png` | "The start date must be before the end date." |

Run Lighthouse (Accessibility) on `/admin/reports`: the score must be **at least 90**.

## 6. MySQL profile (optional)

```bat
set FRESHBITE_DB_PASSWORD=your-local-mysql-password
set FRESHBITE_ADMIN_PASSWORD=choose-a-local-password-1
mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

Place a few orders, then repeat §3. The results must match H2. `data.sql` is not loaded in this
profile.
