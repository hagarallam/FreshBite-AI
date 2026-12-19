# Data Model: Customer Accounts and Order History (F6, F7)

**Date**: 2026-12-19 | **Spec**: [spec.md](spec.md) | **Research**: [research.md](research.md)

## CustomerAccount (new table `customer`)

| Field | Type (MySQL) | Rules |
|---|---|---|
| `id` | BIGINT, auto | Internal only; never in a URL, a page or a log except as "account 42" in logs |
| `name` | VARCHAR(80) NOT NULL | 002 FR-005 via `ContactDetailsRules` |
| `email` | VARCHAR(254) NOT NULL, UNIQUE | Stripped, lower case (`Locale.ROOT`), valid format (R8); never changed from the website |
| `mobile` | VARCHAR(13) NOT NULL | R-2, saved as `+9715X` + 7 digits |
| `default_address` | VARCHAR(300) NULL | Optional; blank → NULL; else 5-300 characters |
| `password_hash` | VARCHAR(60) NOT NULL | `bcrypt(12, Base64(SHA-256(password)))` (R2) |
| `failed_attempts` | INT NOT NULL DEFAULT 0 | 0-4; wrong passwords in a row |
| `locked_until` | DATETIME(6) NULL | UTC; NULL when not locked |
| `must_choose_new_password` | BOOLEAN NOT NULL DEFAULT FALSE | TRUE after a staff reset |
| `temp_password_expires_at` | DATETIME(6) NULL | UTC; reset time + 24 h; NULL when no temporary password |
| `created_at` | DATETIME(6) NOT NULL | UTC |

Relationship: one account → many `customer_order` rows through the existing nullable
`customer_order.customer_id` (guest orders keep NULL). Accounts are never deleted from the website
in version 1.

### Login states (one account)

```text
            wrong (1st-4th)              5th wrong
  OPEN ─────────────────────▶ OPEN ─────────────────▶ LOCKED (15 min, count 0)
   ▲  ◀── correct (count 0) ──┘                          │
   └──────────── 15 minutes passed (count 0) ◀───────────┘
                 tries while LOCKED: not counted, lock not extended

  staff reset ─▶ TEMPORARY (must choose, expires +24 h, lock and count cleared,
                            other sessions end)
     TEMPORARY + correct temp password, before expiry ─▶ logged in, only "Choose a new password"
     TEMPORARY + temp password at/after expiry        ─▶ counted as wrong ("Wrong email or password.")
     new password saved ─▶ OPEN (flag off, expiry NULL, other sessions end)
```

## CustomerOrder (existing, from 002)

- `customer_id` (already in the table, nullable) is now filled when the order is placed while
  logged in (FR-023), and gets a foreign key to `customer.id`.
- New index `ix_order_customer (customer_id, created_at, id)` for "My orders".
- Nothing else changes; `customer_name`, `mobile` and `address` on the order are never updated
  from the account (FR-027).

## Values that are not stored

| Value | Where it lives | Notes |
|---|---|---|
| `CustomerPrincipal(id, stamp)` | the session's security context | `stamp` = SHA-256 of the current `password_hash` (R4) |
| "Go on to" target after login or a new password | session attribute | Only `/`, `/cart`, `/checkout` or a saved `GET /account/**` path (R7) |
| Temporary password (plain path) | one-time flash attribute | Between the reset POST and the next GET only (R13) |
| Typed email after a failed login | session attribute, at most 254 characters | Shown back in the form; never logged |

## Field rules (all checked on the server)

| Input | Accepted | Refused with |
|---|---|---|
| Email | after strip: 1-254 characters, one `@`, something before it, a dot in the part after it, no spaces or control characters | "Enter a valid email address." |
| Email already used (sign-up) | — | "An account with this email already exists. Log in instead." |
| Password (sign-up, new password) | exactly as typed; 10-64 characters (code points); ≥ 1 letter of any alphabet; ≥ 1 digit 0-9 | "Use 10 to 64 characters with at least one letter and one number." |
| New password equal to the temporary one | — | "Choose a password different from the temporary one." |
| Name | 002 FR-005 | "Enter your name (2 to 80 characters)." |
| Mobile | R-2 / 002 FR-006 | "Enter a UAE mobile number, e.g. 0501234567 or +971501234567." |
| Default address | blank, or 5-300 characters after strip | "Enter your delivery address (5 to 300 characters)." |
| Staff reset email | any text; matched after strip + lower case | "No customer account has this email." when no match |
| `page` on "My orders" | whole number ≥ 1 | anything else → page 1; past the end → last page |
| `{orderNumber}` | `^FB-\d{4,9}$` and owned by the logged-in account | "Order not found." (404) |

## Exact messages used by this feature

From `docs/REQUIREMENTS.md` (F3, F6, F7), word for word; constants in `UserMessages`:

| Constant | Text |
|---|---|
| `EMAIL_INVALID` | Enter a valid email address. |
| `EMAIL_TAKEN` | An account with this email already exists. Log in instead. |
| `PASSWORD_WEAK` | Use 10 to 64 characters with at least one letter and one number. |
| `CUSTOMER_LOGIN_WRONG` | Wrong email or password. |
| `CUSTOMER_LOGIN_LOCKED` | Too many attempts. Try again in 15 minutes. (same text as the staff lock) |
| `DETAILS_SAVED` | Your details are saved. |
| `PASSWORD_SAME_AS_TEMPORARY` | Choose a password different from the temporary one. |
| `NO_CUSTOMER_ACCOUNT` | No customer account has this email. |
| `resetQuestion(email)` | Reset the password for sara@example.com? |
| `temporaryPassword(email, pw)` | Temporary password for sara@example.com: [password]. Read it to the customer now. It is shown only once and works for 24 hours. |
| `NO_ACCOUNT_ORDERS` | You have no orders yet. |
| `ORDER_NOT_FOUND` (existing) | Order not found. |
| `PAYMENT_FAILED_LABEL` | Payment failed |
| (existing) name, mobile, address messages | from F3 |
| Checkout line | Have an account? Log in |
| Page title | Choose a new password |

## MySQL schema additions

Added to `src/main/resources/db/mysql/schema.sql` **before** `customer_order`:

```sql
CREATE TABLE IF NOT EXISTS customer (
    id                        BIGINT        NOT NULL AUTO_INCREMENT,
    name                      VARCHAR(80)   NOT NULL,
    email                     VARCHAR(254)  NOT NULL,
    mobile                    VARCHAR(13)   NOT NULL,
    default_address           VARCHAR(300)  NULL,
    password_hash             VARCHAR(60)   NOT NULL,
    failed_attempts           INT           NOT NULL DEFAULT 0,
    locked_until              DATETIME(6)   NULL,
    must_choose_new_password  BOOLEAN       NOT NULL DEFAULT FALSE,
    temp_password_expires_at  DATETIME(6)   NULL,
    created_at                DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_customer_email UNIQUE (email),
    CONSTRAINT ck_customer_failed CHECK (failed_attempts BETWEEN 0 AND 4)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
```

In `customer_order`: `CONSTRAINT fk_order_customer FOREIGN KEY (customer_id) REFERENCES customer (id)`
and `INDEX ix_order_customer (customer_id, created_at, id)`. For a database made before F6, the
file carries the commented one-off statements:

```sql
-- CREATE TABLE customer (...as above...);
-- ALTER TABLE customer_order ADD CONSTRAINT fk_order_customer FOREIGN KEY (customer_id) REFERENCES customer (id);
-- CREATE INDEX ix_order_customer ON customer_order (customer_id, created_at, id);
```
