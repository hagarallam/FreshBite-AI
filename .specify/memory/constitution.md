<!--
Sync Impact Report (scratch notes for review)
- Version change: 1.0.0 -> 1.1.0 (MINOR: new principle, expanded guidance)
- Modified principles:
  - III. Simplicity and a Fixed Stack: "no JavaScript framework" now reads "no JavaScript or CSS
    framework, no build step, no CDN"; plain JavaScript for interactions is allowed; simplicity
    is about the code, not a plain-looking page
- Added principles: VI. Experience and Look and Feel (UI-1 to UI-12 in docs/REQUIREMENTS.md)
- Added sections: none. Governance: Constitution Check now covers Principles I-VI.
- Sources: docs/REQUIREMENTS.md section 6 "Look and feel" and section 8; CLAUDE.md "Look and feel"
- Follow-up: specs/001-menu-and-cart (spec FR-009, research R7, plan, tasks) must be updated to
  drop the "#dish-{id}" redirect and use background requests (UI-7, UI-8).
-->

# FreshBite Constitution

## Core Principles

### I. Security and Privacy First (NON-NEGOTIABLE)

- Every input (quantity, name, mobile, email, password, address, price, stock, dates) MUST be
  validated on the server. Checks in the page are extra, never a replacement (SEC-6).
- Prices and totals MUST come from the database, never from the browser. Quantities sent by the
  browser are untrusted input: the server MUST check them against 1-20 and against the stock left
  (R-1, F2).
- Placing an order MUST need a logged-in customer account, checked on the server. Visitors may
  see the menu and use the cart, but checkout sends them to the customer login page; staff are
  refused (F3).
- Customers MUST see only their own orders: every order page uses the random, unguessable UUID
  link (plain numeric ids MUST NOT open an order, R-8) plus an ownership check on the server.
  Any other order returns "Order not found." with HTTP 404 and does not reveal that the order
  exists (F3, F7, SEC-4).
- Every `/admin` page, including staff reports and CSV exports, MUST require the ADMIN role.
  Anything not explicitly public MUST be denied by default. A customer account can never get the
  ADMIN role through the website (F5, F6, F8).
- Staff and customer passwords MUST be stored only as bcrypt hashes and MUST NOT be logged or
  shown (SEC-2).
- Secrets MUST NOT appear in code, config files or git. They come only from environment
  variables: `FRESHBITE_ADMIN_PASSWORD`, `FRESHBITE_DB_PASSWORD`,
  `FRESHBITE_STRIPE_SECRET_KEY`, `FRESHBITE_STRIPE_WEBHOOK_SECRET` (SEC-1).
- Card data MUST NOT be shown, stored or logged. Card numbers are typed only on Stripe's hosted
  page; FreshBite has no card-number field (SEC-5, F4).
- CSRF protection MUST stay on for every form; a form sent without the token is refused (SEC-3).
- Error pages MUST NOT show stack traces or SQL (SEC-7). Logs MUST NOT hold passwords, card data
  or full addresses (PRI-3).
- Only the personal data listed in PRI-1 is stored. Reports and CSV exports MUST contain no
  personal data: no names, mobiles, addresses or emails (F8).

**Rationale:** FreshBite takes payments and stores customers' names, mobiles and addresses. One
broken rule here exposes real people's data or money, so these rules have no exceptions.

### II. Tested Quality (NON-NEGOTIABLE)

- Every feature (F1-F8) MUST ship with automated tests that cover: the happy path, every rule,
  every "When it goes wrong" line in `docs/REQUIREMENTS.md`, edge cases (for example quantity 1,
  20 and 21; the last portion in stock) and wrong input.
- Every test MUST have a plain-language `@DisplayName`.
- `mvnw verify` (the Maven wrapper) MUST pass before a feature is called done, and the real
  summary line (tests run, failures, errors) MUST be reported. A test is never claimed as passed
  without being run.
- Tests MUST NOT be deleted, skipped, disabled or weakened to make the build pass. The code is
  fixed instead.

**Rationale:** the requirements are written as yes/no checks. Automated tests are how we prove
each check, and a green build is only meaningful if the tests are complete and honest.

### III. Simplicity and a Fixed Stack

- The stack is fixed: Java 21, Spring Boot 4, Maven (through the wrapper), Thymeleaf, Spring Data
  JPA, Spring Security, MySQL 8.4 in the `mysql` profile, H2 for local runs and tests (default),
  and the Stripe Java library with Stripe Checkout.
- No JavaScript or CSS framework (no React, Vue, Bootstrap), no front-end build step and no CDN.
  Hand-written CSS with design tokens and plain JavaScript in `static/js/` are used for the
  interactions Principle VI requires. Simplicity is about the code, never a reason for a
  plain-looking page.
- No new library or stack change without a written reason and the product owner's OK (SEC-8).
- Build only what `docs/REQUIREMENTS.md` asks for. Items in its "Not in version 1" list and each
  feature's "Not included" list MUST NOT be built.
- Business rules live in `*Service` classes, not in controllers or templates.

**Rationale:** a small kitchen needs a site that a small team can read, test and maintain. Every
extra library or feature adds risk and upkeep without helping a customer order food.

### IV. Dubai, UAE Locale

- Money is in AED, held as `BigDecimal` with 2 decimals and shown as `65.00 AED` (R-1). Stripe
  amounts use currency `aed` and are sent in fils (AED x 100): `160.00 AED` -> `16000` (F4).
