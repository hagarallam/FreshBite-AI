# Feature Specification: Sales Reports for Staff (F8)

**Feature Branch**: `005-sales-reports` (spec directory name; no git branch was created)

**Created**: 2026-12-20

**Status**: Draft

**Input**: User description: "FreshBite sales reports for staff: feature F8 in docs/REQUIREMENTS.md.
Staff choose a date range (default the last 7 days, longest 366 days, days in Dubai time) and
see: a daily table (date, orders, revenue in AED, average order value; days without orders show
0); the top 10 dishes by quantity with revenue; and cash vs card totals. Only orders that are
NEW, PREPARING, OUT_FOR_DELIVERY or DELIVERED and paid (or cash) are counted, using the prices
copied into each order. Staff can download the daily table and the top dishes as CSV with no
personal data. A 366-day report with 10,000 orders loads in under 3 seconds. ADMIN role only.
Use the exact messages from F8. Out of scope: charts, profit, VAT, emailing reports."

**Source requirements**: `docs/REQUIREMENTS.md` F8 (Sales reports), F5 (staff login and ADMIN
role), R-1 (Money), R-3 (Order status), R-5 (Price copied), R-6 (Card orders), R-7 (Time),
SEC-4, SEC-6, SEC-7, PRI-3, USE-1 to USE-3, UI-1 to UI-12 (UI-10: staff pages), PERF-3. Where
this spec and the requirements disagree, the requirements win.

**Builds on**: `specs/002-checkout-and-payment` (orders, order lines with copied names and prices,
payment method, the paid flag and the AWAITING_PAYMENT state) and `specs/003-staff-admin` (staff
login, the ADMIN role, the staff page layout and navigation).

## Clarifications

### Session 2026-12-20

- Q: When the "From" or "To" date is missing or can't be read, what should the report page do? →
  A: Show the default last-7-days report and the message "Enter a valid date." under the date
  fields (FR-008, FR-008a). Added to docs/REQUIREMENTS.md F8 on 2026-12-20.
- Q: Which moment decides the day an order is counted on? → A: The Dubai day the order was placed,
  for cash and card orders alike; not the payment or delivery time (FR-005).
- Q: Should staff be allowed to choose a "To" date later than today? → A: Yes; future days show 0
  and no message is shown (FR-007a).
- Q: Should the daily table end with a "Total" row, and should the daily CSV include it? → A:
  Total row on the page only; the daily CSV holds day rows only (FR-016, FR-025).
- Q: If several dishes tie on quantity at 10th place, show exactly 10 or every tied dish? → A:
  Exactly 10 rows; ties are broken by higher revenue, then name A to Z (FR-017, FR-018).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See daily sales for a date range (Priority: P1)

Logged-in staff open "Reports" from the staff navigation. Without choosing anything they see the
last 7 days (today and the 6 days before it, in Dubai time): one row per day with the date, the
number of orders, the revenue in AED and the average order value in AED, and a total for the
whole range. They can choose another "From" and "To" date and see the report for that range.

**Why this priority**: the owner's first question is "how much did we sell, and on which days?".
The daily table answers it on its own and is the base for the other parts of the report.

**Independent Test**: with sample orders spread over several days in different statuses and
payment states, open the report with the default range and with a chosen range, and compare each
row with the expected counts and sums.

**Acceptance Scenarios**:

1. **Given** today is 20 Dec 2026 in Dubai, **When** staff open "Reports" without choosing dates,
   **Then** the range shown is 14 Dec 2026 to 20 Dec 2026 and the daily table has exactly 7 rows,
   one per day, oldest first.
2. **Given** 1-7 Dec 2026 holds 42 counted orders with a total of `5,670.00 AED`, **When** staff
   choose From 1 Dec 2026 and To 7 Dec 2026, **Then** the range total shows 42 orders, revenue
   `5,670.00 AED` and average `135.00 AED` (the F8 example).
3. **Given** a range in which 3 Dec has no counted orders, **When** the report is shown, **Then**
   3 Dec still has a row showing 0 orders, `0.00 AED` revenue and `0.00 AED` average.
4. **Given** an order placed at 20:30 UTC on 5 Dec (00:30 on 6 Dec in Dubai), **When** the report
   is shown, **Then** that order is counted on 6 Dec, not 5 Dec (R-7).
