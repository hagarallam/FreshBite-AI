# Implementation Plan: Staff Add New Dishes and Upload Dish Photos

**Branch**: `008-staff-add-dish-photo` (spec directory name; no git branch created yet, work is on
`main`; create the branch before any code) | **Date**: 2026-12-29 (storage revised the same day)
| **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/008-staff-add-dish-photo/spec.md`, with
`docs/REQUIREMENTS.md` updated on 2026-12-29 (F1, F5, UI-11, section 7; changes C-1 to C-4
approved). Clarifications of 2026-12-29: 10 MB, centre crop, and **photos as files on a Railway
volume with no database change** (this replaces the earlier "same database backup" answer).

## Summary

Staff can add a new dish from the staff Dishes page, and upload, replace or remove the photo of any
dish. This is one feature, **F5** (staff admin), whose photos are shown on F1 (menu) and F2
(cart), as 007 was F2 shown on F1. **The database is not changed**: no table, column or upgrade.

- **Add a dish**: a page `/admin/dishes/new` with a plain multipart form. It works with or without
  JavaScript.
  - `AdminMenuService.add` checks every field with the exact F5 messages.
  - Duplicate names, ignoring capitals and hidden dishes included, are refused. An in-app lock
    makes two forms at the same moment run one after the other, which is enough with one running
    copy of the site ([R3](research.md#r3-one-dish-name-only-once-ignoring-capital-letters-even-for-two-forms-at-the-same-moment)).
- **Photos without a new library**: `DishPhotoProcessor` (JDK `javax.imageio`) does all the work
  ([R4](research.md#r4-reading-the-upload-safely-types-size-real-picture-memory),
  [R5](research.md#r5-the-photo-customers-get-right-way-up-centre-square--150-kb-no-hidden-details)):
  - it checks the type by its first bytes, and the size (10 MB) and dimensions;
  - it decodes with subsampling, so memory stays small;
  - it applies the EXIF orientation, keeps the **centre square**, and scales to ≤ 800 px;
  - it writes a **new JPEG ≤ 150 KB**, with no metadata.
- **Stored as files**: `{dishId}.jpg` in the photo folder `FRESHBITE_PHOTO_DIR`, which is on a
  Railway **volume** ([R1](research.md#r1-photos-are-files-in-a-photo-folder-on-a-railway-volume-no-database-change),
  [R2](research.md#r2-the-photo-folder-where-it-is-and-how-files-are-written-safely)).
  - Files are written to a temp name and then moved into place, so visitors never see half a file.
  - A left-over file is replaced or deleted when a new dish gets its id.
  - `staging` and `prod` refuse to start without the folder. Local runs use a new temporary folder
    each run.
- **Serving and finding photos**:
  - Photos are served publicly at `GET /dish-photos/{id}?v={version}`, with a year-long cache.
    The version is the file's time.
  - An in-memory index (built at start-up, updated on each save or remove) gives each menu card,
    cart line and staff card a `photoUrl`. The order is uploaded → sample → category placeholder,
    with no database or disk work per page
    ([R9](research.md#r9-serving-the-photos-and-finding-the-right-photo-for-a-page)).
- **On the Dishes list**: each card gets its photo, an "Upload photo" form and "Remove photo".
  - With JavaScript: `fetch`, with only that card redrawn, and a confirmation dialog for removal.
  - Without JavaScript: page loads and a question page, the same pattern as cancel-order
    ([R8](research.md#r8-pages-routes-and-redirects)).
- **Friendly limits**: the service gives the 10 MB message for 10–20 MB files. A filter before
  Spring Security answers anything over 21 MB with a friendly 413 page. The script refuses big
  files before uploading
  ([R6](research.md#r6-upload-size-limits-before-the-controller-friendly-in-every-case)).
- **Railway**: no SQL to run. Attach a volume at `/data`, set `FRESHBITE_PHOTO_DIR=/data/photos`,
  and back up the volume together with MySQL. `docs/DEPLOY-RAILWAY.md` gets these steps
  ([R11](research.md#r11-railway-a-volume-instead-of-a-database-upgrade-and-the-runbook)).

## Technical Context

**Language/Version**: Java 21 (`--release 21`), plain JavaScript (ES2017, no modules), hand-written
CSS.

**Primary Dependencies**:
- Spring Boot 4 starters already in `pom.xml` (`webmvc`, `thymeleaf`, `data-jpa`, `security`,
  `actuator`, test starters).
- JDK `javax.imageio` and `java.nio.file`.
- **No new library**, back end or front end (SEC-8).

**Storage**:
- MySQL and H2: **unchanged** (no table, column, `schema.sql` or `data.sql` change).
- Photos: JPEG files in the photo folder (`freshbite.photos.dir` = `FRESHBITE_PHOTO_DIR`): a Railway
  volume in staging and production, a temporary folder per run locally, `@TempDir` in tests
  ([data-model.md](data-model.md)).

**Testing**:
- JUnit 5, Spring Boot tests, MockMvc with `multipart()`, and `RANDOM_PORT` with the JDK
  `HttpClient` for the size limits. Every test has a plain-language `@DisplayName`.
- Test images are **made in the test** (`BufferedImage` → ImageIO), including a JPEG with a
  hand-built EXIF segment (orientation and GPS). No binary test files are committed.
- The photo folder is a JUnit `@TempDir` per test class.
- `admin.js` is checked as text, like `CartScriptTest`.
- Visual checks, the Railway volume and the backup are done by hand ([quickstart.md](quickstart.md)).

**Target Platform**: server-rendered web site on Railway (Linux container with a volume) and
locally; current evergreen browsers on phones (375 px) and desktops (1280 px).

**Project Type**: web application (single Spring Boot project, Thymeleaf pages, static JS/CSS).

**Performance Goals**:
- PERF-1: the menu still loads in under 2 s with 50 shoppers. The photo index is in memory;
  photos are ≤ 150 KB and cached for a year by version.
- One upload is processed in under 3 s for an 8000×6000 photo, measured in `DishPhotoProcessorTest`
  as a guard and not as a strict benchmark.

**Constraints**:
- Memory per upload stays small (subsampled decode, R4).
- **One running copy** of the site (a Railway service with a volume), which R3 and R9 rely on.
- Works with JavaScript off.
- Tokens only, no inline styles.
- 44 px buttons and 48 px inputs; no sideways scrolling at 375 px.
- Reduced motion respected.
- No `#anchor` redirects.

