---

description: "Task list for F8 Sales Reports for Staff"
---

# Tasks: Sales Reports for Staff (F8)

**Input**: Design documents from `specs/005-sales-reports/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/report-routes.md](contracts/report-routes.md),
[quickstart.md](quickstart.md)

**Tests**: required. The constitution (Principle II) and CLAUDE.md ask for tests of the happy
path, every rule, every "When it goes wrong" line, edge cases and wrong input. Each test has a
plain-language `@DisplayName`. Write each story's tests first, and see them fail before the code
is written.

**Organization**: tasks are grouped by user story, in priority order: US1 (P1), US5 (P1), US2
(P2), US3 (P2), US4 (P3). The report rules all live in one service and one page, so later stories
add to files from US1. Tasks on the same file are therefore never marked [P] against each other.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (a different file, no dependency on an unfinished task)
- **[Story]**: the user story from spec.md (US1-US5)
- Paths are from the repository root. Main code is in `src/main/java/com/freshbite/`, tests are
  in `src/test/java/com/freshbite/`.

---

## Phase 1: Setup (approvals and the requirements change)

**Purpose**: the gates from [plan.md "Approvals needed"](plan.md#approvals-needed-before-implementation).
No code yet.

- [X] T001 Commit the uncommitted F8 row in `docs/REQUIREMENTS.md` ("From or To empty or not a real date" → "Enter a valid date.") on its own, with only that file in the commit (plan approval 1)
- [X] T002 Write down the product owner's answers to plan approvals 2 (sample orders in `data.sql`) and 3 (screen text in [contracts/report-routes.md](contracts/report-routes.md#screen-text-not-in-requirements)) under "Approvals needed before implementation" in `specs/005-sales-reports/plan.md`. T042 follows answer 2, and any change to screen text goes into the contract before T021

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: the messages, value objects, the one report query and the test fixtures that every
story uses.

**⚠️ CRITICAL**: no user story work starts until this phase is done.

- [X] T003 [P] Add the four F8 messages as constants `REPORT_FROM_AFTER_TO`, `REPORT_RANGE_TOO_LONG`, `REPORT_NO_SALES` and `REPORT_INVALID_DATE`, word for word from data-model.md "Exact messages used by this feature", in `src/main/java/com/freshbite/common/UserMessages.java`. Add `specs/005-sales-reports/data-model.md` to the class comment's list of sources
- [X] T004 [P] Create the record `ReportRange` (data-model.md `ReportRange.from`, `ReportRange.to`) with `days()`, `startInstant()`, `endInstant()` (exclusive, next day 00:00 Dubai), `dates()` and `static lastSevenDays(LocalDate today)`. Convert through `DubaiTime.ZONE` (research R1). Refuse `from` after `to` in the constructor (a programming error, never user input). File: `src/main/java/com/freshbite/admin/ReportRange.java`
- [X] T005 [P] Create the record `ReportRequest` (data-model.md `ReportRequest.range`, `ReportRequest.fromText`, `ReportRequest.toText`, `ReportRequest.message`) with `showsFigures()` (range present) and `acceptedForDownload()` (range present and no message; contract "Routes"). File: `src/main/java/com/freshbite/admin/ReportRequest.java`
- [X] T006 [P] Create the record `DailySalesRow` (data-model.md `DailySalesRow.date`, `DailySalesRow.orders`, `DailySalesRow.revenue`, `DailySalesRow.average`). `date` is null only for the Total row. Add `dateText()` (`1 Dec 2026`, English month names), `revenueText()` and `averageText()` through `AedFormat`. File: `src/main/java/com/freshbite/admin/DailySalesRow.java`
- [X] T007 [P] Create the record `TopDishRow` (data-model.md `TopDishRow.rank`, `TopDishRow.dishId`, `TopDishRow.name`, `TopDishRow.quantity`, `TopDishRow.revenue`) with `revenueText()`. File: `src/main/java/com/freshbite/admin/TopDishRow.java`
- [X] T008 [P] Create the record `PaymentMethodRow` (data-model.md `PaymentMethodRow.method`, `PaymentMethodRow.orders`, `PaymentMethodRow.revenue`) with `label()` ("Cash" / "Card", contract screen text) and `revenueText()`. File: `src/main/java/com/freshbite/admin/PaymentMethodRow.java`
- [X] T009 Create the record `SalesReport` (data-model.md `SalesReport.range`, `SalesReport.days`, `SalesReport.total`, `SalesReport.topDishes`, `SalesReport.byMethod`) with `empty()` and `rangeText()` ("1 Dec 2026 to 7 Dec 2026"). Lists are copied as unmodifiable. File: `src/main/java/com/freshbite/admin/SalesReport.java` (depends on T004, T006-T008)
- [X] T010 Add the projection interface `ReportLine` and the query `reportLines(Instant start, Instant end)` to `src/main/java/com/freshbite/order/CustomerOrderRepository.java`. The query follows data-model.md "Counted order: the rule in one line". It reads data-model.md `customer_order.id`, `customer_order.created_at`, `customer_order.status`, `customer_order.payment_method` and `customer_order.paid`. It also reads `order_line.order_id` (for the join), `order_line.menu_item_id`, `order_line.item_name`, `order_line.unit_price` and `order_line.quantity`. Select no customer column (research R2). Use a half-open range `>= start and < end`, and order by `o.createdAt, o.id, l.id`
- [X] T011 [P] Create the test helper `ReportFixtures`:
  - it saves dishes and orders at an exact `Instant`, with a given status, payment method, paid flag and lines (dish id, copied name, copied price, quantity), straight through the repositories;
  - it reaches each status through the allowed path: CASH starts NEW; CARD starts AWAITING_PAYMENT, then `markPaid()` and `moveTo(NEW)` when paid;
  - it holds fake personal-data constants (`NAME`, `MOBILE`, `ADDRESS`, `EMAIL`). It creates one fake customer account with `EMAIL` and links the test orders to it, so that the "no personal data" checks in T015 and T035 can find an email if one ever leaked;
  - it builds the F8 example data set: 1-7 Dec 2026, 42 orders, `5,670.00 AED`, Koshari 68, cash 25 / card 17.

  File: `src/test/java/com/freshbite/admin/ReportFixtures.java`
- [X] T012 Add `@DisplayName` tests for `reportLines` to `src/test/java/com/freshbite/order/CustomerOrderRepositoryTest.java`. They cover:
  - only counted orders are returned (the six rows of the data-model.md "Counted order" table);
  - an order exactly at `start` is in and one exactly at `end` is out;
  - the copied name and price are returned, not the current menu values.

  (Depends on T010, T011.)

**Checkpoint**: `mvnw test -Dtest=CustomerOrderRepositoryTest` passes; foundation ready.

---

## Phase 3: User Story 1 - See daily sales for a date range (Priority: P1) 🎯 MVP

**Goal**: staff open **Reports**, get the last 7 Dubai days by default, choose another range, and
see one row per day (orders, revenue, average) and a Total row, with every F8 range message.

**Independent Test**: with orders spread over several days in mixed statuses and payment states,
open the report with the default range and with chosen ranges (including wrong ones), and compare
each row with a hand count (spec US1, quickstart §3).

### Tests for User Story 1 ⚠️ (write first, see them fail)

- [X] T013 [US1] Create `src/test/java/com/freshbite/admin/SalesReportServiceTest.java` (`@SpringBootTest`, `@ActiveProfiles("test")`, `MutableClock`) with a nested group **"Reading the range"**. Each test checks data-model.md `ReportRequest.range`, `.fromText`, `.toText` and `.message` against the `ReportRequest` table:
  - no dates → today and 6 days before in Dubai, including when the clock is 21:00 UTC (already the next Dubai day), with no message (FR-004);
  - empty From, empty To, `2026-13-45`, `2026-02-30`, `20261201`, `abc`, an 11+ character value, `?from=2026-12-01` with no `to`, and `?to=2026-12-07` with no `from` → "Enter a valid date." with the last 7 days, fields reset (FR-008a);
  - From after To → its message, no range, typed text kept, and it wins over "too long" (FR-006);
  - 366 days, including 2028-01-01..2028-12-31, accepted; 367 refused with its message (FR-007);
  - the same day twice → one-day range;
  - a To date next week → accepted, no message (FR-007a).
- [X] T014 [US1] Add a nested group **"Daily sales"** to `src/test/java/com/freshbite/admin/SalesReportServiceTest.java`:
  - the 8-order mix of US1-5 counts exactly 5 (FR-010);
  - 20:30 UTC on 5 Dec counts on 6 Dec; 23:59:59 and 00:00 Dubai boundaries (FR-005);
  - a card order placed 23:58 Dubai and paid 00:03 stays on its placed day;
  - a menu price changed after the order: revenue uses the copied `65.00` (FR-011);
  - one row per day, oldest first; empty days show 0 / `0.00` / `0.00` (FR-013, FR-014);
  - the average rounds half up: 100.00 / 3 = 33.33, 200.00 / 3 = 66.67 (FR-015);
  - the Total row holds the sums and the range average (FR-016);
  - `empty()` is true when the range has no counted orders (FR-023);
  - orders, statuses and stock are unchanged after a report (FR-032).
- [X] T015 [P] [US1] Create `src/test/java/com/freshbite/admin/AdminReportPageTest.java` (MockMvc, `@WithMockUser(roles = "ADMIN")`). It checks:
  - `GET /admin/reports` with no dates shows 7 daily rows, the range line and a Total row;
  - the F8 example 1-7 Dec shows 42 orders, `5,670.00 AED` and `135.00 AED` in the Total row (SC-002);
  - each of the 3 range messages appears word for word under the fields;
  - after From-after-To or more than 366 days, there are no report cards and the typed values stay in the inputs;
  - with "Enter a valid date.", the inputs show the default range;
  - message markup: `aria-invalid`, `aria-describedby`, `autofocus` on From;
  - "No sales in this period." appears for an empty range, with zeros in the daily table;
  - `Cache-Control: no-store`;
  - the fixture name, mobile, address and email are not in the page;
  - every bad-date case answers 200, never an error page (SEC-7).

### Implementation for User Story 1

- [X] T016 [US1] Create `src/main/java/com/freshbite/admin/SalesReportService.java` with an injected `Clock`. First add `read(String fromText, String toText)`, which returns `ReportRequest` and applies research R3 in its exact order. Use a strict `uuuu-MM-dd` parser (`ResolverStyle.STRICT`, ASCII digits only, at most 10 characters) and the data-model.md `ReportRange.from` / `ReportRange.to` rules. Messages come from `UserMessages` (T003)
- [X] T017 [US1] Add `build(ReportRange range)` to `src/main/java/com/freshbite/admin/SalesReportService.java`, in `@Transactional(readOnly = true)`. It calls `reportLines(range.startInstant(), range.endInstant())` and builds:
  - one `DailySalesRow` per date (data-model.md `DailySalesRow.orders` as distinct order ids per Dubai day; `DailySalesRow.revenue` as the exact sum of `unitPrice × quantity`; `DailySalesRow.average` half up to 2 decimals, `0.00` for 0 orders);
  - the Total row (data-model.md `SalesReport.total`).

  Until US2 and US3, `topDishes` and `byMethod` are empty lists. This temporary state breaks data-model.md `SalesReport.byMethod` ("always 2 rows"). No US1 test or template part reads either field, and T032 ends this state (research R1, R2, R4)
- [X] T018 [US1] Create `src/main/java/com/freshbite/admin/SalesReportController.java` with `GET /admin/reports`. It reads the raw `from` / `to` parameters (`required = false`, as `String`) and calls `read`, then calls `build` when `showsFigures()`. The model gets `request`, `report` and `noSales`. It sets `Cache-Control: no-store` (contract "Report page"). The controller holds no rules
- [X] T019 [P] [US1] Add `staffSection` = `"reports"` for paths starting with `/admin/reports` in `src/main/java/com/freshbite/admin/StaffPageAdvice.java`
- [X] T020 [P] [US1] Add the "Reports" link (`th:href="@{/admin/reports}"`, `aria-current` when `staffSection == 'reports'`) after "Customer passwords" in the staff nav of `src/main/resources/templates/layout.html`
- [X] T021 [US1] Create `src/main/resources/templates/admin/reports.html` in the staff shell. Follow contract "Report page" items 1-5 for the parts US1 needs:
  - `h1` "Sales reports" and the range line;
  - the GET form with labelled `From` / `To` date inputs and "Show report";
  - the message under the fields with `role="alert"`;
  - the "No sales in this period." notice;
  - the **Daily sales** card: table in a `.report-scroll` region with `aria-labelledby` (its heading), `<tfoot>` Total row, and number cells with class `report-num`.

  No inline styles. Use the screen text from the contract (as approved in T002)
- [X] T022 [US1] Add `.report-*` rules to `src/main/resources/static/css/site.css` (research R7), using only existing tokens:
  - layout: form row and cards (`--fb-surface`, `--fb-radius`, `--fb-shadow-sm`, `--fb-space-*`);
  - `.report-scroll` with `overflow-x: auto` and a focus outline;
  - `.report-num` right-aligned with `font-variant-numeric: tabular-nums`;
  - a `tfoot` Total row in bold;
  - invalid inputs with a danger border.

  Mobile first, with no sideways page scroll at 375 px, and no new animation
- [X] T023 [US1] Extend `src/test/java/com/freshbite/web/StaffPagesMarkupTest.java` with `@DisplayName` tests:
  - the report page has a `<label for>` for each date input;
  - no `style=` attribute;
  - the "Reports" nav link is present and marked `aria-current="page"` on `/admin/reports`;
  - each table is in a labelled scroll region;
  - number cells carry `report-num`.

**Checkpoint**: `mvnw test -Dtest=SalesReportServiceTest,AdminReportPageTest,StaffPagesMarkupTest`
passes. The MVP daily report works on its own.

---

## Phase 4: User Story 5 - Only staff can see reports (Priority: P1)

**Goal**: the report page (and later the downloads) are refused to visitors and customers.

**Independent Test**: open `/admin/reports` as a visitor, as a logged-in customer, as a fetch
request without login, and as staff (spec US5).

- [X] T024 [P] [US5] Create `src/test/java/com/freshbite/admin/AdminReportAccessTest.java`. For `GET /admin/reports`:
  - visitor → `302` to `/admin/login`, and after a real staff login the answer goes back to `/admin/reports`;
  - logged-in customer (existing customer test login) → `403` friendly page with no figures;
  - `X-Requested-With: fetch` without login → `401` with an empty body;
  - staff → `200`.

  Also add a log-capture test: after a report, no fixture name, mobile or address appears in the log (FR-001, FR-033, contract "Rules for every report route")
- [X] T025 [US5] Run `AdminReportAccessTest`. The existing staff chain in `src/main/java/com/freshbite/config/SecurityConfig.java` is expected to cover `/admin/reports` with no change. Change that file only if a test fails, and keep deny-by-default

**Checkpoint**: P1 stories done: daily report, staff only.

---

## Phase 5: User Story 2 - See the top 10 dishes (Priority: P2)

**Goal**: the 10 dishes sold most in the range, with quantity and revenue from the copied prices.

**Independent Test**: with 12 dishes sold in known quantities, check which 10 appear, their order
and figures (spec US2).

### Tests for User Story 2 ⚠️

- [X] T026 [US2] Add a nested group **"Top 10 dishes"** to `src/test/java/com/freshbite/admin/SalesReportServiceTest.java`:
  - 12 dishes → exactly 10 rows, highest quantity first, ranks 1-10 (FR-017);
  - Koshari at 65.00 and 70.00 in the range → revenue is the sum of the copied lines (FR-011);
  - portions in cancelled or awaiting-payment orders are not counted;
  - a quantity tie → higher revenue first; a revenue tie as well → name A-Z (FR-018);
  - a tie at 10th place → the 11th dish is left out, so never more than 10 rows (Clarifications Q5);
  - a dish renamed in the range is one row under the name from its most recent counted line (FR-019);
  - a dish that is now hidden is still listed;
  - fewer than 10 dishes → only those; no sales → an empty list (FR-020).
- [X] T027 [P] [US2] Add top-dish page tests to `src/test/java/com/freshbite/admin/AdminReportPageTest.java`:
  - the F8 example shows Koshari first with 68;
  - the **Top 10 dishes** card has rank, name, quantity and revenue, with amounts as `AED`;
  - an empty range shows the top-dishes table with no rows, under the page's "No sales in this period." notice.

### Implementation for User Story 2

- [X] T028 [US2] Add the top dishes to `build` in `src/main/java/com/freshbite/admin/SalesReportService.java`:
  - group the report lines by data-model.md `TopDishRow.dishId`;
  - sum `TopDishRow.quantity` and `TopDishRow.revenue`;
  - pick `TopDishRow.name` from the latest line (latest `createdAt`, then highest order id);
  - sort by quantity desc, revenue desc, then name A-Z (case-insensitive, then exact), cut after 10, and number `TopDishRow.rank` from 1
- [X] T029 [US2] Add the **Top 10 dishes** card (contract "Report page" item 4) to `src/main/resources/templates/admin/reports.html`, in a labelled `.report-scroll` region, with `report-num` number cells

**Checkpoint**: US1 + US2 tests pass.

---

## Phase 6: User Story 3 - Compare cash and card (Priority: P2)

**Goal**: two rows, Cash and Card, with orders and revenue that add up to the range totals.

**Independent Test**: with known cash and card orders in a range, check both rows and that they
equal the Total row (spec US3).

### Tests for User Story 3 ⚠️

- [X] T030 [US3] Add a nested group **"Cash and card"** to `src/test/java/com/freshbite/admin/SalesReportServiceTest.java`:
  - the F8 example gives Cash 25 and Card 17 with their revenue;
  - cash + card = Total for both orders and revenue (FR-022);
  - a range with only cash orders still has a Card row with 0 and `0.00`;
  - an empty range has two zero rows (FR-021);
  - a cancelled paid card order is not in the Card row.
- [X] T031 [P] [US3] Add page tests to `src/test/java/com/freshbite/admin/AdminReportPageTest.java`: the **Cash and card** card shows the rows "Cash" and "Card", in that order, with orders and `AED` revenue; the F8 example shows 25 and 17

### Implementation for User Story 3

- [X] T032 [US3] Add the payment-method rows to `build` in `src/main/java/com/freshbite/admin/SalesReportService.java`: always 2 rows, CASH then CARD (data-model.md `PaymentMethodRow.method`), with data-model.md `PaymentMethodRow.orders` as distinct order ids and `PaymentMethodRow.revenue` as the line revenue
- [X] T033 [US3] Add the **Cash and card** card (contract "Report page" item 4) to `src/main/resources/templates/admin/reports.html`, in a labelled `.report-scroll` region with `report-num` cells

**Checkpoint**: the full report page is done.

---

## Phase 7: User Story 4 - Download the tables as CSV (Priority: P3)

**Goal**: two CSV files (daily sales, top dishes) for the range shown, safe for spreadsheets and
free of personal data.

**Independent Test**: download both files for a known range, compare them with the page, and
search them for customer data (spec US4, quickstart §4).

### Tests for User Story 4 ⚠️

- [X] T034 [P] [US4] Create `src/test/java/com/freshbite/admin/SalesCsvWriterTest.java` (plain unit test). It checks:
  - the UTF-8 BOM, CRLF line endings, and the exact header rows from contract "CSV files";
  - the daily file has one row per day including zeros, `YYYY-MM-DD` dates, `5670.00` with no `AED` or thousands separator, and **no Total row** (FR-025);
  - the top-dishes file keeps the page's order;
  - names with `,`, `"` or line breaks are quoted, with `"` doubled;
  - names starting with `=`, `+`, `-`, `@`, tab or CR get a leading `'` (FR-027);
  - the file names follow `freshbite-daily-sales-{from}-to-{to}.csv` and `freshbite-top-dishes-{from}-to-{to}.csv` (FR-028).
