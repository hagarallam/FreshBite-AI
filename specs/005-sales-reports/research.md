# Research: Sales Reports for Staff (F8)

**Date**: 2026-12-20 | **Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md)

The Technical Context had no open questions. The stack is fixed, and the data model, staff login,
order statuses and Dubai-time helpers already exist (specs 002, 003, 004). This file records the
design decisions F8 needs and the options that were rejected.

## R1. "Today" and Dubai days

- **Decision**: "today" is `LocalDate.now(clock.withZone(DubaiTime.ZONE))`, using the injected
  application `Clock` (UTC, `TimeConfig`). A range From..To becomes the half-open instant range
  `[From 00:00 Dubai, (To + 1 day) 00:00 Dubai)`. An order's day is
  `createdAt.atZone(DubaiTime.ZONE).toLocalDate()`, using the time it was placed (Clarifications
  Q2).
- **Rationale**: one clock makes "today" testable with the existing `MutableClock`. A half-open
  range has no 23:59:59.999 edge and fits the `created_at` index. Dubai has no daylight saving, so
  every day is 24 h, but the code still converts through the zone rather than adding 4 hours.
- **Alternatives rejected**:
  - grouping by date in SQL (`DATE(CONVERT_TZ(...))`): different functions on H2 and MySQL, and it
    needs the MySQL time-zone tables;
  - the server's own zone: wrong on a UTC server.

## R2. One read-only query, totals in memory

- **Decision**: one JPQL projection query in `CustomerOrderRepository`:

  ```text
  reportLines(start, end): select o.id, o.createdAt, o.paymentMethod,
                                  l.menuItemId, l.itemName, l.unitPrice, l.quantity
    from OrderLine l join l.order o
   where o.createdAt >= :start and o.createdAt < :end
     and o.status in (NEW, PREPARING, OUT_FOR_DELIVERY, DELIVERED)
     and (o.paymentMethod = CASH or o.paid = true)
  ```

  It returns an interface projection `ReportLine` and runs in
  `@Transactional(readOnly = true)`. `SalesReportService` builds the following from these rows:
  - daily rows (distinct order ids per day, sum of `unitPrice × quantity`);
  - the Total row;
  - cash/card (distinct order ids per method);
  - top dishes (group by `menuItemId`).
- **Rationale**:
  - **Revenue comes from the copied line prices, as FR-011 says.** One source feeds every table,
    so the daily totals, the cash/card totals and the top-dishes revenue always agree (FR-022).
  - **Speed**: 10,000 orders × about 3 lines is about 30,000 rows of 7 small columns. On H2 and
    MySQL that is well under a second, and the `created_at` range uses `ix_order_created`.
  - **Privacy**: no customer column is selected, so personal data cannot reach the report by
    mistake.
  - **Same result on H2 and MySQL**, with no database-specific SQL.
- **Alternatives rejected**:
  - **Three `GROUP BY` queries** (per day, per dish, per method): grouping by Dubai day needs
    database-specific SQL (R1), and "latest name per dish" needs a fourth, correlated query.
  - **Using `customer_order.total`**: it equals the sum of the lines by construction. But a second
    source could drift from the top-dishes revenue, and FR-011 names the lines.
  - **Loading `CustomerOrder` entities**: this would read customer fields and lazy lines (N+1).
- **Safety limit**: 366 days is the largest range, so the row count is bounded by real order
  volume. `SalesReportLoadTest` proves the 3 s goal at 10,000 orders. At about 30 orders a day,
  real volume is about a third of that.

## R3. Reading and checking the range

- **Decision**: the controller passes the raw `from` and `to` text (or `null` when a parameter is
  absent) to `SalesReportService.read(fromText, toText)`. The service checks, in this order:
  1. **Both absent** → the default range, no message.
  2. **Only one of the two sent, either one empty, longer than 10 characters, or not a real date** → the default range with
     "Enter a valid date.". The date fields show the default range (FR-008a). The parser is strict
     `uuuu-MM-dd` with `ResolverStyle.STRICT`, so `2026-02-30`, `2026-13-45`, `20261201` and text
     are refused, and only ASCII digits are accepted.
  3. **From after To** → "The start date must be before the end date.", no figures, typed values
     kept (FR-006).
  4. **More than 366 days** (`DAYS.between(from, to) + 1 > 366`) → "Choose a range of up to 366
     days.", no figures, typed values kept (FR-007).
  5. Otherwise the range is accepted. Future days are allowed (FR-007a).

  The result is a `ReportRequest` holding the range to show (or none), the field values, and the
  message. Only `from` and `to` are read; any other parameter is ignored.