**Scale/Scope**:
- About 30–200 dishes, so at most about 30 MB of photos on the volume.
- One staff account.
- Four new staff routes and one public image route.
- Two new templates and a 413 error page.
- One new environment variable.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Result |
|---|---|---|
| I. Security and Privacy | Every input is checked on the server: name, description, category, portion, price, stock, visible and the photo by its **content** (SEC-6) | ✅ |
| I | Every new `/admin/...` route is in `staffChain` (ADMIN). The only new public route is `GET /dish-photos/*`, listed explicitly; everything else stays denied by default | ✅ |
| I | CSRF stays on for the multipart forms (token in the body, R7). The webhook stays the only exception | ✅ |
| I | No secrets: `FRESHBITE_PHOTO_DIR` is a folder path, not a secret, and comes from the environment (SEC-1). Error pages are friendly (new `error/413.html`). Logs hold dish ids and byte counts only, never file names, content or dish names (FR-017, PRI-3) | ✅ |
| I | File names are built only from the numeric dish id, so the upload's name can't reach outside the folder. No new personal data. Location, date and camera details are removed (FR-012, PRI-1) | ✅ |
| II. Tested Quality | Test classes for every story, rule, message, edge case and wrong input (see "Testing"), each with `@DisplayName`. `mvnw verify` is run and its real line reported | ✅ |
| III. Simplicity and Fixed Stack | No new library: image and file work use the JDK. No framework or build step. MySQL stays the only database; files are on a Railway volume, not a new service | ✅ |
| III | "Not included" (F1, F5) was changed by the product owner (C-1, C-2) before this plan. Deleting dishes and editing a dish's name or category stay out | ✅ |
| III | Business rules are in `AdminMenuService.add`, `DishPhotoService` and `DishPhotoProcessor`; controllers only map requests | ✅ |
| IV. Dubai, UAE Locale | Prices are AED with 2 decimals (R-1). No times shown. Every new page works at 375 px | ✅ |
| V. Order and Payment Integrity | Ordering is unchanged. A new dish uses the same locked stock and the R-5 copy. Adding a dish with a photo is all or nothing, with file clean-up on rollback (R10) | ✅ |
| VI. Experience and Look and Feel | UI-1 to UI-12 apply: tokens, labels above inputs, errors under fields, focus on the first wrong field. Photo upload and removal use `fetch` without reload or scroll, the same forms work without JavaScript, and there are no `#anchor` redirects | ✅ |
| Config and Data | The new `FRESHBITE_PHOTO_DIR` follows the `FRESHBITE_ADMIN_PASSWORD` pattern: `staging`/`prod` refuse to start if it is empty, and local runs get a safe default. `data.sql` is unchanged. REL-2 (daily backup, tested restore) now covers the volume too; this is in the runbook. The messages are word for word from F5 | ✅ |
| Workflow | One feature (F5), with its photos shown on F1 and F2. The plan comes first; work starts after approval | ✅ |