5. **Given** one cash order of each status NEW, PREPARING, OUT_FOR_DELIVERY and DELIVERED, a paid
   card order that is NEW, a card order still AWAITING_PAYMENT, a cancelled cash order and a card
   order that is CANCELLED but paid, **When** the report covers their day, **Then** only the first
   five are counted.
6. **Given** a dish whose menu price was changed from `65.00 AED` to `70.00 AED` after an order of
   2 portions at `65.00 AED`, **When** the report is shown, **Then** that order adds `130.00 AED`
   to revenue, not `140.00 AED` (R-5).
7. **Given** staff choose From 7 Dec and To 1 Dec, **When** they ask for the report, **Then** they
   see "The start date must be before the end date." and no report figures for that range.
8. **Given** staff choose a range of 367 days, **When** they ask for the report, **Then** they see
   "Choose a range of up to 366 days."; **Given** a range of exactly 366 days, **Then** the report
   is shown.
9. **Given** a range with no counted orders, **When** the report is shown, **Then** staff see "No
   sales in this period." and every table still shows its zeros.
10. **Given** From and To are the same day, **When** the report is shown, **Then** it shows a
    single-day report with one row.
11. **Given** today is 20 Dec 2026 in Dubai, **When** staff send the range with From empty or set
    to `2026-13-45`, **Then** they see "Enter a valid date." under the date fields and the report
    for 14-20 Dec 2026, with the date fields showing that range.

---

### User Story 2 - See the top 10 dishes (Priority: P2)

On the same report, staff see the 10 dishes sold most by quantity in the chosen range, with the
quantity sold and the revenue from each dish, so the kitchen knows what to prepare more of.

**Why this priority**: useful for planning stock, but the owner can run the kitchen with the daily
totals alone; this story adds detail to User Story 1.

**Independent Test**: with sample orders where 12 different dishes were sold in known quantities,
open the report and check which 10 appear, their order and their figures.

**Acceptance Scenarios**:

1. **Given** 12 dishes were sold in counted orders in the range, **When** the report is shown,
   **Then** the top-dishes table lists exactly the 10 with the highest quantity, highest first,
   each with its rank, name, quantity sold and revenue in AED.
2. **Given** Koshari sold 68 portions in 1-7 Dec, more than any other dish, **When** staff open
   that range, **Then** Koshari is first with quantity 68 (the F8 example).
3. **Given** Koshari was sold at `65.00 AED` on some days and `70.00 AED` on others in the range,
   **When** the report is shown, **Then** Koshari's revenue is the sum of the copied price times
   quantity of each of its order lines (R-5).
4. **Given** portions of a dish appear in a cancelled order and in an order still awaiting card
   payment, **When** the report is shown, **Then** those portions are not counted.
5. **Given** fewer than 10 dishes were sold in the range, **When** the report is shown, **Then**
   the table lists only those dishes; **Given** no dish was sold, **Then** the table is empty and
   the page shows "No sales in this period.".
6. **Given** two dishes sold the same quantity, **When** the report is shown, **Then** the one
   with the higher revenue is listed first; if revenue is also equal, they are listed in
   alphabetical order of name.
7. **Given** 11 dishes were sold and the 10th and 11th sold the same quantity, **When** the report
   is shown, **Then** the table has exactly 10 rows and the 11th dish (lower revenue, or later
   name if revenue is equal) is left out.

---

### User Story 3 - Compare cash and card (Priority: P2)

On the same report, staff see, for the chosen range, how many orders were paid in cash and how
many by card, and the revenue from each, so they know how much cash the drivers should have
brought back and how much should arrive from the card provider.

**Why this priority**: helps the owner reconcile money, but it depends on the same counted orders
as User Story 1 and adds no new data.

**Independent Test**: with known cash and card orders in a range, check both rows and that they
add up to the range total of the daily table.

**Acceptance Scenarios**:

1. **Given** 1-7 Dec holds 25 counted cash orders and 17 counted card orders, **When** staff open
   that range, **Then** the payment-method table shows Cash: 25 orders and Card: 17 orders, each
   with its revenue (the F8 example).
2. **Given** any range, **When** the report is shown, **Then** cash orders plus card orders equal
   the range total of orders, and cash revenue plus card revenue equal the range total revenue.
3. **Given** a range with only cash orders, **When** the report is shown, **Then** the Card row
   still appears with 0 orders and `0.00 AED`.

---

### User Story 4 - Download the tables as CSV (Priority: P3)

