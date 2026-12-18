# Research: Menu and Cart (F1, F2)

**Date**: 2026-12-16 | **Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md)

Each decision lists what was chosen, why, and what else was considered. No NEEDS CLARIFICATION
items remain.

## R1. Spring Boot 4 version and starters

- **Decision**: Use the latest Spring Boot 4.x GA release offered by start.spring.io when the
  project is scaffolded (4.2.x at planning time; confirm then). Starters:
  `spring-boot-starter-webmvc`, `spring-boot-starter-thymeleaf`,
  `spring-boot-starter-data-jpa`, `spring-boot-starter-security`; runtime drivers `h2` and
  `mysql-connector-j`. Test starters: `spring-boot-starter-webmvc-test`,
  `spring-boot-starter-data-jpa-test`, `spring-boot-starter-security-test`.
- **Rationale**: the Boot 4.0 migration guide lists `spring-boot-starter-web` as deprecated in
  favour of `spring-boot-starter-webmvc`. It also says each technology now has its own test
  starter, and those starters bring in `spring-boot-starter-test`. All of these are parts of the
  fixed stack (constitution III), so no new library is added. Stripe is not added until F4.
- **Alternatives considered**: the deprecated `spring-boot-starter-web` (works, but will be
  removed in a later release); `spring-boot-starter-validation` (not needed: quantity parsing is
  a business rule in `CartService`, and using it would add a dependency outside the listed stack).
- **To verify at scaffold time**: the exact package names of `@AutoConfigureMockMvc` and
  `@DataJpaTest` in Boot 4. They moved to module-specific packages; the IDE import resolves
  them.

## R2. Java and Maven wrapper

- **Decision**: Java 21 (`<java.version>21</java.version>`), Maven wrapper (`mvnw`, `mvnw.cmd`,
  `.mvn/wrapper/`) generated with the project and committed.
- **Rationale**: CLAUDE.md requires the wrapper. Boot 4 needs Java 17 or later; Java 21 is the
  project's choice.
- **Local JDK (decided 2026-12-16)**: build and run with the JDK at `C:\Program Files\Java\jdk-22`
  (22.0.1), with `JAVA_HOME` set to it. The `PATH` default is JDK 11, which is too old. The code
  still targets Java 21: `java.version` 21 in the pom makes the compiler use `--release 21`, so
  no Java 22 language feature or API can slip in.
- **Risk**: JDK 22 is a short-term release that no longer gets updates. It is fine for local
  builds, but CI and production must use a supported JDK, 21 (LTS) or newer.

## R3. Where the cart lives

- **Decision**: a plain `Cart` object stored as an `HttpSession` attribute. It holds only an
  ordered map of dish id → quantity (FR-010) and is `Serializable`. Controllers fetch it from the
  session and pass it to `CartService`, which holds every rule.
- **Rationale**: the spec requires the cart to live in the visitor's session and hold only ids and
  quantities. Passing `Cart` as a parameter makes `CartService` a plain unit-testable class
  (constitution III: rules in `*Service`).
- **Alternatives considered**: a `@SessionScope` bean (hides the session behind a proxy and makes
  unit tests harder); storing the cart in the database (out of scope: no saving between devices).

## R4. Session lifetime (FR-008)

- **Decision**: `server.servlet.session.timeout=30m`. The session cookie stays HttpOnly with
  SameSite=Lax (Boot defaults; Secure is added with the production profile in a later feature).
- **Rationale**: the 30-minute rule comes from F6 and was confirmed in clarification Q3.

## R5. Validation order and quantity parsing (FR-013, FR-015)

- **Decision**: `CartService` checks in this order: (1) the dish exists, is visible and has
  stock > 0; (2) the resulting quantity is a whole number 1-20; (3) the resulting quantity is not
  above the stock. The raw quantity text is trimmed, must match `-?[0-9]+`, and is compared as text
  length first, so huge numbers such as `99999999999` never overflow. Anything else ("2.5", "1e2",
  "abc", "", "+") gives "Choose 1 to 20."