**Result**: PASS, with no deviations. **Re-check after Phase 1 design**: PASS. The design added:
- the `UploadSizeFilter`;
- the public photo route (listed, GET only);
- the start-up rule for the photo folder.

None changes a result above. The "one running copy" assumption is recorded under Constraints and
in R3; it isn't a constitution rule.

## Project Structure

### Documentation (this feature)

```text
specs/008-staff-add-dish-photo/
├── plan.md                         # This file
├── research.md                     # Phase 0: decisions R1–R13 (R1–R3, R9–R11 revised: files on a volume)
├── data-model.md                   # Phase 1: no DB change; photo folder, file rules, index, views
├── quickstart.md                   # Phase 1: end-to-end checks, incl. photo folder, restart and backup
├── contracts/
│   └── admin-dish-routes.md        # Phase 1: routes, forms, JSON, exact words
├── checklists/requirements.md      # spec quality checklist (16/16)
└── tasks.md                        # Phase 2 (/speckit-tasks; not created here)
```

### Source Code (repository root)

```text
src/main/java/com/freshbite/
├── photo/                                   # NEW package: everything about dish photos
│   ├── PhotoFolder.java                     # resolves FRESHBITE_PHOTO_DIR / temp folder; staging+prod guard; write-check at start
│   ├── DishPhotoProcessor.java              # type/size/dimension checks, orientation, centre square, ≤150 KB JPEG
│   ├── ExifOrientation.java                 # reads tag 0x0112 from the JPEG APP1 segment
│   ├── PhotoCheck.java                      # result: Accepted(ProcessedPhoto) | Refused(message)
│   ├── DishPhotoService.java                # save (tmp + atomic move) / remove / clear left-over; in-memory index
│   └── DishPhotoController.java             # GET /dish-photos/{id}?v= (public)
├── admin/
│   ├── AdminMenuService.java                # + add(NewDishForm, photo) under the name lock; dishesByCategory fills photoUrl
│   ├── NewDishForm.java                     # NEW: typed values + errors for the add form
│   ├── NewDishController.java               # NEW: GET/POST /admin/dishes/new
│   ├── AdminDishPhotoController.java        # NEW: upload, remove question, remove (fetch + plain)
│   └── StaffDishView.java                   # + photoUrl, hasUploadedPhoto, photoError
├── menu/
│   ├── MenuItemRepository.java              # + existsSameName query on lower(trim(name)), hidden dishes included (query only, no new column)
│   ├── DishPhotos.java                      # + resolve(id, name, index)
│   ├── MenuService.java / MenuDishView.java # + photoUrl
├── cart/CartService.java / CartLineView.java # + photoUrl
├── config/
│   ├── SecurityConfig.java                  # + permitAll GET /dish-photos/*
│   └── UploadSizeFilter.java                # NEW: multipart over 21 MB → 413 before Spring Security
└── common/UserMessages.java                 # + the 10 new F5 messages and the remove question

src/main/resources/
├── application.properties                   # + freshbite.photos.dir=${FRESHBITE_PHOTO_DIR:}, multipart 20MB/21MB, tomcat max-swallow-size 25MB
├── templates/admin/dish-new.html            # NEW: add form
├── templates/admin/photo-remove.html        # NEW: JS-off question page
├── templates/admin/dishes.html, fragments.html   # + "Add a dish", flash box, photo block on each card, dialog
├── templates/error/413.html                 # NEW: "Photo too large"
├── templates/menu.html, cart.html           # use dish.photoUrl / line.photoUrl
├── static/js/admin.js                       # + preview, size check, photo upload by fetch, remove dialog
└── static/css/site.css                      # + photo block, preview box, add form (tokens only)

src/test/java/com/freshbite/ … (see Testing)
docs/DEPLOY-RAILWAY.md                       # volume + FRESHBITE_PHOTO_DIR step, backups of both, restart after restore, troubleshooting
docs/screenshots/                            # the 7 screenshot pairs from research R12
CLAUDE.md                                    # + FRESHBITE_PHOTO_DIR in "Environment variables" (needs the owner's OK, see "Before any code")
```

Not changed: `schema.sql`, `data.sql`, `MenuItem.java`, `MySqlSchemaFileTest`.