From the report, staff download the daily table and the top-dishes table as CSV files for the
chosen range, to open in a spreadsheet or pass to the accountant. The files hold no personal data.

**Why this priority**: convenient for bookkeeping, but staff can read the same figures on the
page; it is the last piece of F8.

**Independent Test**: download both files for a known range, open them in a spreadsheet, compare
them with the page, and search them for any customer name, mobile, address or email.

**Acceptance Scenarios**:

1. **Given** a valid range is shown, **When** staff press "Download daily sales (CSV)", **Then**
   they receive a CSV file with a header row and one row per day of the range (including days with
   0), holding the date, number of orders, revenue and average order value, with the same figures
   as the page, and no "Total" row.
2. **Given** a valid range is shown, **When** staff press "Download top dishes (CSV)", **Then**
   they receive a CSV file with a header row and the same dishes, order and figures as the page's
   top-dishes table.
3. **Given** the sample data holds customer names, mobiles, addresses and emails, **When** both
   files are downloaded for a range that contains those customers' orders, **Then** none of those
   values appears anywhere in either file.
4. **Given** a range that breaks a date rule, **When** staff ask for a CSV, **Then** no file is
   produced and they see the same F8 message as on the page.
5. **Given** a dish whose name starts with `=`, `+`, `-` or `@`, **When** the top-dishes CSV is
   opened in a spreadsheet, **Then** the name is shown as text and is never run as a formula.

---

### User Story 5 - Only staff can see reports (Priority: P1)

Reports and their downloads are for staff only. Visitors and logged-in customers can never see
them, by link or by guessing the address.

**Why this priority**: sales figures are business data. This rule must hold from the very first
version of the page.

**Independent Test**: open the report page and both downloads as a visitor, as a logged-in
customer and as staff.

**Acceptance Scenarios**:

1. **Given** a visitor who is not logged in, **When** they open the report page or a CSV download
   address, **Then** they are sent to the staff login page and see no figures.
2. **Given** a logged-in customer, **When** they open the report page or a CSV download address,
   **Then** they get the friendly 403 page and see no figures.
3. **Given** logged-in staff, **When** they open the report page and the downloads, **Then** they
   get them.

---

### Edge Cases

- Range of exactly 366 days (for example 1 Jan 2028 to 31 Dec 2028 in a leap year) is accepted;
  367 days is refused with "Choose a range of up to 366 days.". The day count includes both the
  From and the To day.
- From equal to To is a valid one-day range.
- From after To and longer than 366 days cannot both apply; From after To is checked first.
- An empty or unreadable date (for example `2026-13-45` or text typed into the address) never
  causes an error page; the page shows "Enter a valid date." and the default last-7-days report
  (FR-008a). Opening "Reports" with no dates at all is not an error and shows no message (FR-004).
- A range that reaches into the future is allowed with no message; future days show 0 (FR-007a).
- Orders placed close to midnight are counted on their Dubai day (an order at 23:59 Dubai time is
  on that day, at 00:00 on the next). A card order placed at 23:58 and paid at 00:03 Dubai time
  is counted on the day it was placed (FR-005).
- An order whose status changes later (for example cancelled after the report was opened) is
  counted or not according to its status at the moment the report is produced.
- A card order that was cancelled before or after it was paid is never counted, even though it may
  be marked paid (CANCELLED is always excluded).
- A cash order is counted in every counted status, although cash orders are not marked paid.
- A dish whose name in the menu changed between orders: its order lines are grouped as one dish,
  shown under the name copied into its most recent counted order line in the range.
- A dish that has since been hidden from the menu still appears in the top-dishes table if it sold
  in the range.
- Revenues of 1,000 AED and more are shown with a thousands separator on the page
  (`5,670.00 AED`), as in the F8 example.
- Average order value is revenue divided by number of orders, rounded to 2 decimals (half up); a
  day or range with 0 orders shows `0.00 AED`, never an error.
- Very large ranges with many orders (366 days, 10,000 orders) still load in under 3 seconds.

## Requirements *(mandatory)*

### Functional Requirements

**Access**

- **FR-001**: The report page and both CSV downloads MUST require the ADMIN role, the same as every
  other staff page (F5, F8). A visitor MUST be sent to the staff login page; a logged-in customer
  MUST get the friendly 403 page. No figures are shown to either.
- **FR-002**: The staff navigation MUST include a "Reports" link to the report page.

**Date range**