- **Add** always adds exactly 1; any quantity sent with an add request is ignored, so an edited
  add form cannot change the cart by more than 1. **Change quantity** sets an absolute value.
- **Change quantity or remove for a dish not in the cart**: no change, no message (same as remove;
  spec edge case).
- **Unknown or non-numeric dish id**: `DishNotFoundException` → HTTP 404 → the friendly "not
  found" page; cart unchanged.
- **Rationale**: the order matches the spec; ignoring the add quantity removes a tampering path
  instead of having to validate it.

## R6. Money and the AED format (FR-003, R-1)

- **Decision**: prices are `BigDecimal` with scale 2 (column `DECIMAL(7,2)`, max 10,000.00). Line
  total = price × quantity; cart total = sum of the line totals that are not marked. One helper,
  `AedFormat.format(BigDecimal)`, uses pattern `#,##0.00` with English symbols and `HALF_UP`
  rounding, then appends `" AED"`. View objects carry the formatted text, so templates do no
  money math.
- **Rationale**: a single formatter gives the same `1,300.00 AED` format everywhere (clarification
  Q1) and fixed symbols avoid a server-locale surprise (for example Arabic digits or a comma for
  decimals).
- **Alternatives considered**: Thymeleaf `#numbers.formatDecimal` in each template (format
  scattered in many places, harder to test); `double` (rounding errors, forbidden by CLAUDE.md).

## R7. Showing results: background requests, with redirect-after-POST as the fallback (FR-009, UI-7, UI-8)

- **Decision (revised 2026-12-18, constitution v1.1.0 Principle VI)**: `static/js/cart.js` sends
  each cart form in the background (`fetch`, `FormData` with the form's own CSRF token, header
  `X-Requested-With: fetch`). The controller answers JSON (`CartActionResponse`: ok, exact
  message, confirmation, header summary, the line, empty flag), 200 when accepted and 422 when
  refused. The page updates in place: no reload, no automatic scrolling, "Added ✓", toast.
  Without JavaScript the same form posts and redirects to `/` or `/cart` (Post/Redirect/Get, never
  an `#anchor`); a refusal is shown from a flash attribute in a `role="alert"` element.
- **Rationale**: the first version redirected to `/#dish-{id}` to "stay at the dish". That reloaded
  the page and jumped it on every Add, which feels broken (owner feedback). Rules stay in
  `CartService`, so both paths enforce exactly the same checks.
- **Alternatives considered**: keeping the anchor redirect (jumps the page); a JavaScript
  framework or htmx (a new library, not allowed by SEC-8).

## R8. Header summary (FR-012)

- **Decision**: a `@ControllerAdvice` adds a `cartSummary` model attribute (item count and total
  text) to every page. It is calculated by `CartService.view(cart)`, the same code as the cart
  page, so the header and the cart page always agree, including FR-023 marked lines.
- **Rationale**: one calculation, so the header and the cart page always show the same numbers.
  The cost is one small database read per page view, well inside PERF-1.

## R9. Security configuration (FR-019, constitution I)

- **Decision**: one `SecurityFilterChain`. It allows `GET /`, `GET /cart`,
  `POST /cart/add|update|remove`, static files (`/css/**`, `/images/**`, `/favicon.ico`) and
  `/error`, and denies everything else (`anyRequest().denyAll()`). CSRF stays on with the default
  session-based token store; Thymeleaf's `th:action` adds the hidden token to every form.
  Form login and HTTP Basic are not turned on in this feature.
- **Expired session**: when the session has timed out, the next form post has no valid token and
  is refused with 403. The 403 page explains in plain words that the page expired and links to the
  menu. The cart is already gone in this case (FR-008), so nothing is lost.
- **Rationale**: this denies anything not listed by default (CLAUDE.md rule 9), and later features
  add `/admin/**` (ADMIN) and the account pages.
