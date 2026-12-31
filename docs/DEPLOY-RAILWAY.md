# Put FreshBite on Railway: step by step

One Railway project, one environment, two boxes:

```
Railway project
└── environment "production"
    ├── MySQL         (the database, with its storage "mysql-volume")
    └── FreshBite-AI  (the website, built from the GitHub branch main,
                       with its own storage at /data for the dish photos)
```

You already have both boxes. Do the steps below **in order**. Each step says where to click, what
to do, and what you should see.

> **Already running FreshBite, and now deploying the "add dishes and photos" version (feature
> 008)?** Do **Step 6b** first, *before* that version reaches `main`. Without it, the new version
> refuses to start; Railway then keeps the old version online, so nothing breaks, but the update
> doesn't arrive. The database needs no change for 008.

> **[CHECK IN RAILWAY DOCS]** next to a step means Railway may have renamed a button since this was
> written. If what you see doesn't match, open the link next to the mark and follow it.

Commands are for the Windows Command Prompt (cmd).

---

## Step 1. Put the latest code on `main`

Railway builds the website from the `main` branch on GitHub. `main` must contain the Railway
changes (they let the site use Railway's port, database and health check).

1. Open a Command Prompt in the project folder and run:

   ```cmd
   mvnw verify
   ```

   You should see `BUILD SUCCESS` at the end. If not, stop and fix the code first.

2. Send the changes to GitHub and merge them into `main`:

   ```cmd
   git add -A
   git commit -m "Ready for Railway: PORT, database variables, health check, deploy runbook"
   git push
   ```

3. On GitHub, open a **pull request** from your branch (`ui-polish`) into `main`, check it, and
   **merge** it.

---

## Step 2. Tell Railway to build from `main`

1. In Railway, click the **FreshBite-AI** box.
2. Open the **Settings** tab and find **Source** (the GitHub repo and branch).
3. The branch must be **`main`**. Change it if it isn't.

**[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/github-autodeploys>

---

## Step 3. Check the MySQL version

1. Click the **MySQL** box, then open the **Database** tab.
2. In the box that says `SELECT * FROM table_name`, type the line below and run it (press Enter or
   the run button):

   ```sql
   SELECT VERSION();
   ```

3. Write the number down. FreshBite is tested on MySQL **8.4**. A number starting with `8.` is fine.
   If it starts with `9.`, carry on, but tell the team if Step 8 or 10 fails.

**[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/database-view>

---

## Step 4. Create the 4 tables

Still in **MySQL → Database**. Paste each block below into the SQL box **one at a time, in this
order**, and run it. The order matters, because later tables point to earlier ones.

They are the same statements as `src/main/resources/db/mysql/schema.sql`.

**4a. Dishes**

```sql
CREATE TABLE IF NOT EXISTS menu_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    name        VARCHAR(80)   NOT NULL,
    description VARCHAR(300)  NOT NULL,
    category    VARCHAR(20)   NOT NULL,
    price       DECIMAL(7, 2) NOT NULL,
    stock       INT           NOT NULL,
    active      BOOLEAN       NOT NULL,
    portion     VARCHAR(10)   NOT NULL DEFAULT 'PLATE',
    PRIMARY KEY (id),
    INDEX idx_menu_item_active (active),
    CONSTRAINT chk_menu_item_category CHECK (category IN ('MAINS', 'SANDWICHES', 'DESSERTS', 'DRINKS')),
    CONSTRAINT chk_menu_item_price CHECK (price >= 0.01 AND price <= 10000.00),
    CONSTRAINT chk_menu_item_stock CHECK (stock BETWEEN 0 AND 10000),
    CONSTRAINT chk_menu_item_portion CHECK (portion IN ('PLATE', 'SANDWICH', 'PIECE', 'GLASS', 'BOWL'))
);
```

**4b. Customers**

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

**4c. Orders**

```sql
CREATE TABLE IF NOT EXISTS customer_order (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    public_id         CHAR(36)      NOT NULL,
    order_number      VARCHAR(12)   NULL,
    customer_id       BIGINT        NULL,
    customer_name     VARCHAR(80)   NOT NULL,
    mobile            VARCHAR(13)   NOT NULL,
    address           VARCHAR(300)  NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    payment_method    VARCHAR(10)   NOT NULL,
    paid              BOOLEAN       NOT NULL DEFAULT FALSE,
    stripe_session_id VARCHAR(255)  NULL,
    total             DECIMAL(9, 2) NOT NULL,
    created_at        DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_order_public_id UNIQUE (public_id),
    CONSTRAINT uq_order_number UNIQUE (order_number),
    CONSTRAINT uq_order_session UNIQUE (stripe_session_id),
    CONSTRAINT ck_order_status CHECK (status IN ('AWAITING_PAYMENT', 'NEW', 'PREPARING',
                                                 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED')),
    CONSTRAINT ck_order_payment CHECK (payment_method IN ('CASH', 'CARD')),
    CONSTRAINT ck_order_total CHECK (total >= 0),
    INDEX ix_order_status_created (status, created_at),
    CONSTRAINT fk_order_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
    INDEX ix_order_customer (customer_id, created_at, id),
    INDEX ix_order_created (created_at, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
```

**4d. Order lines**

```sql
CREATE TABLE IF NOT EXISTS order_line (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    order_id     BIGINT        NOT NULL,
    menu_item_id BIGINT        NOT NULL,
    item_name    VARCHAR(80)   NOT NULL,
    unit_price   DECIMAL(7, 2) NOT NULL,
    quantity     INT           NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_line_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT fk_line_item FOREIGN KEY (menu_item_id) REFERENCES menu_item (id),
    CONSTRAINT ck_line_qty CHECK (quantity BETWEEN 1 AND 20),
    CONSTRAINT ck_line_price CHECK (unit_price > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
```

**You should see:** the "You have no tables" message is gone, and the Database tab lists
`customer`, `customer_order`, `menu_item` and `order_line`. If a block shows an error, read it,
fix the paste (usually a missing first or last line), and run that block again. Running a block
twice does no harm.

---

## Step 5. Add the dishes

**From the "add dishes and photos" version (008) on**, staff add dishes on the website: **Dishes →
Add a dish**, with an optional photo. Then you can skip this step and add the menu there.

With an older version, staff can change a dish's price and stock and hide or show it, but they
**can't add new dishes** on the website. Then the menu goes in with SQL, here.

Still in **MySQL → Database**, run this to add three **test** dishes for trying the site:

```sql
INSERT INTO menu_item (name, description, category, price, stock, active, portion) VALUES
('Koshari', 'Rice, lentils and pasta with spicy tomato sauce and crispy onions.', 'MAINS', 65.00, 30, TRUE, 'PLATE'),
('Taameya Sandwich', 'Fava-bean falafel in bread with salad and tahini.', 'SANDWICHES', 15.00, 40, TRUE, 'SANDWICH'),
('Karkadeh', 'Chilled hibiscus drink.', 'DRINKS', 12.00, 50, TRUE, 'GLASS');
```

**For the real menu**, use the same form, one line per dish:

- `category`: `MAINS`, `SANDWICHES`, `DESSERTS` or `DRINKS`
- `price`: 0.01 to 10000.00, in AED
- `stock`: 0 to 10000
- `active`: `TRUE` to show the dish, `FALSE` to hide it
- `portion`: `PLATE`, `SANDWICH`, `PIECE`, `GLASS` or `BOWL`
- A `'` inside a name is written twice: `'Sogo'' Sandwich'`

Have a second person check the list before you run it. Before real customers use the site, hide
the test dishes (staff page **Dishes**; see Step 10, row 4).

---

## Step 6. Give the website its settings (variables)

1. Click the **FreshBite-AI** box, then open the **Variables** tab.
2. Open the **Raw Editor** (it lets you paste many lines at once).
   **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/variables>
3. Paste these 5 lines **exactly as they are**, including the `${{ }}` parts, then save:

   ```
   SPRING_PROFILES_ACTIVE=mysql,staging
   FRESHBITE_DB_URL=jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}
   FRESHBITE_DB_USERNAME=${{MySQL.MYSQLUSER}}
   FRESHBITE_DB_PASSWORD=${{MySQL.MYSQLPASSWORD}}
   RAILPACK_JDK_VERSION=21
   ```

What these mean:

| Variable | What it does |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `mysql` uses the Railway database. `staging` requires the staff password and, while no Stripe key is set, sends card orders to the clearly labelled **practice** payment page (no real money). The optional step at the end switches to card payments. |
| `FRESHBITE_DB_URL`, `_USERNAME`, `_PASSWORD` | Railway fills these in from the **MySQL** box, so you never copy the database password by hand. `MySQL` must be the exact name of the database box. |
| `RAILPACK_JDK_VERSION` | Builds with Java 21. |

**[CHECK IN RAILWAY DOCS]** that the MySQL box provides `MYSQLHOST`, `MYSQLPORT`,
`MYSQLDATABASE`, `MYSQLUSER` and `MYSQLPASSWORD` (MySQL box → **Variables** tab):
<https://docs.railway.com/guides/mysql>

---

## Step 6b. Storage for dish photos (a volume)

Staff can upload a photo for each dish. The photos are files, so they need storage that survives a
new deploy: a Railway **volume** on the FreshBite-AI box. (Without one, every deploy would throw
the photos away.)

1. Click the **FreshBite-AI** box. Open its **⋮** menu (or right-click the box) and choose
   **Attach volume**.
   **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/volumes>
2. **Mount path**: type exactly

   ```
   /data
   ```

3. In **FreshBite-AI → Variables**, click **New Variable**:
   - Name: `FRESHBITE_PHOTO_DIR`
   - Value: `/data/photos`
4. Apply the changes (the banner, see Step 8 sub-step 3).

The site creates the `photos` folder itself. In the log you should see:

```
Photo folder: /data/photos
Photo index loaded: 0 photos
```

Good to know:
- **Only one copy** of FreshBite-AI may run (a volume belongs to one copy). Leave **Replicas** at 1.
  **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/volumes> (section on replicas)
- **A short pause on each deploy**: with a volume, Railway stops the old version before it starts
  the new one, so the site is unavailable for about a minute during a deploy. Deploy when the
  kitchen is quiet.

---

## Step 7. Set the staff password (a secret)

1. Choose a strong password: at least 16 characters, from a password manager. Letters and digits
   are safest. Never put it in a file, a chat or an email.
2. In **FreshBite-AI → Variables**, click **New Variable**:
   - Name: `FRESHBITE_ADMIN_PASSWORD`
   - Value: your password, **exactly**. No quotes around it, and **no space before or after it**.
     The site uses the value as it is, so a stray space becomes part of the password.
3. Save it.
4. **Seal** it later, *after* Step 10 row 3 shows the password works (the variable's **⋮** menu →
   **Seal**). Sealing doesn't change how the site uses the password; it only hides the value in
   Railway. Once sealed, nobody can read it back, so keep it in your password manager.
   **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/variables> (section "Sealed
   variables")

The site **refuses to start** without this password. That is on purpose.

To log in as staff later: the username is always **`admin`** (lower case), and the password is
this one. After **5 wrong tries** the staff login locks for **15 minutes** ("Too many attempts. Try
again in 15 minutes."). Wait, or restart FreshBite-AI to clear the lock.

---

## Step 8. Health check, web address, deploy

1. **Health check.** **FreshBite-AI → Settings**, find **Healthcheck Path**, and type:

   ```
   /actuator/health
   ```

   Railway then only switches visitors to a new version once it has started and can reach the
   database.
   **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/healthchecks>

2. **Web address.** **FreshBite-AI → Settings → Networking → Generate Domain**. You get an address
   such as `freshbite-ai-production.up.railway.app`.
   **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/public-networking>.
   If it asks for a **port**, open **Deployments → View logs**, find the line
   `Tomcat started on port NNNN`, and use that number.

3. **Deploy.** After you change variables, Railway may show a banner such as **"Apply changes"**
   or **"Deploy"** at the top of the canvas. Click it: until you do, the site keeps running with
   the old settings. If there is no banner: **FreshBite-AI → Deployments → Deploy** (or **Redeploy**).
   **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/variables>

4. **Watch it.** Open **FreshBite-AI → Deployments**. Look at the **top** deployment, the newest
   one, not just the green "Online" dot on the box. If the newest one **failed** or **crashed**,
   Railway keeps the **older** version online, with its old settings.

5. Open the newest deployment's logs (**View logs**). After 1 to 3 minutes you should see:

   ```
   The following 2 profiles are active: "mysql", "staging"
   Photo folder: /data/photos
   Card payments: practice payment page (no Stripe key set; no real money is taken)
   Tomcat started on port NNNN (http) …
   Started FreshBiteApplication in … seconds
   ```

   **Warning signs** that the site is *not* using your settings:

   | You see in the log | Meaning |
   |---|---|
   | `No active profile set, falling back to 1 default profile: "default"` | The variables from Step 6 aren't applied (sub-step 3), or this is an old deployment |
   | `FreshBite staff login for this run: admin / …` | The site made up its **own random** staff password, so yours can't work. Same cause as the row above |
   | `Communications link failure` or `Connection refused` | Most often: the code from **Step 1** isn't on `main` yet, and the old code only looks for a database on `localhost` |

   For any other error, see the "If something goes wrong" table at the end.

---

## Step 9. Card payments with Stripe (test mode)

You need a Stripe **test** key. In test mode no real money moves.

**9a. Find the right key in Stripe**

1. Log in to the Stripe dashboard and switch on **Test mode** (or open your **sandbox**). The
   switch is usually at the top right.
2. Go to **Developers → API keys**.
3. Under **Secret key**, click **Reveal test key** and copy it. It must start with **`sk_test_`**.
   (A restricted test key, `rk_test_`, works too.)
   - **Not** the *publishable* key `pk_test_…`: the site doesn't use it.
   - **Never** a key that starts with `sk_live_`: the site refuses to start with it.

**[CHECK IN STRIPE DOCS]** <https://docs.stripe.com/keys>

**9b. Give the key to Railway**

1. **FreshBite-AI → Variables → New Variable**
   - Name: `FRESHBITE_STRIPE_SECRET_KEY`
   - Value: the `sk_test_…` key, with no spaces before or after it.
2. Save, and **seal** it (**⋮ → Seal**).

**9c. Let Stripe tell the site "this order is paid" (webhook)**

When a customer pays, the site also asks Stripe itself whether the payment went through. The
webhook is a second, more reliable signal: it still arrives if the customer closes the browser
right after paying.

1. Stripe dashboard (still in test mode): **Developers → Webhooks → Add endpoint** (newer
   dashboards: **Add destination**, then choose **Webhook endpoint**).
2. Endpoint URL: `https://YOUR-ADDRESS/payment/webhook` (your address from Step 8; must be
   `https`).
3. Events: choose only **`checkout.session.completed`**.
4. Save. On the endpoint's page, find **Signing secret**, click **Reveal** and copy it. It starts
   with **`whsec_`**.
5. **FreshBite-AI → Variables → New Variable**
   - Name: `FRESHBITE_STRIPE_WEBHOOK_SECRET`
   - Value: the `whsec_…` secret
6. Save and **seal** it.

**[CHECK IN STRIPE DOCS]** <https://docs.stripe.com/webhooks>

**9d. Apply and check**

1. Click **Apply changes** / **Deploy** (Step 8, sub-step 3).
2. In the newest deployment's log, the line about card payments must now say:

   ```
   Card payments: Stripe Checkout (test mode)
   ```

   If it still says "practice payment page", the key isn't applied yet.

Leave `SPRING_PROFILES_ACTIVE` as `mysql,staging`: it accepts **only test keys**, so no real
money can be taken by mistake. Switching to live payments is a separate decision for the owner,
not part of this runbook.

---

## Step 10. Test the site (15 minutes)

Use **fake** names, mobiles and addresses. `YOUR-ADDRESS` is the address from Step 8.

| # | Do this | You should see |
|---|---|---|
| 1 | Open `https://YOUR-ADDRESS/actuator/health` | `"status":"UP"` |
| 2 | Open `https://YOUR-ADDRESS/` | The menu with your dishes, and a padlock (https) in the address bar |
| 3 | Open `https://YOUR-ADDRESS/admin/login`, user **`admin`**, your password from Step 7 | The staff order list |
| 4 | Staff → **Dishes**: change one stock number and save | "Saved", and the new stock on the menu |
| 5 | In another browser, or in private mode: **Sign up** as a customer, add 2 dishes, check out, pay **cash** | The order page with its order number |
| 6 | Staff: open that order and press the next step (NEW → PREPARING) | The new status, also on the customer's page after reload |
| 7 | Order again and choose **card** | Stripe's payment page (address starts with `https://checkout.stripe.com`), with the right total in AED |
| 8 | Pay with test card `4242 4242 4242 4242`, any future date (e.g. `12/34`), any 3 digits, any name | You come back to FreshBite at an address that starts with **`https://`**, and the order shows as **paid** |
| 9 | Stripe → **Developers → Webhooks** → your endpoint → recent deliveries | `checkout.session.completed` with answer **200** |
| 10 | Order again by card, but on Stripe's page use the declined test card `4000 0000 0000 0002` | Stripe says the card was declined; the order is **not** paid |
| 11 | Order again by card, and on Stripe's page click the **back** arrow instead of paying | You come back to FreshBite; the order is **not** paid |
| 12 | **FreshBite-AI → ⋮ → Restart**, then reload the site | The orders and the customer account are still there |
| 13 | Open the menu on a phone | Everything fits, with no sideways scrolling |
| 14 | Staff → **Dishes → Add a dish**: a fake dish, category, portion, price, stock, "Show on the menu" ticked, and a JPG photo | "[name] added." at the top of Dishes; the dish with its photo on the menu |
| 15 | Staff → **Dishes**: on another dish, choose a photo and press **Upload photo** | "Photo saved." and the new photo on the card and on the menu |
| 16 | Upload a different photo to the same dish | The new photo on the menu after a reload (not the old one) |
| 17 | Press **Remove photo**, then **Yes** | "Photo removed."; the sample photo or the plain category picture is back |
| 18 | **FreshBite-AI → ⋮ → Restart** (or redeploy), then reload the menu | The photos from rows 14 and 15 are still there |

All 18 rows pass: the site works. If any row fails, don't share the address yet. Undo (Step 11) or
fix the problem first.

---

## Step 11. Undo a bad version (roll back)

1. **FreshBite-AI → Deployments**.
2. Find the last version that worked (green), open its **⋮** menu and choose **Rollback**.
3. The old version is live again in about a minute.

**[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/deployments>

Then fix the code on GitHub, so the next push doesn't bring the problem back.

**A rollback does not undo database changes.** Before anything that changes the tables, make a
backup: **MySQL → Backups** tab → create a backup.
**[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/reference/backups>

**Rolling back the "add dishes and photos" version (008)**: just roll back as above. The database
needs nothing (008 didn't change any table), and dishes added with it stay on the menu. Leave the
volume and `FRESHBITE_PHOTO_DIR` in place: the older version ignores them, and the photos come back
when you deploy the newer version again.

### Backups: database and photos together

Dish photos are stored on the FreshBite-AI volume; everything else is in MySQL. Each photo file is
named after its dish's number, so the two must come from **the same moment**.

1. **Back up**: **MySQL → Backups** → create a backup, and straight after, **FreshBite-AI → Backups**
   (the volume) → create a backup. Or set both to the same automatic schedule.
   **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/reference/backups>
2. **Restore**: restore **both** from backups made at the same time, then **FreshBite-AI → ⋮ →
   Restart**. The site reads the photo folder again when it starts.

Restoring only one of the two can show a photo on the wrong dish or no photo at all. If that
happens, restore the other one from the same time, or upload the photo again.

---

## Step 12. Delete everything (only when you're sure)

Deleting also deletes the database: **every order and customer account is gone for good.**

1. If any data must be kept: **MySQL → Backups** and **FreshBite-AI → Backups** (the photos) first.
   A database backup holds customers' personal data, so keep it somewhere safe and private.
2. Railway: **project settings** (the gear icon on the left) → **Danger** → **Delete project**, and
   type the project name to confirm.
   **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/projects>
3. GitHub: your profile → **Settings → Applications** → **Railway** → remove access to this
   repository.

---

## Before real customers: one decision for the owner

Railway has no data centre in the UAE, so customers' names, mobiles and addresses are stored
abroad. **The owner must decide** whether that is acceptable under UAE data protection rules
before the site takes real orders.

---

## If something goes wrong

Find the words from the log (**FreshBite-AI → Deployments → View logs**) in the left column.

| The log says | What it means | What to do |
|---|---|---|
| `FRESHBITE_ADMIN_PASSWORD must be set` | No staff password | Step 7, then redeploy |
| `FRESHBITE_PHOTO_DIR must be set in the staging and prod profiles` | No photo storage setting | Step 6b, then redeploy |
| `Photo folder not writable` | The volume isn't attached at `/data`, or the site isn't allowed to write to it | Check the mount path `/data` (Step 6b). If it is right, add the variable `RAILWAY_RUN_UID=0` and redeploy **[CHECK IN RAILWAY DOCS]** <https://docs.railway.com/guides/volumes> |
| Staff see "Something went wrong" when uploading a photo | The volume is full or was detached | **FreshBite-AI → volume**: check its size and that it is attached; then try again |
| `Could not resolve placeholder 'FRESHBITE_DB_PASSWORD'` | The database variables are missing | Step 6 |
| `Schema-validation: missing table` | The tables weren't created | Step 4 |
| `Communications link failure` or `UnknownHostException` | The site can't reach the database | Check that the database box is called exactly `MySQL` (otherwise change `MySQL` in the 3 variables to its name) |
| `Public Key Retrieval is not allowed` | MySQL wants a secure connection | Add `?sslMode=REQUIRED` to the end of `FRESHBITE_DB_URL` |
| `Permission denied` on `./mvnw` | The code from Step 1 isn't on `main` | Step 1 |
| `must be a Stripe test key` | A live key (`sk_live_`) | Use the `sk_test_` key (Step 9a) |
| Health check failed | The site didn't start in time, or can't reach the database | Read the log above it; usually one of the rows above |
| The menu is empty | No dishes | Step 5 |
| Staff login says "Wrong username or password." | (1) The username isn't `admin`. (2) The site isn't using your password: check the warning signs in Step 8, sub-step 5. (3) A space or quotes in the value in Railway | Type `admin`; fix Step 1 / Step 8; re-enter the value in Step 7 and apply |
| Staff login says "Too many attempts. Try again in 15 minutes." | 5 wrong tries in a row | Wait 15 minutes, or restart FreshBite-AI |
| `Stripe could not open a payment` | The Stripe key is wrong, mistyped or deleted | Copy the `sk_test_` key again (Step 9a) |
| Webhook deliveries in Stripe show 404 | `FRESHBITE_STRIPE_WEBHOOK_SECRET` isn't set or not applied | Step 9c, then apply |
| Webhook deliveries in Stripe show 400 | The signing secret doesn't belong to this endpoint | Copy the `whsec_` from **this** endpoint again (Step 9c) |
| After a card payment, the address starts with `http://` | Railway's proxy isn't trusted by the app | Tell the team (setting `server.tomcat.remoteip.internal-proxies`) |

---

## Notes for the team (what the code does for Railway)

- No Dockerfile: Railway's builder (Railpack) builds the app from `pom.xml` with `./mvnw`. It does
  **not** run the tests, so always run `mvnw verify` before you merge into `main`.
- **Port**: `server.port=${PORT:8080}`, so the site uses Railway's port, or 8080 locally.
- **Database**: the `mysql` profile reads `FRESHBITE_DB_URL` and `FRESHBITE_DB_USERNAME`, with
  local defaults, and `FRESHBITE_DB_PASSWORD`.
- **Health check**: `GET /actuator/health` (from `spring-boot-starter-actuator`, approved
  2026-12-24 under SEC-8) is the only open actuator address. It shows no details.
- **HTTPS**: `server.forward-headers-strategy=native`, so the Stripe return links use https behind
  Railway's proxy.
- `mvnw` is executable in git (`100755`).
- **Dish photos (feature 008)**: files `{dishId}.jpg` in `FRESHBITE_PHOTO_DIR`; the `staging` and
  `prod` profiles refuse to start without it. Uploads are capped at 21 MB per request; a bigger
  one gets the "Photo too large" page. Photos are served at `/dish-photos/{id}?v=…`, cached for a
  year by version. No table changed.
- `docs/ENVIRONMENT.md` doesn't exist; Steps 6, 6b and 7 and the Stripe section list every variable.