- **FR-003**: Staff MUST be able to choose a "From" date and a "To" date, each with a visible label
  (USE-3).
- **FR-004**: When no range is chosen, the report MUST cover the last 7 days including today:
  today in Dubai time and the 6 days before it.
- **FR-005**: Each day MUST run from 00:00 to 23:59:59 Dubai time (Asia/Dubai, UTC+4), and an order
  MUST belong to the Dubai day on which it was placed (R-7), for cash and card orders alike. The
  time a card payment was confirmed and the time an order was delivered MUST NOT move an order to
  another day.
- **FR-006**: If From is after To, the system MUST show "The start date must be before the end
  date." and MUST NOT show figures for that range. From equal to To is allowed.
- **FR-007**: If the range covers more than 366 days (counting both From and To), the system MUST
  show "Choose a range of up to 366 days." and MUST NOT show figures for that range.
- **FR-007a**: "From" and "To" MAY be later than today. Such a range is accepted (FR-006 and FR-007
  still apply), no message is shown, and days after today show 0 orders and `0.00 AED`.
- **FR-008**: The date rules MUST be checked on the server for the page and for each CSV download,
  whatever the page sends (SEC-6). A missing or unreadable date MUST NOT produce an error page.
- **FR-008a**: If staff send only one of "From" and "To", or either one is empty or not a real date, the system
  MUST show "Enter a valid date." under the date fields and, below it, the report for the default
  last 7 days (FR-004), with the date fields set to that range. Opening "Reports" with no dates at
  all shows the default report without a message. A CSV request with an empty or unreadable date
  MUST produce no file and show the same page and message.
- **FR-009**: After an error, the date fields MUST keep what staff typed, and the message MUST sit
  under the date fields in the danger colour (UI-10).

**Which orders count**

- **FR-010**: An order MUST be counted only if its status is NEW, PREPARING, OUT_FOR_DELIVERY or
  DELIVERED, and it is either a cash order or a card order marked paid. Orders that are CANCELLED
  (paid or not) or AWAITING_PAYMENT MUST NOT be counted.
- **FR-011**: All revenue MUST be calculated from the item names, unit prices and quantities
  copied into each order when it was placed (R-5), never from current menu prices. An order's
  revenue is the sum of its lines' unit price times quantity.
- **FR-012**: All amounts MUST be in AED with 2 decimals (R-1), calculated without rounding until
  the final figure.

**Daily sales table**

- **FR-013**: The report MUST show one row for every day in the range, oldest first, with the
  date, the number of counted orders, the revenue (AED) and the average order value (AED).
- **FR-014**: A day without counted orders MUST show 0 orders, `0.00 AED` revenue and `0.00 AED`
  average.
- **FR-015**: Average order value MUST be revenue divided by the number of orders, rounded half up
  to 2 decimals.
- **FR-016**: On the page, the table MUST end with a "Total" row for the whole range: total orders,
  total revenue and the average order value over the range (total revenue divided by total
  orders, as in FR-015). The daily CSV MUST NOT contain this row (FR-025).

**Top dishes**

- **FR-017**: The report MUST show the top 10 dishes by quantity sold in counted orders in the
  range, highest first, each with rank, dish name, quantity sold and revenue (AED).
- **FR-018**: Ties in quantity MUST be ordered by higher revenue first, then by name A to Z. The
  table and its CSV MUST never hold more than 10 rows: a dish tied with the 10th place that comes
  later in this order is left out.
- **FR-019**: Order lines MUST be grouped by dish, so one dish is one row even if its copied name
  or price changed during the range; the row shows the name copied into the dish's most recent
  counted order line in the range.
- **FR-020**: If fewer than 10 dishes sold, only those MUST be listed.

**By payment method**

- **FR-021**: The report MUST show two rows, Cash and Card, each with the number of counted orders
  and their revenue (AED); a method with no orders shows 0 and `0.00 AED`.
- **FR-022**: Cash plus card MUST equal the range totals of the daily table, for orders and for
  revenue.

**Empty range**

- **FR-023**: If the range holds no counted orders, the page MUST show "No sales in this period."
  and every table MUST still be shown with its zeros (the top-dishes table empty).

**CSV export**

- **FR-024**: Staff MUST be able to download, for the range shown, the daily table as one CSV file
  and the top-dishes table as another CSV file.