**Structure Decision**: the existing single Spring Boot project. Photo code gets its own package
`com.freshbite.photo`, because the menu, cart and staff pages all use it. Staff routes stay in
`com.freshbite.admin`, next to the existing Dishes controller.

## Testing

| Class (new unless marked) | Covers |
|---|---|
| `NewDishValidationTest` | Every FR-003/FR-004 rule and boundary: name 1/2/80/81 characters, spaces removed, duplicates (case, spaces, hidden dish); description 1/2/300/301; category and portion missing or unknown; price and stock reuse; several errors together, with first-error order; typed values kept |
| `AdminDishAddPageTest` | GET form (labels, ticked checkbox, `accept`). POST valid → 303 + flash "[name] added." and the dish in its category; hidden dish not on the menu; invalid → messages, `aria-invalid`, `autofocus`, values kept, nothing saved (no dish, no file); multipart with `_csrf` in the body works; without CSRF 403; visitor → login; customer → 403 |
| `NewDishConcurrencyTest` | Two adds with the same name (different capitals) at once → exactly one dish, the other gets "A dish with this name already exists." |
| `DishPhotoProcessorTest` | JPG and PNG accepted; fake, GIF, WebP and empty refused (by content, also with a misleading name or Content-Type); 10,485,760 bytes OK and 10,485,761 refused; 0×0 and 20000-px refused; centre square (portrait, landscape, panorama); never enlarged (300×300 stays 300); ≤ 153,600 bytes for a noisy 8000×6000 photo; orientations 3/6/8 the right way up; output has no EXIF or GPS bytes; PNG transparency becomes white; corrupt or CMYK refused without an exception |
| `DishPhotoServiceTest` | Upload writes `{id}.jpg`, with no `.tmp` left; a second upload replaces it (new version); remove deletes it; the index follows each change; the index is rebuilt from the folder at start-up, ignoring other files; a new dish whose id has a left-over file gets its own photo, or no photo, never the old one; a failed write saves no dish; a rolled-back add leaves no file; two uploads to one dish at once leave one complete file |
| `PhotoFolderTest` | `staging` and `prod` with an empty `FRESHBITE_PHOTO_DIR` → start-up fails, with a message naming it; local and empty → a new temporary folder that exists; a folder that can't be written → start-up fails with a clear message; the properties file holds no folder path |
| `AdminDishPhotoFetchTest` | fetch upload → 200 JSON with `photoUrl`, "Photo saved."; wrong file → 422 with the message; remove → 200 JSON "Photo removed." with the sample URL or `""`; unknown dish → 404 JSON; not staff → 401/403 |
| `AdminDishPhotoPageTest` | JS-off upload → 303 + flash; error → Dishes redrawn with the message under that card; remove question page text "Remove the photo of Koshari?"; POST Yes → 303 + flash; no photo → 303 without a message |
| `DishPhotoServeTest` | `GET /dish-photos/{id}?v=` → `image/jpeg`, immutable cache, nosniff, no login; other `v` → `no-cache`; no file or bad id (`../1`, `abc`) → 404 friendly; POST refused |
| `DishPhotoDisplayTest` | Menu card, search result, cart line and staff card show uploaded → sample → placeholder in that order; `alt` = name on the menu and `alt=""` in the cart |
| `UploadLimitTest` (`RANDOM_PORT`) | A 15 MB multipart with the token → the 10 MB message on the form; a 22 MB request → 413 friendly page with the message, not 403, with no stack trace |
| `AdminPhotoScriptTest` | `admin.js` text: the size check against 10485760 with the exact message, the preview with `URL.createObjectURL`, the dialog title built from the dish name, `X-Requested-With: fetch`, no `scrollIntoView` or `location.hash` |
| `AdminLoggingTest` (changed) | Adding a dish and uploading or removing a photo log ids only: no file name, dish name or bytes |
| `MenuLoadTest` (changed) | Still 50 parallel `GET /` under 2 s, with uploaded photos on some dishes |

## Before any code

1. Create the branch `008-staff-add-dish-photo` from `main`.
2. Commit the spec and the `docs/REQUIREMENTS.md` changes as `docs(008): …`, as for 006 and 007.
3. **CLAUDE.md** "Environment variables": add one line, after the product owner's OK:
   `FRESHBITE_PHOTO_DIR`: folder for uploaded dish photos (a Railway volume). Locally, if empty, a
   temporary folder per run. In staging/prod profiles, refuse to start if it is empty.

   The constitution needs no change: its "Configuration" list isn't complete
   (`FRESHBITE_DB_PASSWORD` isn't in it either), and no principle is touched.

## Complexity Tracking

No constitution violations to justify.
