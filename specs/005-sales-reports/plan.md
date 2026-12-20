# Implementation Plan: Sales Reports for Staff (F8)

**Branch**: `005-sales-reports` (spec directory name; no git branch created, work is on `main`) |
**Date**: 2026-12-20 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/005-sales-reports/spec.md`

## Summary

Logged-in staff open **Reports** (`/admin/reports`) and see, for a date range of whole Dubai days
(default: today and the 6 days before, at most 366 days):

- a daily sales table (date, orders, revenue, average order value; empty days show 0) with a
  "Total" row;
- the top 10 dishes by quantity, with revenue;
- cash vs card: orders and revenue.

They can download the daily table and the top dishes as two CSV files that hold no personal data.

**How it is built**:

- **One service, `SalesReportService`** (in the `admin` package), holds every F8 rule:
  - reading and checking the range: unreadable date, From after To, more than 366 days;
  - which orders count;
  - Dubai days, grouping and the top-10 order with its tie rules;
  - rounding.
- **One read-only query** loads the order lines of the counted orders in the range, with only the
  fields a report needs: order id, placed time, payment method, dish id, copied name, copied price
  and quantity. No name, mobile, address or email is ever read. All totals are worked out in
  memory from the copied prices (R-5). For 10,000 orders this is about 30,000 small rows, well
  inside 3 seconds. The existing index `ix_order_created (created_at, id)` serves the range
  ([research R2](research.md#r2-one-read-only-query-totals-in-memory)).
- **`SalesCsvWriter`** writes the two files by hand:
  - RFC 4180 quoting, UTF-8 with BOM, CRLF line endings;
  - plain numbers;
  - formula characters neutralised.

  No new library ([research R5](research.md#r5-csv-by-hand-safe-for-spreadsheets)).
- **The page** is a plain `GET` form (From, To, "Show report"), so the report has a shareable
  address, Back works and there is nothing to protect with CSRF. The CSV downloads are plain
  links. **No new JavaScript**: there is no button that changes data, so no fetch path is needed
  ([research R6](research.md#r6-page-flow-get-form-no-fetch)).
- **Look**: staff tokens and components (UI-10). A "Reports" link is added to the staff header.
  Number columns are right-aligned with tabular figures, and each table scrolls inside its own
  box at 375 px.

## Technical Context

**Language/Version**: Java 21 (compiled with `--release 21`).

**Primary Dependencies**: Spring Boot 4 starters already in `pom.xml` (`webmvc`, `thymeleaf`,
`data-jpa`, `security`, the test starters). **No new library**: the CSV is written by hand
(SEC-8).

**Storage**:
- H2 in memory (default profile: local runs and tests); MySQL 8.4 in the `mysql` profile
  (`${FRESHBITE_DB_PASSWORD}`).
- **No new table, column or index.** The report reads `customer_order` (`created_at`, `status`,
  `payment_method`, `paid`) and `order_line` (`menu_item_id`, `item_name`, `unit_price`,
  `quantity`). The existing `ix_order_created (created_at, id)` serves the range, and the
  `order_line.order_id` foreign-key index serves the join.

**Testing**:
- JUnit 5, AssertJ, and MockMvc with `spring-security-test`.
- `@SpringBootTest` on H2 with the existing `MutableClock`, to fix "today" in Dubai.
- One load test against a running server (as `AdminOrderListLoadTest`).
- Every test has a plain-language `@DisplayName`.
- The page and both CSV routes are tested as plain browser requests. There is no fetch path in
  this feature; a request marked as a background request is tested only for access (401).
- Gate: `mvnw verify`.

**Target Platform**: Linux or Windows server with JDK 21+ and embedded Tomcat. Staff use phones
(from 375 px) and kitchen laptops (1280 px).

**Project Type**: server-rendered web application (one Maven module), packaged by feature.

**Performance Goals**:
- A 366-day report with 10,000 counted orders (about 30,000 lines): the page answers in under
  3 s, and each CSV in under 3 s (F8, PERF-3, SC-001), measured by `SalesReportLoadTest`.
- Target in practice: under 1 s on H2. Measured on 2026-12-20 by `SalesReportLoadTest`
  (10,000 counted + 1,000 not-counted orders, 366 days, H2): page 698 ms, daily CSV 383 ms,
  top-dishes CSV 258 ms.

**Constraints**:
- Exact F8 messages (four, with "Enter a valid date.").
- Read-only (FR-032). ADMIN only.
- No personal data in the query, page, CSV or logs (F8, PRI-3).
- Server-side date checks (SEC-6). No error page for bad input (SEC-7).
- 375 px with no sideways page scroll. Tokens only, no inline styles, no `#anchor` redirects,
  `prefers-reduced-motion` respected.
- Tables only, no charts.

