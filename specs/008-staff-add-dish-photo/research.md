# Research: Staff Add New Dishes and Upload Dish Photos

**Feature**: [spec.md](spec.md) · **Plan**: [plan.md](plan.md) · **Date**: 2026-12-29

Every decision below keeps the fixed stack: **no new library** (SEC-8). Image work uses the JDK's
own `javax.imageio`. Storage decision (R1-R3) revised on 2026-12-29 at the owner's request: photos
are files on a Railway volume, and the database is not changed.

---

## R1. Photos are files in a photo folder on a Railway volume (no database change)

- **Decision** (product owner, 2026-12-29, replacing clarification Q3):
  - Each uploaded photo is **one file** in a photo folder, named after the dish id: `{id}.jpg`.
    For example, dish 31 → `31.jpg`.
  - The folder comes from a new environment variable, `FRESHBITE_PHOTO_DIR`.
  - On Railway the folder is on a **volume** attached to FreshBite-AI, because the app's own disk
    is wiped on every deploy.
  - The file holds the finished JPEG only (R5): at most 150 KB, with no metadata. The original
    upload is never kept.
  - **Nothing is stored in the database**: no table, no column, no path. The file name comes from
    the dish id, so nothing needs storing.
- **Rationale**: the owner wants no database upgrade on Railway. A path column would itself need
  an `ALTER TABLE`, so the name is worked out from the id instead.