- [X] T035 [P] [US4] Create `src/test/java/com/freshbite/admin/AdminReportCsvTest.java` (MockMvc, ADMIN). For both routes it checks:
  - `200` with `text/csv; charset=UTF-8`, `Content-Disposition: attachment; filename="…"` and `Cache-Control: no-store`;
  - for the F8 example, the figures match the page (SC-002);
  - with no parameters, the default 7 days are returned;
  - From after To, more than 366 days, an unreadable date, or only one of `from`/`to` sent → `303` to `/admin/reports?from=…&to=…` with the raw values URL-encoded and no `#`, then the page shows the matching message (FR-029, FR-008a);
  - the fixture name, mobile, address and email, and any order number, are absent from both files (FR-026, SC-004).

### Implementation for User Story 4

- [X] T036 [US4] Create `src/main/java/com/freshbite/admin/SalesCsvWriter.java` (research R5):
  - `dailySales(SalesReport)` and `topDishes(SalesReport)` return the bytes: BOM, CRLF, RFC 4180 quoting, the formula guard on text fields, and amounts with `toPlainString()` at scale 2;
  - `dailyFileName(ReportRange)` and `topDishesFileName(ReportRange)` give the file names.

  It formats only; it holds no rules
- [X] T037 [US4] Add `GET /admin/reports/daily-sales.csv` and `GET /admin/reports/top-dishes.csv` to `src/main/java/com/freshbite/admin/SalesReportController.java`:
  - read the range with `read`;
  - if `acceptedForDownload()`, answer with the writer's bytes and the contract headers;
  - otherwise answer `303 See Other` to `/admin/reports` with the same raw `from` / `to`, built with `UriComponentsBuilder` and encoded, never with an `#anchor`.
