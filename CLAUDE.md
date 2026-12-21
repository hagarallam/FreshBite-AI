# CLAUDE.md: FreshBite

## What this is
FreshBite is the ordering website for a small Egyptian-food kitchen in Dubai, UAE (features F1-F8).
The requirements are in `docs/REQUIREMENTS.md`: read them first. They win over anything you assume.

## Stack
- Java 21, Spring Boot 4, Maven (use the wrapper `mvnw`), Thymeleaf, Spring Data JPA, Spring Security.
- MySQL 8.4 in the `mysql` profile; H2 for local runs and tests (default).
- Stripe Java library with Stripe Checkout, currency `aed`; amounts in fils (AED x 100).
- Front end: hand-written CSS with design tokens, plain JavaScript in `static/js/` (no framework,
  no build step, no CDN). "No framework" never means a plain-looking page.
- Don't change the stack or add a library without asking and giving a written reason (SEC-8).

## How we work
- Plan first. Wait for my OK before editing when I ask for a plan.
- One feature (F1-F8) per change. Don't build anything that isn't in `docs/REQUIREMENTS.md`.
- Business rules live in `*Service` classes, not in controllers or templates.
- Use the exact user-facing messages from `docs/REQUIREMENTS.md`, word for word.
- Every feature ships with tests: happy path, every rule, every "When it goes wrong" line,
  edge cases and wrong input. Use a plain-language `@DisplayName` on each test.
- Before saying "done", run `mvnw verify` and report the real summary line
  (tests run, failures, errors). Never claim a test passed without running it.
- Never delete, skip or weaken a test to make the build pass. Fix the code instead.
- Explain each change in plain language: what changed, where, and how to check it.
- Spec Kit specs live in `specs/`; keep code consistent with them and with this file.

## Look and feel (docs/REQUIREMENTS.md, UI-1 to UI-15)
- Act as a senior product designer and front-end engineer: the goal is a premium, modern,
  beautiful site that fits the brand, not a plain page that only passes the rules.
- Design system first: propose palette, type scale, spacing, radius, shadows and motion in
  `docs/DESIGN.md` and wait for my OK; then use only those tokens (CSS variables, one place).
- Actions that change the page (add, quantity, remove) update in place: no reload, no scroll
  jump, clear feedback where the user clicked; forms still work with JavaScript off.
- Design every state (empty, loading, error, success, sold out); WCAG 2.2 AA.
- Clean front-end code: semantic HTML, reusable fragments, no inline styles or magic numbers.
- Before "done" on a page: check it at phone and desktop width (browser tool if you have one,
  otherwise tell me exactly what to look at) and save screenshots in `docs/screenshots/`.

## Commands (Windows Command Prompt, cmd)
- Build and test:   `mvnw verify`
- Run locally (H2): `mvnw spring-boot:run` then open http://localhost:8080
- Run with MySQL:   `set FRESHBITE_DB_PASSWORD=...` then
                    `mvnw spring-boot:run -Dspring-boot.run.profiles=mysql`
- One test class:   `mvnw test -Dtest=CartServiceTest`
- When you give me a command to run, write it for cmd (`set NAME=value`, no quotes around it).
  In your own Bash shell, use `./mvnw` instead of `mvnw`.

## Environment variables (never hard-code these)
- `FRESHBITE_ADMIN_PASSWORD`: staff password. Locally, if empty, generate a random one and print it
  once in the console. In staging/prod profiles, refuse to start if it is empty.
- `FRESHBITE_DB_PASSWORD`: MySQL password (`mysql` profile).
- `FRESHBITE_STRIPE_SECRET_KEY`: Stripe secret key, `sk_test_...` outside production. If empty,
  use the clearly labelled simulated payment page.
- `FRESHBITE_STRIPE_WEBHOOK_SECRET`: verifies the `checkout.session.completed` webhook.

## Locale
- Money in AED, `BigDecimal`, 2 decimals, shown as `65.00 AED` (R-1).
- UAE mobile: `05[0,2,4,5,6,8]` + 7 digits, or `+9715[0,2,4,5,6,8]` + 7 digits; trim spaces (R-2).
- Times shown in Asia/Dubai (R-7). English only.

## Never break
1. No secrets in code, config files or git. Only from environment variables (SEC-1).
2. Prices and totals always come from the database, never from the browser (R-1).
3. Every input is validated on the server, not only in the page (SEC-6).
4. Quantity per dish is 1-20 and never more than the stock left (F2).
5. Placing an order is one transaction: order + stock + empty cart, all or nothing (REL-1).
   Lock the stock row so only one customer gets the last portion.
6. Order prices and names are copied into `order_line` when the order is placed (R-5).
7. Placing an order needs a logged-in customer, checked on the server; name and mobile come from
   the account, never from the browser; staff can't order (F3).
8. Customers see only their own orders: the order link is a random UUID (plain ids and order
   numbers never open it, R-8), and "My orders" checks ownership on the server; otherwise
   "Order not found." with 404 (F3, F7, SEC-4).
9. Every `/admin` page needs the ADMIN role; anything not public is denied by default (F5).
10. Order status follows NEW -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED, or CANCELLED from any
    undelivered status; cancelling returns stock. Anything else is refused (R-3, R-4).
11. A card order is paid only after the server confirms `payment_status = "paid"` with Stripe.
    Never trust the return URL (F4, R-6).
12. Passwords only as bcrypt hashes; never logged or shown (SEC-2).
13. No card numbers anywhere: not shown, stored or logged. Card entry only on Stripe's page (SEC-5).
14. CSRF protection stays on for every form (SEC-3).
15. Error pages never show stack traces or SQL (SEC-7). Logs never hold passwords, card data or
    full addresses (PRI-3).
16. Reports and CSV exports contain no personal data: no names, mobiles, addresses or emails (F8).
17. Sample data (`data.sql`) is fake and for local runs only; use Stripe test keys only.
18. Every page works on a small phone with no sideways scrolling; every input has a label (USE-1, USE-3).
19. Every page follows UI-1 to UI-15 and the approved design system; animations respect reduced motion (UI-7).