- Mobile numbers MUST be UAE mobiles: `05` + one of `0 2 4 5 6 8` + 7 digits, or the same with
  `+971` instead of the first `0`. Spaces before and after are trimmed (R-2).
- All times MUST be shown in Asia/Dubai time, and report days follow Dubai time (R-7, F8).
- The site is English only in version 1.
- Every page MUST work at 375 px wide with no sideways scrolling, tap targets of at least 44 px,
  and a label on every input (USE-1, USE-3).

**Rationale:** every customer is in Dubai and most order on a phone. Wrong currency, rejected
local mobile numbers or times off by four hours are visible bugs to every user.

### V. Order and Payment Integrity

- Placing an order MUST be one transaction: create the order, reduce stock and empty the cart
  all succeed or nothing changes. The stock row MUST be locked so that only one customer gets the
  last portion (REL-1, F3).
- Item names and unit prices MUST be copied into `order_line` when the order is placed; later
  menu changes never change old orders (R-5).
- Order status MUST follow NEW -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED, or go to CANCELLED
  from any undelivered status. Cancelling returns stock. Every other change is refused with
  "This status change is not allowed." (R-3, R-4, F5).
- A card order stays AWAITING_PAYMENT until the server confirms `payment_status = "paid"` with
  Stripe (on return or through the `checkout.session.completed` webhook). The return URL is never
  trusted (R-6, F4).

**Rationale:** lost or double-sold orders and unpaid orders marked as paid are the exact
problems FreshBite exists to fix. These rules keep stock, money and order history correct.

### VI. Experience and Look and Feel

- Every page MUST follow the "Look and feel" rules UI-1 to UI-12 in `docs/REQUIREMENTS.md`:
  a warm, modern Egyptian street-food look with dish photos, rounded cards, a sticky header and
  one bold accent colour.
- Colours, fonts, spacing, radii and shadows MUST come only from the CSS variables (design
  tokens) at the top of `static/css/site.css`. No inline styles.
- Cart actions (add, change quantity, remove) MUST run as background requests (plain JavaScript
  `fetch` with the CSRF token): no page reload, and the page MUST NOT scroll by itself. The
  visitor sees immediate feedback ("Added ✓", a toast with the exact message). The same forms
  MUST still work with JavaScript turned off, and every rule is enforced on the server either way.
- Redirecting to an `#anchor` to keep the visitor's place is not allowed.
- Animations last 150-300 ms and are turned off when `prefers-reduced-motion: reduce` is set.
- A page is done only after it has been checked at 375 px and 1280 px wide against UI-1 to
  UI-12, with screenshots saved in `docs/screenshots/`.

**Rationale:** the owner asked for a site that "looks nice", and customers compare FreshBite
with polished delivery apps. A correct but plain page loses their trust; a page that jumps after
every click feels broken.

## Configuration and Data Constraints

- `FRESHBITE_ADMIN_PASSWORD`: locally, if empty, a random password is generated and printed once
  in the console. In staging and production profiles the application MUST refuse to start if it
  is empty.
- `FRESHBITE_STRIPE_SECRET_KEY`: test keys (`sk_test_...`) outside production. If empty, the
  clearly labelled simulated payment page is used. `FRESHBITE_STRIPE_WEBHOOK_SECRET` verifies the
  `checkout.session.completed` webhook.
- Sample data (`data.sql`) MUST be fake and used only for local runs. Only Stripe test keys are
  used outside production.
- User-facing messages MUST match `docs/REQUIREMENTS.md` word for word.
- Operations follow REL-2 (daily backup, restore tested before launch) and REL-3 (written rollback
  plan per release: previous git tag + backup).

## Development Workflow and Quality Gates

- `docs/REQUIREMENTS.md` is the source of truth for what to build. Read it before any change.
- Plan first. When a plan is requested, no files are edited until the plan is approved.
- One feature (F1-F8) per change.
- Spec Kit specs live in `specs/`. Specs, plans, tasks and code MUST stay consistent with this
  constitution, `CLAUDE.md` and `docs/REQUIREMENTS.md`.
- Every `/speckit-plan` MUST pass the Constitution Check against Principles I-VI. Any deviation
  MUST be recorded with a written reason in the plan's Complexity Tracking table and approved by
  the product owner.
- Gate to call a feature done: all tests from Principle II exist, `mvnw verify` passes, and the
  real summary line is reported.
- Each change is explained in plain language: what changed, where, and how to check it.

## Governance

- This constitution governs how FreshBite is built and overrides other practices. Product
  behaviour comes from `docs/REQUIREMENTS.md`; `CLAUDE.md` holds day-to-day working rules. If
  these three documents conflict, work stops and the conflict goes to the product owner; the
  documents are then updated together so they agree again.
- Amendments are made with `/speckit-constitution` in their own change, with a written reason,
  a Sync Impact Report, the product owner's approval, and updates to any affected specs, plans or
  `CLAUDE.md`.
- Versioning follows semantic versioning: MAJOR for removing or redefining a principle, MINOR for
  a new principle or section or materially expanded guidance, PATCH for clarifications and
  wording.
- Compliance: every plan runs the Constitution Check, and every review checks the change against
  Principles I-VI and the "Never break" list in `CLAUDE.md`. Any added complexity or new library
  needs a written reason (SEC-8).

**Version**: 1.1.0 | **Ratified**: 2026-12-16 | **Last Amended**: 2026-12-18

> Amended for the course: login-only ordering. Placing an order needs a logged-in customer, and
> customers see only their own orders through unguessable links plus a server-side ownership
> check (docs/REQUIREMENTS.md F3, F7).