- **FR-025**: Each CSV MUST have a header row and the same rows, order and figures as the page's
  table, except that the daily CSV holds only one row per day (no "Total" row, so a spreadsheet
  sum of a column gives the range total). The daily CSV MUST include days with 0 orders. Dates MUST be written as `YYYY-MM-DD` and
  amounts as plain numbers with 2 decimals and no currency sign or thousands separator, so a
  spreadsheet reads them as numbers; the header names say the amounts are in AED.
- **FR-026**: A CSV MUST contain no personal data: no customer names, mobiles, addresses or emails,
  and no order numbers or order links (F8, PRI-1).
- **FR-027**: Any text value that a spreadsheet could run as a formula (starting with `=`, `+`, `-`,
  `@`, tab or carriage return) MUST be written so it is read as plain text.
- **FR-028**: Each file name MUST say what it holds and the range, for example
  `freshbite-daily-sales-2026-12-01-to-2026-12-07.csv` and
  `freshbite-top-dishes-2026-12-01-to-2026-12-07.csv`.
- **FR-029**: A CSV request with a range that breaks FR-006 or FR-007 MUST produce no file; staff
  see the report page with the matching F8 message.

**Look, safety and speed**

- **FR-030**: The report page MUST follow the staff-page look (UI-1 to UI-12, UI-10 denser table
  layout): tables only, no charts. At 375 px wide it MUST have no sideways page scrolling; wide
  tables scroll inside their own box.
- **FR-031**: Numbers in the tables MUST be right-aligned with tabular figures, and amounts shown
  as `65.00 AED` (with a thousands separator from `1,000.00 AED`).
- **FR-032**: The report MUST only read data: opening a report or downloading a CSV MUST NOT change
  any order, stock or other data.
- **FR-033**: Error pages MUST NOT show technical details (SEC-7), and logs MUST NOT hold personal
  data from the orders being reported (PRI-3).
- **FR-034**: A report for 366 days covering 10,000 counted orders MUST load in under 3 seconds,
  and each CSV for that range MUST download in under 3 seconds (F8, PERF-3).

**Not included**

- **FR-035**: Charts, profit and cost of goods, VAT reports, emailing or scheduling reports, and
  reports per customer MUST NOT be built (F8 "Not included").

### Key Entities *(include if feature involves data)*

- **Report range**: the From and To dates chosen by staff (or the default last 7 days), each a
  whole Dubai day. Not stored.
- **Counted order**: an existing order (from F3/F4) that meets FR-010; provides its placed time,
  payment method and its order lines. No new stored data.
- **Order line**: existing; provides dish id, copied dish name, copied unit price and quantity.
- **Daily row**: date, number of orders, revenue, average order value. Calculated, not stored.
- **Top-dish row**: rank, dish name, quantity sold, revenue. Calculated, not stored.
- **Payment-method row**: Cash or Card, number of orders, revenue. Calculated, not stored.

No new tables or stored fields are needed for this feature.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A report for 366 days with 10,000 counted orders appears in under 3 seconds, and each
  of its CSV files downloads in under 3 seconds.
- **SC-002**: For the F8 example data (1-7 Dec), the report shows exactly 42 orders, revenue
  `5,670.00 AED`, average `135.00 AED`, Koshari first with 68 portions, and Cash 25 / Card 17.
- **SC-003**: In 100% of checks, the daily totals, the top-dishes revenue and the payment-method
  totals match a hand count of the counted orders using copied prices, to the fil.
- **SC-004**: 0 personal data values (names, mobiles, addresses, emails) appear in any CSV file
  produced from the sample data.
- **SC-005**: 0 report pages or CSV files are reachable by a visitor or a logged-in customer.
- **SC-006**: Staff can see last week's sales with one click on "Reports", and any other range in
  under 30 seconds, on a phone at 375 px wide with no sideways scrolling.
- **SC-007**: Every F8 message appears word for word in the situation the requirements give.

## Assumptions

- The report reflects each order's status at the moment the report is produced; past reports are
  not stored.
- Revenue is the sum of copied line prices times quantities, which equals the order total; there
  is no delivery fee, discount or VAT in v1.
- Dishes are grouped by the dish id copied into each order line, so a renamed dish stays one row.
- The CSV export covers the daily table and the top-dishes table only, as F8 says; the cash vs card
  table is on the page only.
- Staff use the single staff account from F5; there are no report permissions beyond the ADMIN
  role.
- Sample data for testing reports (including enough orders to measure SC-001) is fake and used
  only in tests and local runs.