- [X] T038 [US4] Add the links "Download daily sales (CSV)" and "Download top dishes (CSV)" under their cards in `src/main/resources/templates/admin/reports.html`. Build them from the range shown (`report.range`), with the `download` attribute and a tap target of at least 44 px (CSS in `site.css` if needed, tokens only). Show them only when a report is shown
- [X] T039 [US4] Add both CSV routes to `src/test/java/com/freshbite/admin/AdminReportAccessTest.java`, with the same four access cases as T024 (visitor `302`, customer `403`, fetch `401`, staff `200`). Extend the log-capture test to a download

**Checkpoint**: all five stories done; `mvnw test` is green.

---

## Phase 8: Polish and cross-cutting concerns

- [X] T040 [P] Create `src/test/java/com/freshbite/admin/SalesReportLoadTest.java` (`@SpringBootTest(webEnvironment = RANDOM_PORT)`, a real staff login through the form, as in `AdminOrderListLoadTest`):
  - seed 10,000 counted orders over 366 days, with about 3 lines each, plus about 1,000 orders that are not counted, using `saveAll` in batches;
  - check that `GET /admin/reports` for the 366 days, `daily-sales.csv` and `top-dishes.csv` each answer `200` in under 3 s (FR-034, SC-001).
- [X] T041 Check the speed headroom. If T040 is close to 3 s, look at the query plan for `reportLines` on H2 (`EXPLAIN`) and confirm `ix_order_created` is used. Record the measured times in `specs/005-sales-reports/plan.md` under Performance Goals
- [X] T042 Only if T002 approved sample orders: append the fake sample orders to `src/main/resources/data.sql` as research R8 describes:
  - 28 orders over the last 10 days, times built from the epoch so they are stored in UTC (research R8);
  - fixed fake `public_id` values, and `order_number` set by `UPDATE` from the id;
  - lines found by `public_id`, copied from the sample dishes, including Hawawshi, Fatta and one Koshari line at `60.00`;
  - every row of data-model.md "Counted order";
  - no stock change.

  If declined, skip this task and T043