**Scale/Scope**:
- 1 new page, 2 CSV routes ([contracts/report-routes.md](contracts/report-routes.md)).
- About 9 new main classes and 7 new test classes.
- Up to 366 days × about 30 orders a day.

**Unknowns**: none left. Every decision is in [research.md](research.md) (R1-R10).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Pre | Post |
|---|---|---|---|
| **I. Security and Privacy** | **Access**: the three routes sit under `/admin/**`, so the existing staff chain needs ADMIN. A visitor goes to `/admin/login`, a customer gets 403 and a fetch request gets 401; this is tested for all three routes. **Input**: `from`/`to` are read as text and checked on the server with a strict `yyyy-MM-dd` parser; no other parameter is read (R3). **Privacy**: the report query selects no customer column at all, so neither the page nor the CSV can show personal data, and a test searches both files for the fixture name, mobile, address and email. The CSV carries no order numbers (FR-026). Logs hold no order data (R9). **CSRF** is unchanged; the routes are read-only GETs. **Errors**: bad input gives an F8 message, never an error page; `no-store` on the page and the files. | ✅ | ✅ |
| **II. Tested Quality** | The [Test plan](#test-plan) maps every acceptance scenario, FR, edge case, F8 "When it goes wrong" line and clarification to a named test, with wrong input (bad dates, 367 days, From after To) and boundaries (1 day, 366 days, a leap year, 23:59/00:00 Dubai). Done = `mvnw verify` green, with the real summary line reported. No test is skipped or weakened. | ✅ | ✅ |
| **III. Simplicity, fixed stack** | No new library, table or JavaScript. All rules are in `SalesReportService`; the controller only translates HTTP, and the CSV writer only formats. No charts, profit, VAT, e-mail, scheduling or per-customer reports (FR-035). One feature (F8) per change. | ✅ | ✅ |
| **IV. Dubai locale** | Dubai days come from `DubaiTime.ZONE` and the injected `Clock` (R1). Money is `BigDecimal`, summed exactly and rounded half up to 2 decimals only at the end, and shown through `AedFormat` (`5,670.00 AED`). The CSV uses plain `5670.00`. English only. Mobile-first: tables scroll inside their own box, inputs are labelled, and tap targets are at least 44 px. | ✅ | ✅ |
| **V. Order and payment integrity** | Counted orders follow R-3/R-6 exactly: status NEW/PREPARING/OUT_FOR_DELIVERY/DELIVERED **and** (cash **or** paid). CANCELLED (even if paid) and AWAITING_PAYMENT are excluded. Revenue comes only from the copied `order_line` prices (R-5). The report never writes (read-only transaction), so stock and orders cannot change. | ✅ | ✅ |
| **VI. Experience, look and feel** | Staff header with a new "Reports" link (`aria-current`). Dense tables per UI-10 with tabular, right-aligned figures. Labelled date inputs at least 48 px tall; the error sits under the fields in the danger colour, and the first field gets focus. "No sales in this period." is shown as a calm notice. Nothing moves by itself; no `#anchor`. Reduced motion is respected (no new animation). **Visual check**: screenshots at 375/1280 px for the normal, empty and error states, and Lighthouse ≥ 90 ([quickstart §5](quickstart.md#5-visual-check-375-px-and-1280-px)). | ✅ | ✅ |
| **Workflow** | The message "Enter a valid date." (Clarifications Q1) was added to `docs/REQUIREMENTS.md` F8 on 2026-12-20, so the requirements, the spec and CLAUDE.md agree. It is not committed yet. | ⚠️ | ✅ (REQUIREMENTS.md F8 updated 2026-12-20) |

**Result**: passes. There are no violations, so Complexity Tracking is empty. Three items need
the product owner's OK before implementation (below).

## Approvals needed before implementation

1. **Commit the `docs/REQUIREMENTS.md` F8 change on its own** (one new "When it goes wrong" row:
   From or To empty or not a real date → "Enter a valid date.", the last 7 days are shown),
   before the code.
2. **Sample orders in `data.sql`** (fake, local runs only). Today `data.sql` has dishes only, so a
   local report is empty until someone places orders by hand. The plan adds 28 fake orders
   spread over the last 10 days, placed relative to the current time, so the default report
   shows data. They cover every counted status, a cancelled cash order, a cancelled-but-paid card
   order, a cancelled unpaid card order, and the sold-out (Hawawshi) and hidden (Fatta) dishes.
   No order is left awaiting payment: the unpaid-order job would cancel it and return stock
   ([research R8](research.md#r8-sample-orders-for-local-runs)).
   They also appear in the F5 staff order list on local runs. Stock is not changed. If you would
   rather keep `data.sql` dishes-only, the quickstart falls back to placing orders by hand
   ([research R8](research.md#r8-sample-orders-for-local-runs)).
   **Approved by the product owner on 2026-12-20**: T042 and T043 are done.
3. **Screen text** that is not in the requirements (headings, labels, button and link texts,
   column names, CSV headers): see the
   [list](contracts/report-routes.md#screen-text-not-in-requirements).
   **Approved by the product owner on 2026-12-20**, as listed (without "No dishes sold in this
   period.", which was removed after `/speckit-analyze`).

## Project Structure

### Documentation (this feature)

```text
specs/005-sales-reports/
├── spec.md              # Feature specification (with Clarifications 2026-12-20)
├── plan.md              # This file
├── research.md          # Phase 0: decisions R1-R10
├── data-model.md        # Phase 1: what is read, report value objects, messages
├── quickstart.md        # Phase 1: how to check it by hand, screenshots
├── contracts/
│   └── report-routes.md # Phase 1: the 3 routes, parameters, answers, CSV layout
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 (/speckit-tasks; not created here)
```

### Source Code (repository root)

```text
src/main/java/com/freshbite/
├── admin/
│   ├── SalesReportController.java   # NEW: GET /admin/reports, /admin/reports/daily-sales.csv,
│   │                                #      /admin/reports/top-dishes.csv; HTTP only
│   ├── SalesReportService.java      # NEW: range rules, counted orders, Dubai days, top 10,
│   │                                #      cash/card, rounding (all F8 rules)
│   ├── ReportRange.java             # NEW: record(from, to); days(), startInstant(), endInstant()
│   ├── ReportRequest.java           # NEW: result of reading from/to: range to show, typed text,
│   │                                #      message (or none), whether figures are shown
│   ├── SalesReport.java             # NEW: record with daily rows, total row, top dishes, cash/card
│   ├── DailySalesRow.java           # NEW: record(date, orders, revenue, average)
│   ├── TopDishRow.java              # NEW: record(rank, dishId, name, quantity, revenue)
│   ├── PaymentMethodRow.java        # NEW: record(method, orders, revenue)
│   ├── SalesCsvWriter.java          # NEW: the two CSV files (quoting, formula guard, BOM, CRLF)
│   └── StaffPageAdvice.java         # CHANGED: staffSection "reports" for /admin/reports
├── common/
│   └── UserMessages.java            # CHANGED: the 4 F8 messages
└── order/
    └── CustomerOrderRepository.java # CHANGED: reportLines(start, end) projection query (+ ReportLine)

src/main/resources/
├── templates/
│   ├── admin/reports.html           # NEW: range form, notice, 3 tables, 2 download links
│   └── layout.html                  # CHANGED: "Reports" link in the staff nav
├── static/css/site.css              # CHANGED: .report-* rules using existing tokens only
└── data.sql                         # CHANGED (if approved, item 2): fake sample orders

src/test/java/com/freshbite/
├── admin/
│   ├── SalesReportServiceTest.java  # NEW: every rule, boundary and wrong input (service level)
│   ├── SalesCsvWriterTest.java      # NEW: layout, quoting, formula guard, no Total row
│   ├── AdminReportPageTest.java     # NEW: MockMvc page: messages, kept input, tables, F8 example
│   ├── AdminReportCsvTest.java      # NEW: MockMvc downloads: headers, file names, bad range, no PII
│   ├── AdminReportAccessTest.java   # NEW: visitor / customer / fetch / staff on all 3 routes
│   ├── SalesReportLoadTest.java     # NEW: 366 days, 10,000 orders, page + both CSVs < 3 s
│   └── ReportFixtures.java          # NEW: builds counted and not-counted orders at given times
├── menu/SampleDataTest.java         # CHANGED (if item 2 approved): sample orders cover the cases
└── web/StaffPagesMarkupTest.java    # CHANGED: report page labels, no inline style, nav link
```

**Structure Decision**: the report lives in the existing `com.freshbite.admin` package, because
`StaffPageAdvice` (staff header, `noindex`, `admin.js`) is scoped to that package and every
`/admin` route already is there. The one query goes into `CustomerOrderRepository`, next to the
other order queries. No new package, module or table.

## Delivery order

1. Commit the `docs/REQUIREMENTS.md` F8 row (approval 1).
2. `UserMessages` (F8 messages), `ReportRange`, `ReportRequest` and `SalesReportService` range
   rules, with tests (US1 range part).
3. `reportLines` query, `ReportFixtures`, and the counted-order rules, daily rows, Total row and
   rounding (US1), with tests.
4. Top 10 (US2) and cash/card (US3), with tests.
5. Controller, `reports.html`, nav link, CSS; page tests and access tests (US1-US3, US5).
6. `SalesCsvWriter` and the CSV routes (US4), with tests.
7. Load test (SC-001).
8. Sample orders in `data.sql` (if approved), then the visual check at 375/1280 px with
   screenshots in `docs/screenshots/` (`admin-reports-*.png`) and Lighthouse.
9. `mvnw verify`, and report the summary line.

## Test plan

| Area | Test class | What it proves (each a `@DisplayName` test) |
|---|---|---|
| Default range | `SalesReportServiceTest` | No dates → today and 6 days before in Dubai, even when UTC is still the day before (clock at 21:00 UTC); no message (FR-004, US1-1) |
| Bad dates | `SalesReportServiceTest`, `AdminReportPageTest` | Empty From, empty To, `2026-13-45`, `2026-02-30`, text, `20261201`, a very long value → "Enter a valid date." + the default report, fields reset (FR-008a, US1-11) |
| From after To | both | "The start date must be before the end date.", no figures, typed values kept; checked before the length rule (FR-006, US1-7) |
| Range length | both | 366 days accepted (including 2028-01-01..2028-12-31), 367 refused with "Choose a range of up to 366 days.", one day accepted (FR-007, US1-8, US1-10) |
| Future | `SalesReportServiceTest` | A To after today is accepted with no message; future days show 0 (FR-007a) |
| Counted orders | `SalesReportServiceTest` | The 8-order mix of US1-5: only 5 counted; a CANCELLED paid card order is never counted (FR-010) |
| Dubai days | `SalesReportServiceTest` | 20:30 UTC → next Dubai day; 23:59:59 and 00:00 Dubai boundaries; a card order placed 23:58 and paid 00:03 stays on its placed day (FR-005) |
| Copied prices | `SalesReportServiceTest` | A menu price changed after the order: revenue uses 65.00 (FR-011, US1-6, US2-3) |
| Daily table | `SalesReportServiceTest` | One row per day, oldest first, empty days 0 / 0.00 / 0.00; average half-up (100.00/3 = 33.33, 200.00/3 = 66.67); Total row = sums and range average (FR-013 to FR-016) |
| Top 10 | `SalesReportServiceTest` | 12 dishes → 10 rows; tie on quantity → higher revenue, then name A-Z; the tie at 10th leaves the 11th out; a renamed dish is one row under its latest name; a hidden dish still listed; fewer than 10 → only those (FR-017 to FR-020, US2) |
| Cash/card | `SalesReportServiceTest` | 25/17 example; both rows always present; sums equal the totals (FR-021, FR-022, US3) |
| Empty range | both | "No sales in this period.", tables with zeros, top dishes empty (FR-023, US1-9) |
| F8 example | `AdminReportPageTest` | 1-7 Dec: 42 orders, `5,670.00 AED`, `135.00 AED`, Koshari 68 first, Cash 25 / Card 17 (SC-002) |
| Page markup | `AdminReportPageTest`, `StaffPagesMarkupTest` | Labels for From/To, error under the fields with `aria-describedby` and focus, numbers right-aligned class, scroll box with a label, "Reports" nav link with `aria-current`, no inline style, `no-store` (FR-002, FR-009, FR-030, FR-031) |
| CSV | `SalesCsvWriterTest`, `AdminReportCsvTest` | Header rows; one row per day incl. zeros; no Total row; `YYYY-MM-DD`; `5670.00` with no "AED" or thousands separator; same figures as the page; quoting of `,` `"` and new lines; `=`/`+`/`-`/`@`/tab/CR names start with `'`; file names; `Content-Disposition: attachment`; UTF-8 BOM; bad or unreadable range → `303` to the page with the message and no file (FR-024 to FR-029, US4) |
| No personal data | `AdminReportCsvTest`, `AdminReportPageTest` | The fixture name, mobile, address and email appear in neither CSV nor the report page; no order numbers in the CSV (FR-026, SC-004) |
| Access | `AdminReportAccessTest` | For all 3 routes: visitor → `302 /admin/login`; customer → 403; fetch without login → 401; staff → 200 (FR-001, US5, SC-005) |
| Read-only | `SalesReportServiceTest` | Orders, statuses and stock are unchanged after a report and both CSVs (FR-032) |
| Logs | `AdminReportAccessTest` (log capture) | No fixture name, mobile or address in the log after a report and a download (FR-033) |
| Speed | `SalesReportLoadTest` | 10,000 counted orders over 366 days (plus not-counted ones): the page and each CSV under 3 s against a running server (FR-034, SC-001) |
| Sample data | `SampleDataTest` | The 28 sample orders include every counted status, a cancelled order, a cancelled-paid card order and no awaiting-payment order, all within the last 10 days; totals match their lines; stock is unchanged |

## Complexity Tracking

> **Fill ONLY if Constitution Check has violations that must be justified**

No violations. Nothing to justify.
