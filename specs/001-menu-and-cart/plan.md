# Implementation Plan: Menu and Cart (F1, F2)

**Branch**: `001-menu-and-cart` (no git branch yet; work is on `master`) | **Date**: 2026-12-16 |
**Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/001-menu-and-cart/spec.md`

## Summary

Build the first two FreshBite features on a new Spring Boot 4 project. Anyone can see visible
dishes grouped by category with AED prices; sold-out dishes show "Sold out" with no Add button,
and hidden dishes are never shown (F1). Visitors keep a cart in their session that holds only
dish ids and quantities. They can add, change and remove lines and see totals that the server
always calculates from stored prices (F2). All rules live in `MenuService` and `CartService` and
use the exact messages from `docs/REQUIREMENTS.md`. Pages are server-rendered Thymeleaf styled
with design tokens (UI-1 to UI-12); cart actions run in the background with plain JavaScript
(fetch + CSRF token, JSON answers) and fall back to redirect-after-POST without JavaScript. Because this is
the first feature, it also creates the project skeleton: build, security, error pages, layout,
and H2/MySQL configuration.

## Technical Context

**Language/Version**: Java 21

**Primary Dependencies**: Spring Boot 4.x (latest GA at scaffold time; research R1):
`spring-boot-starter-webmvc`, `-thymeleaf`, `-data-jpa`, `-security`; test starters
`-webmvc-test`, `-data-jpa-test`, `-security-test`. Stripe is not needed until F4.

**Storage**: H2 in memory (default profile, local runs and tests); MySQL 8.4 in the `mysql`
profile (`mysql-connector-j`, password from `FRESHBITE_DB_PASSWORD`). Cart in `HttpSession`.

**Testing**: JUnit 5 + Mockito + AssertJ (from the test starters), MockMvc, `@DataJpaTest`, one
`RANDOM_PORT` load check with the JDK `HttpClient`. Build gate: `mvnw verify`.

**Target Platform**: Linux or Windows server with JDK 21 or newer (local: JDK 22), embedded Tomcat; mobile-first browsers.

**Project Type**: server-rendered web application (single Maven module).

**Performance Goals**: menu in under 2 s with 50 shoppers at once (PERF-1, SC-001).

**Constraints**: no JavaScript framework; no library outside the fixed stack; 375 px wide with no
sideways scrolling; tap targets ≥ 44 px; session timeout 30 min.

**Scale/Scope**: about 10-50 dishes, 4 categories, 3 pages (menu, cart, errors), 5 routes.

**Local JDK**: `C:\Program Files\Java\jdk-22` (22.0.1) via `JAVA_HOME`; the compiler targets
Java 21 with `--release 21` (research R2). The `PATH` default is JDK 11, which is too old (see
[quickstart.md](quickstart.md#prerequisites)).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Pre | Post |
|---|---|---|---|
| **I. Security and Privacy** | Every input is checked in `CartService` (R5). Prices and totals come only from `menu_item` (FR-011). Quantities are checked against 1-20 and stock. Deny by default plus explicit public routes (R9). CSRF on (R9). Error pages without technical details (R10). No secrets in config: the MySQL password is `${FRESHBITE_DB_PASSWORD}`. No personal data, orders, passwords or card data in this feature. Order links, ownership checks and ADMIN apply from F3/F5/F7. | ✅ | ✅ |
| **II. Tested Quality** | [Test plan](#test-plan) covers every acceptance scenario, rule, edge case and wrong input, each with an `@DisplayName`. Done = `mvnw verify` passes and the real summary line is reported. | ✅ | ✅ |
| **III. Simplicity, fixed stack** | Only stack starters plus the H2 and MySQL drivers. No validation starter, migration tool, browser-test tool or JavaScript framework; plain JavaScript in `static/js/cart.js` only (R1, R7, R11, R12). Rules only in `*Service`; controllers only translate HTTP. Nothing outside F1/F2. | ✅ | ✅ |
| **IV. Dubai locale** | `BigDecimal` scale 2, `#,##0.00 AED` with fixed English symbols (R6). Mobile-first CSS, labels on every input, keyboard use (contract). No times or mobile numbers in this feature (R-2/R-7 not touched). | ✅ | ✅ |
| **V. Order and payment integrity** | Not touched: adding to the cart reserves no stock (FR-018); locking happens at order time (F3). | ✅ N/A | ✅ N/A |
| **Workflow** | Spec and plan are kept in `specs/001-menu-and-cart/`. Exact messages are listed in [data-model.md](data-model.md#exact-messages-used-by-this-feature). Delivery is split into F1 then F2 (see [Delivery order](#delivery-order)) to keep CLAUDE.md's one feature per change. | ✅ | ✅ |

**Result**: one deviation, recorded in [Complexity Tracking](#complexity-tracking) and waiting
for product-owner approval.

**Screen text not in `docs/REQUIREMENTS.md` (confirmed 2026-12-16)**: the error pages, the Add
button label, and the header text ("Cart: 3 items · 160.00 AED", empty cart
"Cart: 0 items · 0.00 AED"). The wording is in [contracts/ui-routes.md](contracts/ui-routes.md).

## Project Structure

### Documentation (this feature)

```text
specs/001-menu-and-cart/
├── spec.md
├── plan.md              # this file
├── research.md          # Phase 0: decisions R1-R13
├── data-model.md        # Phase 1: menu_item, Cart, view objects, messages, sample data
├── quickstart.md        # Phase 1: how to build, run and check by hand
├── contracts/
│   └── ui-routes.md     # Phase 1: routes, parameters, redirects, messages, error pages
├── checklists/
│   └── requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
pom.xml                              # Boot 4 parent, Java 21, stack starters only
mvnw, mvnw.cmd, .mvn/wrapper/        # Maven wrapper
src/main/java/com/freshbite/
├── FreshBiteApplication.java
├── config/
│   └── SecurityConfig.java          # public routes, deny by default, CSRF on
├── common/
│   ├── AedFormat.java               # BigDecimal → "1,300.00 AED"
│   ├── UserMessages.java            # exact messages from REQUIREMENTS.md
│   └── DishNotFoundException.java   # → 404
├── menu/
│   ├── Category.java                # enum, fixed order + display name
│   ├── MenuItem.java                # @Entity menu_item
│   ├── MenuItemRepository.java
│   ├── MenuService.java             # visible dishes, grouping, sold out, empty menu
│   ├── MenuView.java, MenuSection.java, MenuDishView.java
│   └── MenuController.java          # GET /
└── cart/
    ├── Cart.java                    # session object: dish id → quantity
    ├── CartService.java             # every F2 rule, FR-013 order, FR-023 line status
    ├── CartResult.java
    ├── CartView.java, CartLineView.java, LineStatus.java
    ├── CartController.java          # GET /cart, POST /cart/add|update|remove
    └── CartSummaryAdvice.java       # header count + total on every page
src/main/resources/
├── application.properties           # H2 default, session 30m, error settings, open-in-view off
├── application-mysql.properties     # MySQL URL/user, ${FRESHBITE_DB_PASSWORD}, ddl validate
├── data.sql                         # fake sample dishes, embedded H2 only
├── db/mysql/schema.sql              # menu_item table for MySQL (applied by hand)
├── templates/
│   ├── layout.html                  # head (viewport), header with cart summary
│   ├── menu.html
│   ├── cart.html
│   ├── error.html
│   └── error/403.html, 404.html, 500.html
└── static/css/site.css              # mobile-first, 44 px targets, no framework
src/test/java/com/freshbite/
├── common/AedFormatTest.java
├── menu/MenuServiceTest.java
├── menu/MenuItemRepositoryTest.java
├── menu/MenuPageTest.java           # MockMvc
├── menu/SampleDataTest.java         # default profile: data.sql has a sold-out and a hidden dish
├── menu/MenuLoadTest.java           # 50 parallel requests < 2 s
├── cart/CartServiceTest.java
├── cart/CartPageTest.java           # MockMvc: flows, messages, CSRF, session isolation
├── web/ErrorPageTest.java           # 403/404/500 without technical details
└── web/AccessibilityMarkupTest.java # viewport meta, a label for every input
src/test/resources/application-test.properties   # spring.sql.init.mode=never
```

**Structure Decision**: one Maven module, packaged by feature (`menu`, `cart`) with shared
`common` and `config`. Later features add sibling packages (`order`, `payment`, `admin`,
`account`, `report`) without moving these.

## Delivery order

CLAUDE.md asks for one feature per change, so this plan ships as two changes from one spec:

1. **Change 1 (F1 + skeleton)**: project skeleton (pom, wrapper, config, security, layout, error
   pages, `AedFormat`, `UserMessages`), `menu` package, `data.sql`, MySQL schema file, F1 tests.
   No cart yet: the menu has no Add buttons and the header has no cart summary.
2. **Change 2 (F2)**: `cart` package, cart page, Add forms on the menu, header summary with real
   values, F2 tests.

Each change ends with `mvnw verify` and its real summary line.

## Test plan

Every test has a plain-language `@DisplayName`. ✱ = exact message asserted.

| Area | Test class | Cases |
|---|---|---|
| Money | `AedFormatTest` | 65 → `65.00 AED`; 1300 → `1,300.00 AED`; 10000 → `10,000.00 AED`; 0.01 → `0.01 AED`; 0 → `0.00 AED`; same output whatever the JVM default locale |
| Menu rules | `MenuServiceTest` | categories in fixed order; empty category left out; names A to Z; hidden dish never included (stock 0 and > 0); stock 0 → sold out; ✱ no visible dish → empty menu; current price used |
| Repository | `MenuItemRepositoryTest` | returns only active dishes ordered by name; price `65.00` round trip keeps scale 2 |
| Menu page | `MenuPageTest` | open without login; Koshari `65.00 AED`; Hawawshi ✱`Sold out`; hidden dish name absent; ✱ empty-menu text; price change shown on reload |
| Cart rules | `CartServiceTest` | add 1 / add again sums; ✱ 21st add `Choose 1 to 20.`; ✱ stock 5 with 5 in cart `Sorry, only 5 left.`; ✱ hidden / sold out `Sorry, Hawawshi is not available right now.`; set 1 and 20 accepted; ✱ set `0`, `21`, `-1`, `999`, `99999999999`, `2.5`, `1e2`, `abc`, `""`, `+` → `Choose 1 to 20.`; `" 5 "` accepted; set = stock accepted, stock+1 ✱ refused; 21 with 5 left → `Choose 1 to 20.` (order); unknown id → `DishNotFoundException`; update/remove for a dish not in the cart → no change; cart unchanged after **every** refusal; totals 2×65 + 1×30 = `160.00 AED`; price change → new total; FR-023 hidden line marked and excluded; FR-023 stock-drop line marked, excluded, then counted after fixing; item count excludes marked lines |
| Cart page | `CartPageTest` | Add form on every available dish and none on sold-out dishes; add redirects to `/` with no flash; background requests answer JSON (`BackgroundRequests`, 10 tests); refused add shows ✱ message beside the dish; update/remove redirects; ✱ `Your cart is empty.` with menu link; header shows `3 items · 160.00 AED`; `price`/`total`/`quantity` parameters on add ignored; ✱ edited quantity 999 refused; POST without CSRF → 403 and cart unchanged; two sessions have separate carts; non-numeric `dishId` → 404 |
| Errors | `ErrorPageTest` | running server (`RANDOM_PORT`): 403 (no CSRF token), 404 and a forced 500 show friendly headings and contain no `Exception`, `at com.`, `SQL` or `Whitelabel`; viewport meta on each |
| Markup | `AccessibilityMarkupTest` | viewport meta on menu and cart; every quantity input has a matching `<label for>`; Add buttons have an accessible name; no `tabindex` above 0, native controls only; site.css: buttons and inputs `min-height` ≥ 44 px, no width above 375 px |
| Sample data | `SampleDataTest` | default profile loads `data.sql`: at least one dish with stock 0 and one hidden dish |
| Load | `MenuLoadTest` | 50 parallel `GET /` all answer 200 in under 2 s |
| Config | `CartPageTest` | session timeout is 30 minutes |

Automated (T047): viewport tag, labels, accessible names, controls the keyboard can reach,
buttons and inputs at least 44 px tall in the CSS, no fixed width above 375 px. Manual only
(quickstart step 3): how the pages really look in a browser at 375 px. See Complexity Tracking.

## Complexity Tracking

| Violation | Why needed | Simpler alternative rejected because |
|---|---|---|
| How the pages really look at 375 px and keyboard use in a real browser are checked by hand (quickstart step 3, T051), not by an automated test (Principle II) | Automating real rendering needs a browser-test library; SEC-8 and Principle III don't allow one without a written reason and approval | T047 checks every rule that can be read from the HTML and CSS; a browser library for two pages costs more upkeep than it saves. **Needs product-owner approval.** |