- [X] T043 Only if T042 was done: add `@DisplayName` tests to `src/test/java/com/freshbite/menu/SampleDataTest.java`. They check that the sample orders cover every counted status, a cancelled cash order, a cancelled-but-paid card order and no awaiting-payment order, all within the last 10 days, and that the sold-out and hidden dishes are still sold out and hidden
- [ ] T044 Run the app (`mvnw spring-boot:run`) and check `/admin/reports` at **375 px and 1280 px** against UI-1 to UI-12 (quickstart §5): no sideways page scroll, tables scroll in their box, labels, focus outline, the error state and reduced motion. Save `docs/screenshots/admin-reports-375.png`, `admin-reports-1280.png`, `admin-reports-empty-375.png`, `admin-reports-empty-1280.png`, `admin-reports-error-375.png` and `admin-reports-error-1280.png`. Run Lighthouse Accessibility and record a score of at least 90. If no browser tool is available, tell the user exactly what to look at and which files to save
- [X] T045 Walk through `specs/005-sales-reports/quickstart.md` §3 and §4 by hand on the running app, and fix any difference from the spec
- [X] T046 [P] Check consistency:
  - `spec.md`, `plan.md`, `data-model.md` and `contracts/report-routes.md` match the code (route paths, file names, screen text, messages);
  - the `UserMessages` constants match `docs/REQUIREMENTS.md` F8 word for word;
  - update the docs where the code differs on purpose.