- **Rationale**: all rules are in the service, so the page and both CSV routes behave the same
  (FR-008). The order puts the most basic problem first: a date that can't be read can't be
  compared. Years are limited to 4 digits by the pattern, so a huge year cannot overflow the
  instant conversion.
- **Alternatives rejected**:
  - Spring's `@DateTimeFormat` binding: a bad value becomes a binding error or a 400 page, not the
    F8 message;
  - checking only in the page (`min`/`max` on the inputs): this breaks SEC-6.

## R4. Rounding and money

- **Decision**: sums use `BigDecimal` with no rounding (copied prices are scale 2, quantities are
  integers, so sums are exact). Average = `revenue.divide(orders, 2, HALF_UP)`. 0 orders gives
  `0.00`. The page shows amounts through `AedFormat` (`5,670.00 AED`). The CSV uses
  `toPlainString()` at scale 2 (`5670.00`).
- **Rationale**: R-1 and FR-012/FR-015. Half up matches `AedFormat`. Plain numbers in the CSV are
  read as numbers by spreadsheets in any locale that uses a decimal point.
- **Alternatives rejected**: `double` (rounding errors); "AED" in CSV cells (the spreadsheet would
  read them as text).

## R5. CSV by hand, safe for spreadsheets

- **Decision**: `SalesCsvWriter` writes:
  - a UTF-8 BOM, then CRLF line endings (RFC 4180);
  - fields quoted only when they hold `,`, `"`, CR or LF, with `"` doubled;
  - any text field starting with `=`, `+`, `-`, `@`, tab or CR prefixed with `'` (formula
    injection guard, FR-027). Only dish names are text; numbers and dates are written by the
    writer and never start with these characters.

  Header rows:
  - daily: `Date,Orders,Revenue (AED),Average order value (AED)`;
  - top dishes: `Rank,Dish,Quantity sold,Revenue (AED)`.

  Answer headers:
  - `Content-Type: text/csv; charset=UTF-8`;
  - `Content-Disposition: attachment; filename="freshbite-daily-sales-2026-12-01-to-2026-12-07.csv"`;
  - `Cache-Control: no-store`.
- **Rationale**: two small fixed tables need no CSV library (SEC-8). The BOM makes Excel open UTF-8
  correctly. The `'` prefix is the OWASP-recommended neutraliser and shows as plain text.
- **Alternatives rejected**:
  - OpenCSV or Commons CSV: a new library for about 40 lines of code;
  - tab-separated files: the requirements say CSV.

## R6. Page flow: GET form, no fetch

- **Decision**:
  - `GET /admin/reports?from=…&to=…` draws the whole page. The date form uses `method="get"` with
    two `<input type="date">` and a "Show report" button. The downloads are plain links to
    `GET /admin/reports/daily-sales.csv?from=…&to=…` and `…/top-dishes.csv?from=…&to=…`, built from
    the range shown.
  - A CSV request whose range is refused (FR-029, FR-008a) answers `303 See Other` to
    `/admin/reports?from=…&to=…` with the same raw values, URL-encoded. The page then shows the
    matching message, with no `#anchor`.
  - No new JavaScript.
- **Rationale**:
  - Nothing in F8 changes data, so there is no POST, no CSRF token to send and no fetch path to
    keep in step. The CLAUDE.md fetch rule is about cart and staff actions that change data.
  - A report address can be bookmarked or shared between staff, and Back works.
  - The form sits at the top of the page, so the new page opens where staff already are: nothing
    jumps.
  - With JavaScript off, everything works as it is.
- **Alternatives rejected**:
  - **fetch + HTML fragment for the tables**: extra code and tests, and it loses the shareable
    address. The only gain is avoiding a page load that does not move the page anyway.
  - **POST for the range**: not idempotent, needs CSRF, and the browser asks before resending it.

## R7. Page layout and look

