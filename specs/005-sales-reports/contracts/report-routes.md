# UI Contract: Report routes (F8)

**Date**: 2026-12-20 | **Plan**: [../plan.md](../plan.md) | **Builds on**:
[003 admin-routes](../../003-staff-admin/contracts/admin-routes.md)

## Rules for every report route

- **Access**: the same as every `/admin` route (003 contract):

  | Caller | Page or CSV request | Request with `X-Requested-With: fetch` |
  |---|---|---|
  | Visitor (not logged in) | `302` to `/admin/login`; after login, back to the asked address | `401`, empty body |
  | Logged in without ADMIN (a customer) | `403` friendly page | `403` |
  | Staff | as below | as below |

- **Method**: `GET` only. Nothing changes data (FR-032), so there is no CSRF token and no fetch
  path ([research R6](../research.md#r6-page-flow-get-form-no-fetch)). `POST` to these addresses
  → `403` (CSRF) or `405`, never a change.
- **Parameters**: only `from` and `to`, each as text `yyyy-MM-dd` (what `<input type="date">`
  sends). Anything else is ignored. The rules are in
  [data-model.md `ReportRequest`](../data-model.md#reportrequest-record-the-result-of-reading-from--to).
- **Headers**: `Cache-Control: no-store` on the page and on both files; the page has
  `<meta name="robots" content="noindex">` (staff shell).
- **Never**: an `#anchor` in a redirect, a stack trace, SQL, or a customer's name, mobile,
  address, email or order number.

## Routes

| Method | Path | Parameters | Result |
|---|---|---|---|
| GET | `/admin/reports` | `from`, `to` (optional) | `200`, the report page (below) for every input; bad input gives an F8 message, never an error page |
| GET | `/admin/reports/daily-sales.csv` | `from`, `to` | accepted range → `200` daily CSV; otherwise → `303` to `/admin/reports?from=…&to=…` (the same raw values, URL-encoded), where the page shows the message |
| GET | `/admin/reports/top-dishes.csv` | `from`, `to` | accepted range → `200` top-dishes CSV; otherwise → `303` as above |

For the CSV routes, "accepted" means `ReportRequest.range != null` **and** no message. Absent
parameters are accepted as the default last 7 days. An unreadable date is **not** accepted: it
gives no file (FR-008a).

## Report page (`/admin/reports`)

From top to bottom:

1. Staff header with the "Reports" link marked `aria-current="page"`.
2. `h1` "Sales reports". Under it, the range shown: "1 Dec 2026 to 7 Dec 2026".
3. Form `method="get" action="/admin/reports"`:
   - label "From" + `<input type="date" id="report-from" name="from">`;
   - label "To" + `<input type="date" id="report-to" name="to">`;
   - button "Show report".

   With a message: the message sits under the fields (`role="alert"`, danger colour), both inputs
   get `aria-invalid="true"` and `aria-describedby`, and `From` gets `autofocus`.
4. Shown only when a range is accepted:
   - "No sales in this period." as a notice, when the range has no counted orders;
   - **Daily sales** card: table with the columns Date | Orders | Revenue | Average order value;
     one row per day (`1 Dec 2026`, `0`, `0.00 AED`, `0.00 AED`); `<tfoot>` row "Total". Link
     "Download daily sales (CSV)".
   - **Top 10 dishes** card: Rank | Dish | Quantity sold | Revenue. Link "Download top dishes
     (CSV)".
   - **Cash and card** card: Payment method | Orders | Revenue, with the rows "Cash" and "Card".
5. When the range is refused (From after To, more than 366 days), no report cards and no download
   links are shown.

Every table sits in a scroll box (`role="region"`, `aria-labelledby` = its heading, `tabindex="0"`).
Number cells are right-aligned with tabular figures. Amounts are shown as `65.00 AED` /
`5,670.00 AED`.

## CSV files

Both files: UTF-8 with BOM, CRLF line endings, comma separator, RFC 4180 quoting, a header row,
`Content-Type: text/csv; charset=UTF-8`, `Content-Disposition: attachment; filename="…"`.

### Daily sales: `freshbite-daily-sales-{from}-to-{to}.csv`

```text
Date,Orders,Revenue (AED),Average order value (AED)
2026-12-01,6,810.00,135.00
2026-12-02,0,0.00,0.00
…
```

One row per day of the range, oldest first. **No Total row** (Clarifications Q4).

### Top dishes: `freshbite-top-dishes-{from}-to-{to}.csv`

```text
Rank,Dish,Quantity sold,Revenue (AED)
1,Koshari,68,4420.00
2,"Molokhia, with Rice",20,1100.00
…
```

0 to 10 rows, in the page's order. A dish name starting with `=`, `+`, `-`, `@`, tab or CR is
written with a leading `'` (FR-027). Names with `,`, `"` or line breaks are quoted.

Neither file has customer names, mobiles, addresses, emails, order numbers or order links
(FR-026). Cash vs card is on the page only.

## Screen text not in requirements

For the product owner to approve (plan approval item 3):

| Where | Text |
|---|---|
| Staff nav link | Reports |
| Page title / `h1` | Sales reports |
| Range line | {from} to {to} (for example "1 Dec 2026 to 7 Dec 2026") |
| Form | From · To · Show report |
| Card headings | Daily sales · Top 10 dishes · Cash and card |
| Daily columns | Date · Orders · Revenue · Average order value · footer: Total |
| Top dishes columns | Rank · Dish · Quantity sold · Revenue |
| Cash/card columns and rows | Payment method · Orders · Revenue · Cash · Card |
| Download links | Download daily sales (CSV) · Download top dishes (CSV) |
| CSV headers | `Date,Orders,Revenue (AED),Average order value (AED)` · `Rank,Dish,Quantity sold,Revenue (AED)` |