- [ ] T047 Run `mvnw verify` and report the real summary line (tests run, failures, errors, skipped). Do not skip, delete or weaken a test to make it pass; fix the code instead

---

## Dependencies and execution order

### Phase dependencies

- **Setup (Phase 1)**: none. T002 must be answered before T021 (screen text) and T042 (sample
  orders).
- **Foundational (Phase 2)**: after Setup. **Blocks every story.**
- **US1 (Phase 3)**: after Foundational. It creates the service, controller, page and CSS that
  later stories extend.
- **US5 (Phase 4)**: after T018 (the route exists).
- **US2 (Phase 5)** and **US3 (Phase 6)**: after US1. Both add to `SalesReportService`,
  `reports.html` and `SalesReportServiceTest`, so run them one after the other (either order).
- **US4 (Phase 7)**: after US1. Its CSV for top dishes needs US2 (T028) for real rows. T039 needs
  T024.
- **Polish (Phase 8)**: after the stories wanted; T040 needs US4 (both CSV routes).

### Within each story

Tests first and failing → records and service → controller → template and CSS → story checkpoint.

### Parallel opportunities

- Phase 2: T003, T004, T005, T006, T007, T008 and T011 are separate files (run together); T009
  after T004/T006-T008; T010 alone; T012 after T010 and T011.