- **Decision**: `admin/reports.html` uses the staff shell (`StaffPageAdvice`). From top to bottom:
  1. heading "Sales reports" and the range form (labels above the inputs, at least 48 px; "Show
     report" as a pill button);
  2. the message area under the fields (`role="alert"`, danger colour, red borders on the date
     fields; the first date field gets `autofocus` and `aria-describedby`);
  3. a calm notice for "No sales in this period.";
  4. three cards, each with an `h2` and a table: "Daily sales" (with a `<tfoot>` Total row), "Top
     10 dishes", "Cash and card";
  5. the two download links under their tables (`download` attribute, at least 44 px).

  Each table sits in `.report-scroll` (`overflow-x: auto`, `tabindex="0"`, `role="region"`,
  `aria-labelledby` its heading), so at 375 px only the table scrolls, never the page. Number cells use
  `.report-num` (right-aligned, `font-variant-numeric: tabular-nums`). Dates are shown as
  `1 Dec 2026`. New CSS uses only existing tokens (`--fb-space-*`, `--fb-radius`,
  `--fb-shadow-sm`, colours). Unlike the F5 order list, these tables stay tables at every width
  (no cards below 768 px): their columns are short and mostly numbers.
- **Rationale**: UI-10 (staff: denser tables, the same tokens), USE-1/USE-3, FR-030/FR-031, and
  "tables only" (no charts).
- **Alternatives rejected**: the F5 card layout below 768 px (366 cards of 4 numbers is hard to
  scan); a sticky header row (extra CSS, little gain).

## R8. Sample orders for local runs

- **Decision (approved 2026-12-20, plan item 2)**: append 28 fake orders to `data.sql`, placed
  1 to 238 hours before the current time, so the default report shows data on any day it is run.
  The time is built from the epoch
  (`DATEADD('SECOND', CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) AS BIGINT), TIMESTAMP '1970-01-01 00:00:00')`),
  so it is stored in UTC like every order time; casting `CURRENT_TIMESTAMP` to `TIMESTAMP` would use
  the machine's time zone and put the orders hours in the future.
  - `public_id`: fixed, obviously fake UUID literals (`00000000-0000-4000-8000-0000000000NN`),
    so the lines can find their order. This is acceptable only because `data.sql` is fake local
    data; real orders keep their random links (R-8);
  - `order_number`: set from the generated id after the inserts
    (`UPDATE customer_order SET order_number = 'FB-' || LPAD(CAST(id AS VARCHAR), 4, '0')`), the
    same rule as `assignOrderNumber()`, so the next order placed on the site continues the
    sequence without a clash;
  - `order_line.order_id`: found with `(SELECT id FROM customer_order WHERE public_id = '…')`,
    never by guessed ids;
  - names, mobiles and addresses clearly fake, for example "Sample Customer 1", `+971500000001`,
    "Sample address 1, Dubai";
  - lines copied from the sample dishes, with one older line of Koshari at `60.00` to show R-5.

  Every counted status is included, plus a cancelled cash order, a cancelled-but-paid card order
  and a cancelled unpaid card order. There is **no** order awaiting payment: on a local run the
  every-minute unpaid-order job would cancel it after 30 minutes and return its stock, and stock
  must not change. Totals are set from the lines by an `UPDATE`. Stock in `menu_item` is not
  changed. `data.sql` runs only on
  the embedded H2 database (local runs); tests use `spring.sql.init.mode=never`, and the `mysql`
  profile never loads it (CLAUDE.md "Never break" 17).
- **Rationale**: the user asked for sample data for local runs; without orders the report and its
  screenshots only show the empty state.
- **Alternative**: keep `data.sql` dishes-only and place orders by hand ([quickstart
  §2](quickstart.md#2-run-locally-and-get-some-orders)). This costs nothing, but only today's
  orders are possible, since order times can't be set from the site.

## R9. What is logged

- **Decision**: nothing new at INFO. On an unexpected error, the existing error handling logs the
  exception without request parameters. No order, line, customer or amount data is logged.
- **Rationale**: PRI-3 and FR-033. The report holds business figures, not personal data, but there
  is no need to log them.

## R10. How it is tested

- **Decision**:
  - **Service tests** (`@SpringBootTest`, H2, `MutableClock`) build orders with `ReportFixtures`
    at exact instants, status, method and paid flag, saved straight through the repositories.
    They check every rule in the [Test plan](plan.md#test-plan).
  - **MockMvc tests** check the page, the CSV routes and access, with `@WithMockUser(roles =
    "ADMIN")` and the existing customer test login.
  - **The load test** seeds 10,000 counted orders (plus about 1,000 that are not counted) with
    about 3 lines each, using `saveAll` in batches. It then times the page and both CSVs on a
    running server after a real staff login, as `AdminOrderListLoadTest` does.
- **Rationale**: the constitution (Principle II) and CLAUDE.md: happy path, every rule, every
  "When it goes wrong" line, edge cases and wrong input, each with a plain-language
  `@DisplayName`. There is no fetch path in F8 (R6); the "background request" header is tested
  only to prove a refused fetch gets 401.
