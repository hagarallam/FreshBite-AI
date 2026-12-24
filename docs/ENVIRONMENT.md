# FreshBite environment variables

Every setting that is secret or differs per environment comes from an environment variable
(SEC-1). This file lists all of them. **The examples are made up: never write a real password or key
in this file, in the chat or in git.** Type real values only into the provider's settings page
(Azure: the slot's *Environment variables*, ticked as *Deployment slot setting*; Railway: the
service's *Variables*, secrets sealed) or into your own terminal.

## Profiles

| Profile | Turned on with | Database | Used for |
|---|---|---|---|
| default | nothing set | H2 in memory, fake sample data (`data.sql`) | local runs and tests |
| `mysql` | `SPRING_PROFILES_ACTIVE=mysql` | local MySQL 8.4 (`localhost:3306/freshbite`), tables from `db/mysql/schema.sql` applied by hand | local runs against MySQL |
| `prod` | `SPRING_PROFILES_ACTIVE=prod` | MySQL 8.4 from `FRESHBITE_DB_*`, TLS required | staging and live on Azure App Service or Railway |

## Variables

| Name | Purpose | Example test value (made up) | Secret | Needed in which profile |
|---|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Chooses the profile (see above). | `prod` | no | **required** on the cloud (`prod`); not set locally (default profile) |
| `PORT` | Port the app listens on (`server.port=${PORT:8080}`). Railway and Azure App Service set it themselves; do not add it by hand. | `8080` | no | optional in every profile; 8080 when not set |
| `FRESHBITE_DB_URL` | JDBC address of the MySQL database. The `prod` profile adds `sslMode=REQUIRED` and refuses a URL that switches TLS off (`sslMode=DISABLED`, `useSSL=false`). | Azure: `jdbc:mysql://<server-name>.mysql.database.azure.com:3306/freshbite_staging` · Railway: `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}` | no | **required** in `prod`; not used elsewhere |
| `FRESHBITE_DB_USERNAME` | MySQL user. | Azure: `freshbiteadmin` · Railway: `${{MySQL.MYSQLUSER}}` | no | **required** in `prod`; not used elsewhere (`mysql` uses `freshbite`) |
| `FRESHBITE_DB_PASSWORD` | MySQL password. | `made-up-db-password-1` · Railway: `${{MySQL.MYSQLPASSWORD}}` | **yes** | **required** in `prod` and `mysql`; not used by the default profile |
| `FRESHBITE_ADMIN_PASSWORD` | Password of the one staff account (`admin`, `/admin`). Kept only as a bcrypt hash; at most 72 bytes. | `made-up-staff-password-1` | **yes** | **required** in `prod` (and `staging`); optional locally: if empty, a random one is printed once in the console |
| `FRESHBITE_STRIPE_SECRET_KEY` | Stripe secret key for card payments (Stripe Checkout). Outside `prod` it must be a test key (`sk_test_…` or `rk_test_…`). This course uses **test keys only**, in `prod` too. | `sk_test_…` (copy your own test key from the Stripe dashboard, test mode) | **yes** | **required** in `prod`: there is no practice payment page in production; optional locally: if empty, the clearly labelled practice payment page is used |
| `FRESHBITE_STRIPE_WEBHOOK_SECRET` | Signing secret that verifies Stripe's `checkout.session.completed` message at `POST /payment/webhook`, so an order is marked paid even if the customer never comes back to the site (docs/REQUIREMENTS.md F4). Get it in the Stripe dashboard, test mode: add a webhook endpoint `https://<your-site-address>/payment/webhook` for the event `checkout.session.completed`, then copy its signing secret. Check the steps in Stripe's current documentation. | `whsec_…` | **yes** | **required** in `prod`; optional locally: if empty, `/payment/webhook` answers 404 |
| `RAILPACK_JDK_VERSION` | Railway build only: the JDK Railpack builds with. Not read by the app. | `21` | no | optional, Railway only (Railpack uses 21 by default) |

## What the `prod` profile does

- **Refuses to start** if any of `FRESHBITE_DB_URL`, `FRESHBITE_DB_USERNAME`, `FRESHBITE_DB_PASSWORD`,
  `FRESHBITE_ADMIN_PASSWORD`, `FRESHBITE_STRIPE_SECRET_KEY`, `FRESHBITE_STRIPE_WEBHOOK_SECRET` is missing
  or empty. The log names every missing variable at once (names only, never values), for example:

  ```text
  APPLICATION FAILED TO START
  Description:
  The prod profile needs these environment variables, which are missing or empty: FRESHBITE_DB_PASSWORD, FRESHBITE_ADMIN_PASSWORD.
  ```
- Creates the tables on an empty database (`db/mysql/schema.sql`, only tables that do not exist yet),
  then checks them against the code. Adds the starting menu (`db/starting-menu.sql`) only when the menu
  is empty. Never loads the fake sample orders.
- `GET /actuator/health` is public and answers only `{"status":"UP"}` (HTTP 200) or
  `{"status":"DOWN"}` (HTTP 503, for example when the database cannot be reached). Every other
  `/actuator` address is closed. Use `/actuator/health` as the provider's health check path.
- Trusts the provider's forwarded headers (`X-Forwarded-Proto`, `-Host`, `-Port`), so links, redirects
  and the Stripe return address use the visitor's `https://` address; the session cookie is `Secure`
  and `HttpOnly`.
- Friendly error pages without technical details; no SQL statements or values in the logs.

## Build and run

- `mvnw package` (or `mvnw verify`) builds one executable jar: `target/freshbite.jar`.
- Run it: `java -jar target/freshbite.jar` (default profile, H2). The provider starts it the same way
  with `SPRING_PROFILES_ACTIVE=prod` and `PORT` set.