- US1: T015 runs alongside T013/T014; T019 and T020 run alongside T016-T018.
- US5: T024 can be written while US1's page work goes on.
- US2 / US3: the page tests (T027, T031) run alongside their service tests.
- US4: T034 and T035 run together; T036 runs alongside the test writing.
- Polish: T040 and T046 run alongside T042-T045.

---

## Parallel example: User Story 1

```text
# Tests together (different files):
Task: "T013/T014 SalesReportServiceTest range and daily groups"
Task: "T015 AdminReportPageTest daily report page"

# Small wiring together, while the service is written:
Task: "T019 StaffPageAdvice staffSection reports"
Task: "T020 layout.html Reports nav link"
```

## Parallel example: User Story 4

```text
Task: "T034 SalesCsvWriterTest"
Task: "T035 AdminReportCsvTest"
Task: "T036 SalesCsvWriter"
```

---

## Implementation strategy

### MVP first (User Story 1 + User Story 5)

1. Phase 1 (approvals, commit the requirements row) and Phase 2 (foundation).
2. Phase 3 (US1): daily report with every range rule and message.
3. Phase 4 (US5): prove staff-only access.
4. **Stop and check**: `mvnw test`, then quickstart §3 rows for the daily table.

### Incremental delivery

1. + US2 (top 10) → test → show.
2. + US3 (cash/card) → test → show.
3. + US4 (CSV) → test → show.
4. Polish: load test, sample data (if approved), screenshots, `mvnw verify` with the real summary
   line.

## Notes

- One feature (F8) per change; nothing from F8 "Not included" (charts, profit, VAT, e-mail).
- Business rules only in `SalesReportService`. The controller translates HTTP; the CSV writer
  formats.
- Messages only from `UserMessages`, word for word from `docs/REQUIREMENTS.md` F8.
- No new library, table, column, index or JavaScript.
- Commit after each phase checkpoint, with the attribution lines.