- **What this costs** (accepted by the owner):
  - Photos have **their own backup** (the volume's), separate from the MySQL backup. Back up and
    restore the two together. The runbook says so.
  - With a volume, Railway runs one copy of the site, and a deploy may have a short pause while
    the volume moves to the new copy (runbook, marked to check in Railway's docs).
- **Alternatives rejected**:
  - MySQL `dish_photo` table (the earlier plan): the owner chose no database upgrade.
  - A path column on `menu_item`: still a database upgrade.
  - The app's own disk: photos lost on every deploy.
  - Object storage (S3 and similar): a new service and library (SEC-8).

## R2. The photo folder: where it is, and how files are written safely

- **Setting**: `freshbite.photos.dir=${FRESHBITE_PHOTO_DIR:}`.
  - **`staging` or `prod` profile with it empty**: the site **refuses to start**, with a message
    that names `FRESHBITE_PHOTO_DIR`, like the staff password (FR-016). Photos are never written to
    a disk that a deploy wipes.
  - **Local runs with it empty**: a **new temporary folder for each run**, deleted when the site
    stops. The H2 database also starts empty on every run, with the same dish ids. A folder that
    outlived the database would show yesterday's upload on today's dish with the same id.
  - **Set locally** (e.g. with the `mysql` profile): that folder is used, so photos stay between
    runs, like the MySQL data.
  - **Tests**: each test class gets a `@TempDir` through `@DynamicPropertySource`.
  - The folder is created at start-up if missing. If it can't be created or written, start-up fails
    with a clear message.
- **Writing a photo**:
  1. Write to `{id}.jpg.tmp` in the same folder.
  2. Then `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)`. Visitors never see half a file, and a
     replace swaps old for new in one step (FR-013).
- **Removing**: `Files.deleteIfExists("{id}.jpg")`.
- **Path safety**:
  - The file name is built only from the dish id, a `long` checked by the controllers, so the
    upload's name is never used (FR-017) and no `../` can reach outside the folder.
  - Files other than `{digits}.jpg` in the folder are ignored.
- **Left-over files** (FR-016): restoring an older database can make MySQL hand out an id again
  that has a photo file from later. So when a dish is **added**, any `{newId}.jpg` that already
  exists is deleted (or replaced by the new photo) inside the same step.

## R3. One dish name only once, ignoring capital letters, even for two forms at the same moment

- **Decision**:
  - `AdminMenuService.add` holds one in-app lock (`ReentrantLock`) while it checks the name and
    inserts the dish. The check is a query on `lower(trim(name))` against every dish, hidden ones
    included.
  - Two forms arriving at once are served one after the other. The second one sees the first
    dish and gets "A dish with this name already exists."
  - **No database change.**
- **Why this is enough**: a Railway service with a volume runs as **one** copy (R1). There is one
  staff account, and adds are rare, so the lock costs nothing.
- **Limit (written in the plan)**: if the site were ever run as several copies, the lock would not
  cover the race. That would need a database unique key (the earlier R3 design) and a database
  upgrade.
- **Alternatives rejected**:
  - The generated `name_key` column with a unique constraint: a database upgrade, against the
    owner's choice.
  - Relying on MySQL's case-insensitive collation: that also needs a unique index (`ALTER TABLE`),
    and H2 doesn't behave the same.

## R4. Reading the upload safely (types, size, real picture, memory)

- **Decision**:
  - **Type, by content**: the first bytes must be the JPEG signature (`FF D8 FF`) or the PNG
    signature (`89 50 4E 47 0D 0A 1A 0A`). The file name and the browser's Content-Type are
    ignored (FR-010, FR-017).
  - **Size**: at most 10 MB = 10,485,760 bytes, checked in `DishPhotoProcessor`.
  - **Dimensions**: read from the image header **before** decoding. Width and height must each be
    1 to 16,384 px. Anything else, or a file that can't be decoded (corrupt, CMYK JPEG, a fake),
    gets "Choose a JPG or PNG photo."
  - **Memory**: decode with `ImageReadParam.setSourceSubsampling`, choosing the largest step that
    keeps the short side at least 800 px. An 8000×6000 photo is decoded at about 1143×857, about
    4 MB of memory instead of about 190 MB. The Railway container's memory is safe even with
    several uploads at once.
- **Alternatives rejected**:
  - Trusting the extension or Content-Type: a renamed file would get through.
  - Decoding at full size: a 48-megapixel phone photo needs about 190 MB.
  - A library such as TwelveMonkeys or Thumbnailator: SEC-8, and not needed for JPEG and PNG.
- **Known limit**: CMYK JPEGs (some print or design exports, never phone photos) are refused with
  the same message. WebP and HEIC are out of scope (spec Assumptions).

## R5. The photo customers get: right way up, centre square, ≤ 150 KB, no hidden details

- **Decision**: `DishPhotoProcessor` runs these steps in order:
  1. Read the EXIF **orientation** (tag `0x0112`) with a small parser for the JPEG APP1 segment
     (about 60 lines, no library), and rotate or flip so the photo is the right way up. ImageIO
     ignores EXIF.
  2. Keep the **centre square**: side = the shorter side; offset = half the difference
     (clarification Q2).
  3. Scale down to **800×800**, or keep the original size if the square is smaller (never
     enlarged). Large photos are halved in steps for a clean result.
  4. Paint PNG transparency onto **white**, since JPEG has no transparency.
  5. Encode a **new JPEG** at quality 0.85. While it is over 153,600 bytes, lower the quality by
     0.05, down to 0.50. If it is still too big, scale to 90% and try again. The size limit is
     always met.
- **Hidden details**: the new JPEG is written from pixels only, with no metadata copied, so the
  location, date and camera details are gone (FR-012).
  `DishPhotoProcessorTest` checks that the output has no `Exif` APP1 segment and no GPS bytes,
  starting from a test photo that has them.
- **Output is always JPEG** (`{id}.jpg`), also for PNG uploads. Whether the upload was JPG or PNG
  is not kept.
- **Alternatives rejected**: keeping the original file (hidden details, size), and storing PNG
  output (too large for photos).

## R6. Upload size limits before the controller (friendly in every case)

The CSRF filter reads `_csrf` from the multipart body, so Tomcat reads the upload **before** any
controller or service runs.

- **Decision**:
  - `spring.servlet.multipart.max-file-size=20MB` and `max-request-size=21MB`: a hard cap for the
    whole site.
  - The **10 MB** rule is checked in the service, so a 10–20 MB file gets the normal message
    "The photo must be 10 MB or smaller." under the field.
  - A new `UploadSizeFilter` runs **before** Spring Security. It answers a multipart request whose
    `Content-Length` is over 21 MB with **413**. A new friendly error page `error/413.html` shows
    the same F5 message and a "Back to Dishes" link. Without the filter, the CSRF check would fail
    and show the 403 page.
  - `server.tomcat.max-swallow-size=25MB` lets Tomcat read and discard the rest of such a request,
    so the browser shows the page rather than "connection reset".
- **Changed while building (T048, 2026-12-31)**: `max-file-size` is now **21MB**, the same as
  `max-request-size`. With 20MB, a file of 20-21 MB failed when the form was first read, before
  the 10 MB message could be shown (`UploadLimitTest`). The filter also marks a 413 request as an
  upload-size error, so the error page does not try to read the upload again and is drawn in full.
- **With JavaScript on**, `admin.js` checks `file.size` before sending. A file over 10 MB shows the
  message at once and is never uploaded.
- **Known limit**: with JavaScript off, a file over about 25 MB may still end in the browser's own
  "connection reset" (Tomcat stops reading). This is written in quickstart.md. Phone photos are
  far smaller.
- **Alternatives rejected**:
  - An unlimited multipart size: anyone could make the server store huge uploads, because the CSRF
    filter reads the body before login is checked.
  - Putting `_csrf` in the URL: the token would end up in logs.

## R7. The CSRF token and multipart forms

- **Decision**: keep the token in the form body (`_csrf`), as on every other form.
  - Spring Boot gives `DispatcherServlet` a multipart configuration, so Tomcat parses multipart
    bodies when the CSRF filter calls `getParameter`.
  - With JavaScript on, `postForm` already sends `new FormData(form)`, token included.
- **Check**: `AdminDishAddPageTest` and `AdminDishPhotoPageTest` send real multipart requests with
  `_csrf` in the body. They are refused with 403 without it (SEC-3).

## R8. Pages, routes and redirects

The routes are listed in full in [contracts/admin-dish-routes.md](contracts/admin-dish-routes.md).

- **Add a dish** has its own page, `GET /admin/dishes/new`, opened by an "Add a dish" button at the
  top of Dishes.
  - A separate page works the same with or without JavaScript. It also keeps the long Dishes list
    light.
  - `POST /admin/dishes/new` (multipart) on success → **303** to `/admin/dishes`, with a flash
    message "[name] added." at the top (`role="status"`). The redirect has no `#anchor`.
  - On errors, the form is drawn again with messages, typed values and focus (FR-019), as
    `AdminDishController.save` does today.
- **Photo on a dish row**: each card on Dishes gets a small square photo (or its fallback), a file
  field "Photo" and an "Upload photo" button. "Remove photo" appears only when there is an
  uploaded photo.
  - JavaScript on: `fetch`, and only that card is redrawn, with "Photo saved." in its message box.
  - JavaScript off: 303 back to `/admin/dishes`, with the flash message.
- **Remove photo** follows the existing **cancel-order** pattern:
  - a `<dialog>` with "Remove the photo of [item]?" and "Yes" and "No" when JavaScript is on;
  - otherwise a question page `GET /admin/dishes/{id}/photo/remove` (like `admin/cancel.html`) whose
    "Yes" posts and "No" goes back.
- **Rationale**: reuse `postForm`, `showFieldErrors`, the dialog code and flash attributes, which
  the order pages already use.

## R9. Serving the photos, and finding the right photo for a page

- **Serving**:
  - `GET /dish-photos/{dishId}?v={version}` is public (permitAll in `siteChain`, GET only). It
    reads `{dishId}.jpg` from the photo folder and answers `image/jpeg`, with
    `X-Content-Type-Options: nosniff` (Spring Security default).
  - When `v` matches, it also sends `Cache-Control: public, max-age=31536000, immutable`;
    otherwise `no-cache`.
  - `version` is the file's **last-modified time** in epoch milliseconds, so every new upload gets
    a new address and no old cached photo is ever shown. `DishPhotoService` sets that time
    explicitly on every save to the later of now and the previous version + 1 ms, so two saves in
    the same millisecond can't share an address (found by `/speckit-analyze`).
  - There is no file, or the id is not a number: 404 with the friendly page.
- **Finding the photo** (no database query):
  - `DishPhotoService` keeps an in-memory **index** `dishId → version`. It is built at start-up
    by listing the folder once (only `{digits}.jpg`), and updated by the same service after every
    save and remove.
  - With one running copy (R1) and the service as the only writer, the index can't drift.
  - After restoring the volume from a backup, **restart** the site so the index is built again
    (runbook).
- **On every page**: `MenuService`, `CartService` and the staff Dishes page put a ready `photoUrl`
  into `MenuDishView`, `CartLineView` and `StaffDishView`. The order is uploaded (index) →
  sample (`DishPhotos.url(name)`, unchanged) → empty (the template shows the category
  placeholder, as today). The deciding happens in services, not templates (CLAUDE.md). There is no
  extra database or disk work per page (PERF-1).
- **Alternatives rejected**:
  - Spring static resources from a `file:` location: no versioned cache headers, and no friendly
    404.
  - Checking the disk for each dish on each page: 28+ file checks per menu request with 50
    shoppers.
  - An index without restart after a restore: it would point at old files.
- **Hidden dishes**: their photo address works too, because staff see them on Dishes. Photos
  show food, not personal data.

## R10. Adding a dish is all or nothing, with a file involved

- **Order of work** for "Add a dish" with a photo:
  1. Check every field, and process the photo (CPU work) **outside** the transaction.
  2. In one transaction, holding the name lock (R3): check the name, then insert the dish to get
     its id.
  3. Still inside the transaction: write `{id}.tmp`, then move it to `{id}.jpg`, replacing any
     left-over file (R2).
  4. Commit.
- **On failure**:
  - If the file write fails, the transaction rolls back, so there is no dish.
  - If the commit fails after the file was written, an `afterCompletion` (rolled back) hook deletes
    `{id}.jpg`, so there is no orphan file.
  - "Nothing half-saved" (FR-019) holds both ways.
- **Upload or remove on an existing dish**:
  - Check the dish exists. For one dish at a time, the same in-app lock is used.
  - Write the temp file, then move it, or delete the file.
  - Update the index **after** the file operation succeeds.
- **Logs** follow the existing pattern and hold numbers only (PRI-3, FR-017):
  - `Dish {id} added by staff`
  - `Photo of dish {id} saved by staff ({bytes} bytes)`
  - `Photo of dish {id} removed by staff`
  - `Photo folder not writable`, at start-up or on a failed write, with the folder path but no
    file content

  Never the uploaded file's name, its content or the dish name.

## R11. Railway: a volume instead of a database upgrade, and the runbook

- **No database change**: `schema.sql`, `data.sql` and every entity stay as they are, so there is
  nothing to run in the MySQL Database tab.
- **Railway setup (once)**, in `docs/DEPLOY-RAILWAY.md`, each step marked
  **[CHECK IN RAILWAY DOCS]**:
  1. FreshBite-AI → attach a **volume** with mount path `/data`.
  2. Add the variable `FRESHBITE_PHOTO_DIR=/data/photos`.
  3. Apply and deploy. The log shows the photo folder in use.
- **Runbook additions**:
  - **Backups**: the volume's Backups (the FreshBite-AI service), **at the same time** as
    MySQL → Backups. Restore both from the same time, then restart FreshBite-AI (R9).
  - **Notes**: the short pause on deploys with a volume, and a single copy only.
  - **Troubleshooting**:
    - `FRESHBITE_PHOTO_DIR must be set in the staging and prod profiles`.
    - "Photo folder not writable". If the volume is owned by another user than the app, the Railway
      docs describe `RAILWAY_RUN_UID=0` **[CHECK IN RAILWAY DOCS]**.
- **Order of release**: create the volume and the variable **before** deploying 008. Otherwise
  the `staging` profile refuses to start, and Railway keeps the previous version running, which is
  safe.

## R12. Look and feel

- **Add form**: a single column with labels above the inputs (48 px). Category and Portion are
  `<select>`s with an empty first option "Choose…", so "Choose a category." can happen with
  JavaScript off. "Show on the menu" is a checkbox, ticked.
- **Photo field**: a file input with `accept="image/jpeg,image/png"` and no `capture`, so phones
  offer both the camera and the gallery. A square preview box (`object-fit: cover`), the same size
  as the card thumbnail, shows exactly the centre square (Q2). Browsers already turn photos the
  right way up when showing them.
- **Look**: tokens only, no inline styles, reduced motion respected (UI-1, UI-3, UI-9, UI-10).
  - At 375 px the form is one column and the photo box is at most 160 px.
  - At 1280 px the form is at most 640 px wide.
- **Screenshots** (UI-12) go in `docs/screenshots/`, at 375 and 1280 px:
  - `admin-dish-new`, `admin-dish-new-errors`, `admin-dishes-photos`
  - `admin-photo-remove-dialog`, `nojs-admin-photo-remove`
  - `menu-uploaded-photo`, `error-413`

## R13. Corrections made to the spec during planning

- **The checkout page shows no dish photos today.** The spec said the photo appears "at checkout".
  It now says menu card (and search results) and cart line (C-2, User Story 2, FR-015).
- **The cart line's small photo has `alt=""`** today, because the dish name is printed next to it.
  FR-015 now keeps that (decorative in the cart, the dish name on the menu card) instead of asking
  for the name on both.