- **Alternatives considered**: a cookie-based CSRF token store (survives session expiry, but it is
  a weaker pattern and gives nothing here because the cart expires anyway).
- **Note**: until F5 adds the staff login, Spring Boot may log a generated default-user password at
  start-up. No route uses it. F5 replaces it with the `FRESHBITE_ADMIN_PASSWORD` user.

## R10. Error pages (FR-020, SEC-7)

- **Decision**: Thymeleaf templates `error/403.html`, `error/404.html`, `error/500.html` and a
  fallback `error.html`. Settings: `server.error.whitelabel.enabled=false`,
  `server.error.include-stacktrace=never`, `include-message=never`, `include-exception=false`,
  `include-binding-errors=never`.
- **Wording**: the requirements give no text for these pages. The text (confirmed 2026-12-16) is
  in [contracts/ui-routes.md](contracts/ui-routes.md#error-pages).

## R11. Database, schema and sample data

- **Decision**:
  - Default profile (H2, in memory): Hibernate creates the schema (`ddl-auto=create-drop`),
    `spring.jpa.defer-datasource-initialization=true`, and `src/main/resources/data.sql` loads the
    fake sample dishes. `spring.sql.init.mode` keeps its default `embedded`, so `data.sql` runs
    **only** on an embedded database, never on MySQL.
  - `mysql` profile: URL `jdbc:mysql://localhost:3306/freshbite`, user `freshbite`, password
    `${FRESHBITE_DB_PASSWORD}`, `ddl-auto=validate`. The table is created once by hand from
    `src/main/resources/db/mysql/schema.sql` (see quickstart). No sample data is loaded
    automatically.
  - Tests use a `test` profile with `spring.sql.init.mode=never` and create their own dishes, so a
    change to the sample data never breaks a test. A separate test loads the default profile and
    checks that `data.sql` has at least one sold-out and one hidden dish.
- **Rationale**: no migration library (Flyway/Liquibase would be a new library, SEC-8). `validate`
  never changes a MySQL schema by itself, so nothing unexpected happens to that database.
- **Alternatives considered**: `ddl-auto=update` on MySQL (changes the database silently, with no
  review and no rollback); Flyway (better for production, but needs the product owner's OK; to be
  proposed before the first production release).
- `spring.jpa.open-in-view=false` so all database reads happen inside services.

## R12. Testing approach (constitution II)

- **Decision**:
  - Unit tests (JUnit 5, Mockito from the test starters): `AedFormatTest`, `MenuServiceTest`,
    `CartServiceTest`. They cover every rule, every message and the edge cases.
  - Repository test (`@DataJpaTest`, H2): visible-dish query, ordering, and the decimal round trip.
  - Web tests (`@SpringBootTest` + MockMvc, H2): page content, exact messages, redirects, CSRF
    refusal, 404/500 pages without technical details, session isolation, price parameters ignored,
    labels on inputs, viewport meta tag.
  - Load check: a `@SpringBootTest(webEnvironment = RANDOM_PORT)` test sends 50 parallel requests
    for the menu with the JDK `HttpClient` and checks that each returns in under 2 seconds (PERF-1).
    It uses no extra library.
  - Every test has a plain-language `@DisplayName`.
- **Not automated (manual check in quickstart)**: the 375 px layout without sideways scrolling and
  the 44 px tap targets. Browser-automation tools (Selenium, Playwright) would be new libraries.
  MockMvc tests do check the viewport tag and that every input has a label.

## R13. Menu ordering and grouping (FR-002, assumptions)

- **Decision**: `Category` is an enum in the order MAINS, SANDWICHES, DESSERTS, DRINKS with display
  names. The repository returns visible dishes ordered by name. `MenuService` groups them into an
  ordered map by category and leaves out empty categories. The menu is empty when there are no
  visible dishes at all.
- **Rationale**: the order is fixed in code and one query fetches all visible dishes.
