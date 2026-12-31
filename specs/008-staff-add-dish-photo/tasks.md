---

description: "Task list for feature 008: staff add new dishes and upload dish photos"
---

# Tasks: Staff Add New Dishes and Upload Dish Photos

**Input**: Design documents from `specs/008-staff-add-dish-photo/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/admin-dish-routes.md](contracts/admin-dish-routes.md),
[quickstart.md](quickstart.md)

**Tests**: required. The constitution (Principle II) and CLAUDE.md ask for tests of the happy
path, every rule, every "When it goes wrong" line, edge cases and wrong input.
- Each test has a plain-language `@DisplayName`.
- Write each story's tests first and see them fail before writing the code. When a test passes on
  its first run because earlier work already covers it, write that down under "Baseline".
- Test images are made inside the tests (`BufferedImage` → ImageIO, plus hand-built EXIF bytes).
  No binary test files are committed.
- Existing tests are never deleted, skipped or weakened.

**Organization**: one feature (F5, with its photos shown on F1 and F2), one change, in story order.
- US1 adds a dish **without** a photo and needs no photo folder, so it can be checked on its own.
- US2 brings the photo folder, photo processing, serving and the photo controls, and adds the
  optional photo to the US1 form.
- US3 makes every refusal friendly, including the size limits before the controller.
- `admin.js`, `site.css`, `admin/dishes.html`, `admin/fragments.html` and `admin/dish-new.html` are
  changed by more than one story, so tasks on the same file are never marked [P] against each other.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (a different file, no dependency on an unfinished task)
- **[Story]**: the user story from spec.md (US1-US3)
- Paths are from the repository root. Main code is in `src/main/java/com/freshbite/`, resources in
  `src/main/resources/`, tests in `src/test/java/com/freshbite/`.
- Commands in your own Bash shell use `./mvnw` (with `JAVA_HOME` set to JDK 21 or newer, not
  Java 8); commands given to the user use `mvnw` for cmd.

---

## Phase 1: Setup (starting point)

**Purpose**: a known, green starting point, and `docs/REQUIREMENTS.md`, `CLAUDE.md` and the
constitution agreeing before any code. No feature code yet.

- [X] T001 Run `./mvnw verify` on `main` (`aed5dfe`, with the uncommitted 008 docs and `docs/REQUIREMENTS.md`). Write the real summary line under "Baseline" at the end of `specs/008-staff-add-dish-photo/tasks.md`
- [X] T002 Check that `docs/REQUIREMENTS.md` holds the approved C-1 to C-4 text, the folder-on-volume rule and the 12 messages of spec FR-020. Check F1 and F5 "Not included", the F5 "Add a dish" and "Dish photo" rules, UI-11 and the section 7 rows. Then ask the user whether to:
  - create the branch `008-staff-add-dish-photo` from `main`;
  - commit the 008 docs (spec, checklist, plan, research, data model, contract, quickstart, tasks) and `docs/REQUIREMENTS.md` as `docs(008): …` before any code.

  Do either only if the user asks
- [X] T003 Ask the user to OK one new line in the "Environment variables" section of `CLAUDE.md`. The wording is in plan.md "Before any code" step 3: `FRESHBITE_PHOTO_DIR`, the photo folder, a Railway volume; locally a temporary folder per run; staging/prod refuse to start if it is empty. Change `CLAUDE.md` only after the OK. The constitution needs no change (plan.md "Before any code")

---

## Phase 2: Foundational (messages every story needs)

**Purpose**: the exact F5 words, in one place, before any page uses them.

**⚠️ CRITICAL**: no user story work can begin until this phase is complete.

- [X] T004 Create `src/test/java/com/freshbite/common/UserMessagesTest.java`. It reads `docs/REQUIREMENTS.md` and checks that each new constant from T005 occurs in it word for word. For "[name] added." and "Remove the photo of [item]?", it checks the fixed part, with the placeholder in the REQUIREMENTS wording. Run it and see it fail
- [X] T005 Add the new constants to `src/main/java/com/freshbite/common/UserMessages.java`, word for word from spec FR-020:
  - the dish name, duplicate name, description, category and portion messages;
  - the photo type and photo size messages;
  - `dishAdded(name)`, "Photo saved.", "Photo removed.";
  - `removePhotoQuestion(item)`.

  Reuse the existing price and stock messages; don't copy them. Run `./mvnw test -Dtest=UserMessagesTest` until green

**Checkpoint**: nothing visible has changed; the words are ready.

---

## Phase 3: User Story 1: Add a new dish to the menu (Priority: P1) 🎯 MVP

**Goal**: staff open "Add a dish", fill in the form without a photo, and the dish is on the Dishes
list and the menu at once, with its category placeholder. It can be found, added to the cart and
ordered like any other dish.

**Independent Test**: [quickstart §3](quickstart.md#3-add-a-dish-user-story-1) steps 3.1-3.5 (no
photo).

### Tests for User Story 1 (write first, see them fail)

- [X] T006 [P] [US1] Create `src/test/java/com/freshbite/admin/NewDishValidationTest.java`. It covers `AdminMenuService.add` at service level, against `data-model.md` `MenuItem` Name, `MenuItem` Description, `MenuItem` Category, `MenuItem` Portion, `MenuItem` Price, `MenuItem` Stock and `MenuItem` Show on the menu (the form-field rules table). Cases:
  - **Name**:
    - 1, 2, 80 and 81 characters;
    - only spaces;
    - spaces before and after are removed before checking and saving;
    - characters counted as code points (an 80-character name with an emoji passes);
  - **Duplicate name**: refused when it matches an existing dish, ignoring capitals and spaces before and after ("` koshari `" when "Koshari" exists). Also refused when the matching dish is hidden ("Fatta");
  - **Description**: 1, 2, 300 and 301 characters;
  - **Category and portion**: missing, empty, an unknown value (`SOUPS`, `plate` in lower case), and each listed value accepted;
  - **Price and stock**: the existing rules are reused (`5.555`, `0`, `10000.01`, `-1`, `10001`, `abc`), with the existing messages;
  - **Show on the menu**: `on` means visible; missing or any other value means hidden;
  - **Several wrong fields**: every message is returned, the first error follows the form's field order, and the typed values are kept;
  - **Valid**: saved once with the stripped values, and the new id is returned;
  - **Invalid**: no row is added
- [X] T007 [P] [US1] Create `src/test/java/com/freshbite/admin/AdminDishAddPageTest.java` (MockMvc, staff session from `StaffFixtures`), following [contracts/admin-dish-routes.md "Add a dish"](contracts/admin-dish-routes.md#add-a-dish-admindishesnew):
  - **GET `/admin/dishes/new`**:
    - the exact labels, the field ids and `maxlength` values from the contract;
    - "Choose…" first in both selects;
    - "Show on the menu" is `checked`;
    - `enctype="multipart/form-data"` and `novalidate`;
    - "Add dish" and the "Cancel" link to `/admin/dishes`;
    - `Cache-Control: no-store`;
    - no `style="`.
  - **POST, valid** (`multipart()` with `_csrf` in the body):
    - 303 to `/admin/dishes`, with no `#`;
    - the next page shows "Hawawshi with Cheese added." in a `role="status"` box;
    - the dish is in Sandwiches, in name order.
  - **The new dish on the menu** (visible, stock 20):
    - `GET /` shows it with `38.50 AED`, "per sandwich", Add and the Sandwiches placeholder;
    - `GET /?q=cheese` finds it.
  - **Hidden or sold out**:
    - unticked: it is not on the menu or in search, and Dishes marks it hidden;
    - stock 0: "Sold out", with no Add button.
  - **Ordering it**: a cash order through the existing order fixtures copies its name and price into the order line (R-5).
  - **One wrong field** (name `K`): 200, the message under Name, and no dish added.
  - **Name `<b>Kofta</b>`**: saved and shown escaped on Dishes and the menu.
  - **Refused requests**, each adding no dish:
    - no CSRF token → 403;
    - visitor → staff login;
    - logged-in customer → 403
- [X] T008 [P] [US1] Create `src/test/java/com/freshbite/admin/NewDishConcurrencyTest.java`, following the pattern of `account/SignUpConcurrencyTest.java`. Two threads start at once with "Molokhia Special" and "molokhia special". Exactly one dish is added; the other gets "A dish with this name already exists." Repeat 20 times
- [X] T009 [P] [US1] Add tests to `src/test/java/com/freshbite/menu/MenuItemRepositoryTest.java` for the new same-name query: different capitals, spaces stored around a name added earlier with SQL, a hidden dish, and no match

### Implementation for User Story 1

- [X] T010 [US1] Add `existsSameName(String key)` to `src/main/java/com/freshbite/menu/MenuItemRepository.java`, a JPQL query on `lower(trim(m.name)) = :key` over every dish, hidden ones included. This uses `data-model.md` `MenuItem` Name (duplicate rule); the key is `strip().toLowerCase(Locale.ROOT)`. Add no column (plan.md). If `MenuItem` has no constructor for a new dish, add one in `src/main/java/com/freshbite/menu/MenuItem.java` with no column change
- [X] T011 [P] [US1] Create `src/main/java/com/freshbite/admin/NewDishForm.java` (`data-model.md` `NewDishForm`). It holds the typed text of each field, a field → message map in form order, and `firstError()`. It has no rules
- [X] T012 [US1] Add `add(NewDishForm)` to `src/main/java/com/freshbite/admin/AdminMenuService.java`, returning a small result type (added id and name, or the form with its errors). The method:
  - checks every rule of `data-model.md` `MenuItem` Name, `MenuItem` Description, `MenuItem` Category, `MenuItem` Portion, `MenuItem` Price, `MenuItem` Stock and `MenuItem` Show on the menu, reusing `parsePrice` and `parseStock`;
  - holds one `ReentrantLock` around the name check, the insert **and the commit**, for example with a `TransactionTemplate` run inside `lock()`/`unlock()` ([research R3](research.md#r3-one-dish-name-only-once-ignoring-capital-letters-even-for-two-forms-at-the-same-moment)). A lock released before the commit would let the second form miss the first dish;
  - logs `Dish {id} added by staff`, with no dish name ([research R10](research.md#r10-adding-a-dish-is-all-or-nothing-with-a-file-involved))
- [X] T013 [US1] Create `src/main/java/com/freshbite/admin/NewDishController.java`:
  - `GET /admin/dishes/new` shows the empty form, with "Show on the menu" ticked;
  - `POST /admin/dishes/new` (multipart) on success → `RedirectView` 303 to `/admin/dishes`, with the flash `UserMessages.dishAdded(name)`. On errors it draws the form again with the result;
  - it reads only the contract's parameters and puts no rules in the controller;
  - check that `staffChain` already covers both routes (ADMIN, CSRF)
- [X] T014 [US1] Create `src/main/resources/templates/admin/dish-new.html` from the contract:
  - every field except Photo, which comes in US2;
  - the staff layout, a single column, labels above the fields;
  - each error in `field__error` with `role="alert"`, plus `aria-invalid="true"` and `aria-describedby` on its field, and `autofocus` on the first wrong field;
  - the typed values kept;
  - "Add dish" with the busy text "Adding…", and the quiet "Cancel" link;
  - no inline styles; dish text printed with `th:text` only
- [X] T015 [US1] In `src/main/resources/templates/admin/dishes.html`, add the "Add a dish" button (a link to `/admin/dishes/new`) at the top, and a status box (`role="status"`) that shows the flash message. Follow the flash pattern the order pages already use
- [X] T016 [US1] In `src/main/resources/static/css/site.css` (tokens only, file kept LF):
  - the add form: one column, at most 640 px wide at 1280 px, 48 px inputs and selects, 44 px buttons;
  - the "Add a dish" button and the status box on Dishes;
  - no sideways scrolling at 375 px
- [X] T017 [US1] Run `./mvnw test -Dtest=NewDishValidationTest,AdminDishAddPageTest,NewDishConcurrencyTest,MenuItemRepositoryTest,AdminDishPageTest,AdminAccessTest,StaffPagesMarkupTest,LookAndFeelMarkupTest,DesignTokensTest,MenuPageTest` until green. Check [quickstart §3](quickstart.md#3-add-a-dish-user-story-1) steps 3.1-3.5 in the running site

**Checkpoint**: staff can add dishes without SQL. The site deploys without a photo folder at this
point.

---

## Phase 4: User Story 2: Upload, replace or remove a dish photo (Priority: P2)

**Goal**:
- staff add an optional photo when adding a dish, and upload, replace or remove the photo of any
  dish on Dishes;
- customers see the centre square, at most 800 px and 150 KB, the right way up, with no hidden
  details, on the menu, in search and in the cart;
- photos survive restarts and deploys;
- staging and prod refuse to start without the photo folder.

**Independent Test**: [quickstart §5](quickstart.md#5-photos-user-story-2) and
[§7](quickstart.md#7-photo-folder-restart-start-up-rule-backup) steps 1-3.

### Tests for User Story 2 (write first, see them fail)

- [X] T018 [P] [US2] Create the test helpers:
  - `src/test/java/com/freshbite/support/TestPhotos.java` makes:
    - JPEGs and PNGs of any size, including noisy ones that compress badly;
    - a JPEG with a hand-built EXIF APP1 segment (orientation 1/3/6/8, GPS tags, camera model);
    - a PNG with transparency;
    - a fake (text bytes), a GIF, a WebP header, an empty file;
    - a PNG header claiming 20000×20000 px.
  - `src/test/java/com/freshbite/support/PhotoFolderTestSupport.java` gives a `@TempDir` per test class through `@DynamicPropertySource` (`freshbite.photos.dir`).
- [X] T019 [P] [US2] Create `src/test/java/com/freshbite/photo/PhotoFolderTest.java`, covering `data-model.md` `Dish photo` Folder and the start-up rule. Cases:
  - **`staging` or `prod` with the setting empty**: start-up fails with a message that names `FRESHBITE_PHOTO_DIR`;
  - **local with it empty**: a new temporary folder that exists and can be written;
  - **a set folder that is missing**: it is created;
  - **a folder that can't be written** (a path below a regular file): start-up fails with a clear message;
  - **`application.properties`**: holds `freshbite.photos.dir=${FRESHBITE_PHOTO_DIR:}` and no folder path.

  Start small contexts with `ApplicationContextRunner`, or test the class directly with `new AbstractEnvironment(){}` (as `config/DeploymentSettingsTest.java` does)
- [X] T020 [P] [US2] Create `src/test/java/com/freshbite/photo/DishPhotoProcessorTest.java` against `data-model.md` `Dish photo` Content, `Dish photo` Size check, `Dish photo` Kind check and `Dish photo` Real picture check ([research R4](research.md#r4-reading-the-upload-safely-types-size-real-picture-memory), [R5](research.md#r5-the-photo-customers-get-right-way-up-centre-square--150-kb-no-hidden-details)). Cases:
  - **Accepted**: JPG and PNG.
  - **Refused with "Choose a JPG or PNG photo."**:
    - a fake, GIF, WebP, an empty file, no file;
    - a fake even when called `x.jpg` and sent as `image/jpeg`;
    - a corrupt JPEG or a CMYK JPEG, with no exception thrown;
    - a 0-px or 20000-px header.
  - **Size**: 10,485,760 bytes accepted, 10,485,761 refused with "The photo must be 10 MB or smaller.".
  - **Centre square**: a portrait, a landscape and a 3000×500 panorama all keep the middle square.
  - **Scaling**: 300×300 stays 300×300 (never enlarged); 8000×6000 gives 800×800.
  - **Output size**: a noisy 8000×6000 gives at most 153,600 bytes.
  - **Orientation**: EXIF 3, 6 and 8 come out the right way up (check a coloured corner).
  - **Transparency**: PNG transparency comes out white.
  - **Hidden details**: the output has no `Exif` APP1 segment, no GPS bytes and no camera model.
  - **Speed**: an 8000×6000 photo is processed in under 3 s (a guard, not a benchmark)
- [X] T021 [P] [US2] Create `src/test/java/com/freshbite/photo/DishPhotoServiceTest.java` (with `PhotoFolderTestSupport`), against `data-model.md` `Dish photo` File name, `Dish photo` Version and the photo index. Cases:
  - **Save and remove**:
    - a save writes `{id}.jpg` and leaves no `.tmp`;
    - a second save replaces the file with a new version;
    - a remove deletes the file;
    - the index follows each change.
  - **Start-up**: the index is built from the folder, ignoring `notes.txt`, `5.jpg.tmp` and `abc.jpg`.
  - **Left-over files**: a new dish whose id already has a file gets its own photo, or no photo, never the old one.
  - **All or nothing**:
    - a failed write (folder made read-only, or a stub) leaves no dish;
    - a rolled-back add (a forced failure after the file is written) leaves no file ([research R10](research.md#r10-adding-a-dish-is-all-or-nothing-with-a-file-involved)).
  - **Same dish at once**: two uploads to one dish leave one complete JPEG that decodes;
  - **Two saves in the same millisecond** (a fixed `MutableClock`): the second gets a higher version than the first, and the index and the rebuilt index agree on it
- [X] T022 [P] [US2] Create `src/test/java/com/freshbite/photo/DishPhotoServeTest.java`, following [contracts "Serving a photo"](contracts/admin-dish-routes.md#serving-a-photo-get-dish-photosdishid):
  - **The right version**: `image/jpeg`, `Cache-Control: public, max-age=31536000, immutable`, `X-Content-Type-Options: nosniff`, and no login needed;
  - **A missing or different `v`**: `no-cache`;
  - **A hidden dish**: its photo is served too;
  - **Not found**: no file, an unknown id, `abc` or `..%2F1` → the friendly 404 with no stack trace;
  - **Other methods**: POST is refused
- [X] T023 [P] [US2] Create `src/test/java/com/freshbite/menu/DishPhotoDisplayTest.java`. The menu card, a search result, the cart line and the staff card each show, in this order: the uploaded photo (`/dish-photos/{id}?v=`), then the sample photo, then the category placeholder. Removing the photo brings the sample or the placeholder back. The menu card `alt` is the dish name; the cart and staff card `alt=""`
- [X] T024 [P] [US2] Create `src/test/java/com/freshbite/admin/AdminDishPhotoFetchTest.java` (with the `X-Requested-With: fetch` header), following [contracts "Upload or replace a photo" and "Remove a photo"](contracts/admin-dish-routes.md#upload-or-replace-a-photo-post-admindishesdishidphoto):
  - **Upload**: 200 JSON with `photoUrl`, `hasUploadedPhoto:true` and "Photo saved.";
  - **A wrong file or no file**: 422 with `fieldErrors.photo`, and nothing changed;
  - **Remove**: 200 with "Photo removed.", and `photoUrl` is the Koshari sample, or `""` for a dish with no sample;
  - **Remove with no uploaded photo**: 200 with `hasUploadedPhoto:false` and no message;
  - **An unknown dish**: 404 `{"ok":false}`;
  - **The photo folder can't be written** (made read-only, or a failing `DishPhotoService` stub): a server error answer with no stack trace or file path in the body; the old photo and the index are unchanged; `admin.js` then shows the existing "Something went wrong" message (checked in T027);
  - **Not allowed**: visitor or customer → refused, with nothing written; no CSRF → 403
- [X] T025 [P] [US2] Create `src/test/java/com/freshbite/admin/AdminDishPhotoPageTest.java` for the plain forms (no fetch header):
  - **Upload**: 303 to `/admin/dishes` with the flash "Photo saved.";
  - **A wrong file**: 200, Dishes drawn again with the message under that card's Photo field and `autofocus` on it;
  - **The question page**: `GET …/photo/remove` shows "Remove the photo of Koshari?" with "Yes" (a form with `_csrf`) and "No" (a link to `/admin/dishes`);
  - **No uploaded photo**: `GET …/photo/remove` → 303;
  - **Remove**: POST → 303 with the flash "Photo removed.";
  - **Dishes markup**: each card has the photo, the "Photo" label and "Upload photo"; "Remove photo" appears only with an uploaded photo; no `style="`
- [X] T026 [P] [US2] Add to `src/test/java/com/freshbite/admin/AdminDishAddPageTest.java`:
  - **The Photo field**: "Photo (optional)", `accept="image/jpeg,image/png"`, no `capture`, the hint "JPG or PNG, up to 10 MB", and the preview box;
  - **Adding with a JPG**: the dish is saved, `{id}.jpg` is in the folder, and the menu card uses `/dish-photos/{id}?v=`;
  - **Adding with a PNG**: the stored file is a JPEG
- [X] T027 [P] [US2] Create `src/test/java/com/freshbite/web/AdminPhotoScriptTest.java` (reads `static/js/admin.js` as text). Checks:
  - **Preview**: uses `URL.createObjectURL`, and `revokeObjectURL` when the file changes;
  - **Upload**: sent with `postForm`, so `FormData` includes `_csrf` and the fetch header;
  - **The card after an answer**: the image, "Remove photo" and the message box are updated with `textContent`;
  - **Remove dialog**: the title is built from the dish name ("Remove the photo of " + name + "?"); "No" and Escape put focus back on the link;
  - **Server error or a non-JSON answer** on upload or remove: the existing "Something went wrong" message is shown, and the card keeps its old photo;
  - **Safe code**: no `innerHTML`, `scrollIntoView` or `location.hash`
- [X] T028 [P] [US2] Add to `src/test/java/com/freshbite/admin/AdminLoggingTest.java`: adding a dish, saving a photo and removing a photo log `Dish {id} added by staff`, `Photo of dish {id} saved by staff ({bytes} bytes)` and `Photo of dish {id} removed by staff`. No log holds the upload's file name, the dish name or image bytes (FR-017, PRI-3)

### Implementation for User Story 2

- [X] T029 [US2] Create `src/main/java/com/freshbite/photo/PhotoFolder.java`, and add `freshbite.photos.dir=${FRESHBITE_PHOTO_DIR:}` to `src/main/resources/application.properties` (`data-model.md` `Dish photo` Folder, [research R2](research.md#r2-the-photo-folder-where-it-is-and-how-files-are-written-safely)). The class:
  - refuses to start in `staging` and `prod` when the setting is empty, naming `FRESHBITE_PHOTO_DIR`;
  - locally, when empty, uses a new temporary folder deleted at shutdown;
  - creates the folder if missing and checks it can be written;
  - logs the folder path once at start-up
- [X] T030 [P] [US2] Create `src/main/java/com/freshbite/photo/ExifOrientation.java`: it reads tag `0x0112` from the JPEG APP1 segment (both byte orders) and returns 1 for anything missing or broken
- [X] T031 [P] [US2] Create `src/main/java/com/freshbite/photo/PhotoCheck.java`: `Accepted(byte[] jpeg)` or `Refused(String message)`
- [X] T032 [US2] Create `src/main/java/com/freshbite/photo/DishPhotoProcessor.java`, following [research R4 and R5](research.md#r5-the-photo-customers-get-right-way-up-centre-square--150-kb-no-hidden-details) for `data-model.md` `Dish photo` Content, `Dish photo` Size check, `Dish photo` Kind check and `Dish photo` Real picture check. The steps, in order:
  1. Check the size, then the signature bytes, then the header dimensions **before** decoding.
  2. Decode with subsampling.
  3. Apply the EXIF orientation.
  4. Keep the centre square.
  5. Scale down in steps to ≤ 800 px, never up.
  6. Paint onto white.
  7. Write a new JPEG at quality 0.85, stepping down to 0.50, then to 90% size, until ≤ 153,600 bytes, with no metadata.

  Only the JDK is used (no new library, SEC-8)
- [X] T033 [US2] Create `src/main/java/com/freshbite/photo/DishPhotoService.java`, for `data-model.md` `Dish photo` File name, `Dish photo` Version, `Dish photo` Ignored and the photo index:
  - **Index**: a `dishId → version` map built at start-up from `{digits}.jpg` only; every other file is skipped (`data-model.md` `Dish photo` Ignored);
  - **`save(id, jpeg)`**: writes `{id}.jpg.tmp`, then `Files.move` with `ATOMIC_MOVE` and `REPLACE_EXISTING`. It then sets the file's last-modified time **explicitly** to the later of now (the app `Clock`) and the previous version + 1 ms, so the version always changes (`data-model.md` `Dish photo` Version);
  - **`remove(id)`**;
  - **`clearLeftover(id)`**;
  - **`version(id)`**;
  - **`read(id)`**.

  The file name comes from the `long` id only. The index changes only after the file step succeeds. A per-dish lock covers two uploads to one dish at once
- [X] T034 [US2] Add `resolve(id, name, …)` to `src/main/java/com/freshbite/menu/DishPhotos.java`: uploaded → `DishPhotos.url(name)` → `""`. Fill `photoUrl` in the views, using `data-model.md` `MenuDishView.photoUrl`, `CartLineView.photoUrl`, `StaffDishView.photoUrl` and `StaffDishView.hasUploadedPhoto`:
  - `src/main/java/com/freshbite/menu/MenuDishView.java` and `MenuService.java`;
  - `src/main/java/com/freshbite/cart/CartLineView.java` and `CartService.java`;
  - `src/main/java/com/freshbite/admin/StaffDishView.java` and `AdminMenuService.dishesByCategory`.

  Change `src/main/resources/templates/menu.html` and `cart.html` to use `dish.photoUrl` and `line.photoUrl`, keeping the placeholder fallback and today's `alt` rules
- [X] T035 [US2] Create `src/main/java/com/freshbite/photo/DishPhotoController.java` for `GET /dish-photos/{dishId}?v=`, with the headers from the contract and a friendly 404. In `src/main/java/com/freshbite/config/SecurityConfig.java` (`siteChain`), add `.requestMatchers(HttpMethod.GET, "/dish-photos/*").permitAll()`. Everything else stays denied by default
- [X] T036 [US2] Extend `AdminMenuService.add` in `src/main/java/com/freshbite/admin/AdminMenuService.java` with the optional photo (`data-model.md` `MenuItem` Photo: no file chosen means no photo, with no message), following [research R10](research.md#r10-adding-a-dish-is-all-or-nothing-with-a-file-involved):
  1. Process the photo **before** the transaction; a refusal adds the photo message to the form.
  2. Inside the lock and the transaction, insert the dish.
  3. Then `clearLeftover(id)`, and save the photo if there is one.
  4. Register an `afterCompletion` hook that deletes `{id}.jpg` on rollback.

  The index is updated only after the commit. `NewDishController` passes the `photo` part
- [X] T037 [US2] Create `src/main/java/com/freshbite/admin/AdminDishPhotoController.java` with:
  - `POST /admin/dishes/{dishId}/photo` (fetch JSON and plain form);
  - `GET` and `POST /admin/dishes/{dishId}/photo/remove`.

  It follows the contract's answers, uses the `FETCH` header pattern of `AdminDishController` (422 JSON, `RedirectView` 303) and validates the id (1-18 digits). Add `uploadPhoto` and `removePhoto` methods to the service, with the R10 log lines. On a plain refusal, redraw Dishes with `StaffDishView.photoError` set (`data-model.md` `StaffDishView.photoError`)
- [X] T038 [US2] Create `src/main/resources/templates/admin/photo-remove.html`, the question page, following `admin/cancel.html`: "Remove the photo of [item]?", a "Yes" form with `_csrf`, and a "No" link
- [X] T039 [US2] In `src/main/resources/templates/admin/fragments.html` (`dishCard`), add the photo block from the contract, above the price form:
  - the 96 px square image `img.dish-admin__photo`, with `alt=""`;
  - the multipart form with the `data-photo-form` attribute: the "Photo" file input (`id="photo-{id}"`), "Upload photo" and the `data-photo-message` box;
  - the "Remove photo" link, only when the dish has an uploaded photo;
  - `photoError` shown under the field with `autofocus`.

  In `src/main/resources/templates/admin/dishes.html`, add the remove `<dialog>`, following the cancel-order dialog
- [X] T040 [US2] In `src/main/resources/templates/admin/dish-new.html`, add the Photo field from the contract:
  - the label "Photo (optional)";
  - `accept="image/jpeg,image/png"`, with no `capture`;
  - the hint "JPG or PNG, up to 10 MB";
  - the square preview box, hidden until a file is chosen
- [X] T041 [US2] In `src/main/resources/static/js/admin.js`, add:
  - **the add-form preview**: `URL.createObjectURL`, revoked when the file changes; `object-fit: cover` shows the centre square; the page does not move;
  - **the card photo upload**: through `postForm`, with the busy text "Uploading…"; on success, swap the image `src`, show "Remove photo" and the message; on 422, `showFieldErrors`; focus stays on the button;
  - **the remove dialog**: through `setUpCancelDialog` or a shared helper; "Yes" sends a fetch POST and then shows the sample photo or the placeholder; "No" and Escape put focus back on the link.

  Write all text with `textContent`
- [X] T042 [US2] In `src/main/resources/static/css/site.css` (tokens only):
  - the staff card photo block and the 96 px square;
  - the add-form preview box (at most 160 px at 375 px);
  - the file input and its focus-visible state;
  - the dialog, reusing the cancel dialog styles.

  Any transition respects reduced motion
- [X] T043 [US2] Update `src/test/java/com/freshbite/menu/MenuLoadTest.java` so that a few dishes have uploaded photos; 50 parallel `GET /` must still finish in under 2 s (PERF-1). Run `./mvnw test -Dtest=PhotoFolderTest,DishPhotoProcessorTest,DishPhotoServiceTest,DishPhotoServeTest,DishPhotoDisplayTest,AdminDishPhotoFetchTest,AdminDishPhotoPageTest,AdminDishAddPageTest,AdminPhotoScriptTest,AdminLoggingTest,MenuLoadTest,MenuPageTest,CartPageTest,HealthEndpointTest,DeploymentSettingsTest` until green. Check [quickstart §5](quickstart.md#5-photos-user-story-2) and [§7](quickstart.md#7-photo-folder-restart-start-up-rule-backup) steps 1-3 by hand

**Checkpoint**: photos work end to end, with JavaScript on and off. Deploying this needs the
Railway volume and `FRESHBITE_PHOTO_DIR` first (T052).

---

## Phase 5: User Story 3: Clear messages for mistakes, nothing half-saved (Priority: P3)

**Goal**: every wrong input in FR-020 is refused with its exact message, under its field, with
focus and the typed values kept. Nothing is half-saved. A too-big upload never ends in a technical
error or a 403.

**Independent Test**: [quickstart §4](quickstart.md#4-mistakes-user-story-3).

### Tests for User Story 3 (write first, see them fail)

- [X] T044 [P] [US3] Add to `src/test/java/com/freshbite/admin/AdminDishAddPageTest.java` (page level; the service rules are in T006):
  - **Each wrong value** in the [quickstart §4](quickstart.md#4-mistakes-user-story-3) table gives:
    - its exact message under its field, in `field__error` with `role="alert"`;
    - `aria-invalid="true"` and `aria-describedby` on the field;
    - the other values kept, and the file field empty;
    - no dish row and no file in the photo folder.
  - **Several wrong fields**: every message is shown, and `autofocus` is on the first in form order.
  - **Valid fields with a wrong photo** (fake, WebP, empty): the photo message, and no dish added.
  - **A 15 MB photo**: "The photo must be 10 MB or smaller.", and no dish added.
  - **The photo folder can't be written** (spec Edge Cases): the friendly "Something went wrong" page with no stack trace or path, and no dish row and no file.
  - **An expired staff session** (31 minutes, as `StaffSessionTimeoutTest` does, but with a multipart **POST**): the spec expects the staff login and no dish added. Existing tests check this only for a GET. First record what the site really answers. If it is the 403 page instead of the login, **stop and ask the user**: either change the spec edge case to the 403 page, or make the code send staff to the login page. Either way, no dish is added.

  Note under "Baseline" which cases pass on their first run because US1 and US2 already drew them
- [X] T045 [P] [US3] Create `src/test/java/com/freshbite/web/UploadLimitTest.java` (`RANDOM_PORT`, JDK `HttpClient`, real staff login and `_csrf` in the body), following [research R6](research.md#r6-upload-size-limits-before-the-controller-friendly-in-every-case):
  - **A 15 MB file** on the add form and on a card upload: the normal 10 MB message;
  - **A file just over 20 MB** (inside the 21 MB request limit): a friendly answer, never a 500 or a stack trace;
  - **A 22 MB request**: 413, the page "Photo too large" with "The photo must be 10 MB or smaller." and "Back to Dishes", not 403, with no stack trace;
  - **A 22 MB request from a visitor**: also 413, and nothing is stored
- [X] T046 [P] [US3] Add to `src/test/java/com/freshbite/config/ApplicationPropertiesTest.java`: `spring.servlet.multipart.max-file-size`, `max-request-size` and `server.tomcat.max-swallow-size` hold the values from research R6 (or as changed by T048)
- [X] T047 [P] [US3] Add to `src/test/java/com/freshbite/web/AdminPhotoScriptTest.java`: on both the add form and the card form, the script compares `file.size` with `10485760` before sending. Over the limit, it shows "The photo must be 10 MB or smaller." under the field, sends nothing and focuses the field

### Implementation for User Story 3

- [X] T048 [US3] Add the upload limits to `src/main/resources/application.properties`: `spring.servlet.multipart.max-file-size=20MB`, `spring.servlet.multipart.max-request-size=21MB` and `server.tomcat.max-swallow-size=25MB`. If T045 shows that a file between 20 and 21 MB fails the multipart parse, set `max-file-size` equal to `max-request-size` and note it in research R6
- [X] T049 [US3] Create `src/main/java/com/freshbite/config/UploadSizeFilter.java`. It is registered with an order **before** Spring Security's filter chain. It answers a multipart request with `Content-Length` over 21 MB through `response.sendError(413)`, so the existing error handling draws the page. Make sure the `/error` dispatch for 413 is allowed. Create `src/main/resources/templates/error/413.html`: the heading "Photo too large", the F5 message and the link "Back to Dishes", styled like `error/404.html` with tokens only
- [X] T050 [US3] In `src/main/resources/static/js/admin.js`, add the size check before sending, on the add form and on each card form, with the exact message, `showFieldErrors` and focus on the field. Keep the "Adding…" and "Uploading…" busy states correct after a refusal
- [X] T051 [US3] Run `./mvnw test -Dtest=AdminDishAddPageTest,UploadLimitTest,ApplicationPropertiesTest,AdminPhotoScriptTest,ErrorPageTest,AdminAccessTest` until green. Check [quickstart §4](quickstart.md#4-mistakes-user-story-3) by hand, with JavaScript on and off, including the two-tab duplicate name

**Checkpoint**: every refusal is friendly. The feature is complete.

---

## Phase 6: Polish and cross-cutting checks

- [X] T052 [P] Update `docs/DEPLOY-RAILWAY.md` ([research R11](research.md#r11-railway-a-volume-instead-of-a-database-upgrade-and-the-runbook)), marking each Railway step **[CHECK IN RAILWAY DOCS]**:
  - **A new step before deploying 008**: attach a volume to FreshBite-AI at `/data`, and add `FRESHBITE_PHOTO_DIR=/data/photos`;
  - **Backups**: back up the volume and MySQL at the same time; restore both from the same time, then restart FreshBite-AI;
  - **Notes**: one running copy, and the short pause on deploys;
  - **Test table**: rows for adding a dish and uploading, replacing and removing a photo;
  - **Troubleshooting**: rows for "FRESHBITE_PHOTO_DIR must be set…" and "Photo folder not writable" (`RAILWAY_RUN_UID=0` [CHECK]);
  - **Rollback of 008** (REL-3): redeploy the previous deployment; the database needs nothing; the photo folder can stay, because the old version ignores it ([data-model.md "Backup and restore"](data-model.md#backup-and-restore-operations-not-schema)).

  Plain steps for a non-expert, one environment, as the rest of the runbook
- [X] T053 [P] Add a "Changed by 008" note under the status of:
  - `specs/003-staff-admin/spec.md`: staff can now add dishes and upload photos;
  - `specs/001-menu-and-cart/spec.md` and `specs/006-menu-search-and-login-checkout/spec.md`: uploaded photos come before sample photos
- [X] T054 Search for leftovers in `src/main`, and record the results under "Baseline":
  - no `style="` in the new or changed templates;
  - no `innerHTML`, `scrollIntoView` or `location.hash` in `admin.js`;
  - no `getOriginalFilename` anywhere;
  - no `@dishPhotos.url(` left in `menu.html` or `cart.html` (the hero images stay);
  - `git diff --stat` shows no change to `schema.sql`, `data.sql`, `MenuItem` columns or `MySqlSchemaFileTest`;
  - no secret or folder path in any properties file
- [ ] T055 Take or ask for the screenshots from [research R12](research.md#r12-look-and-feel) at 375 px and 1280 px in `docs/screenshots/`:
  - `admin-dish-new` and `admin-dish-new-errors`;
  - `admin-dishes-photos`;
  - `admin-photo-remove-dialog` and `nojs-admin-photo-remove`;
  - `menu-uploaded-photo`;
  - `error-413`.

  Check there is no sideways scrolling at 375 px, 44 px buttons and 48 px inputs. Use the browser tool if one is available; never claim a check that was not done
- [ ] T056 Run the Chrome Lighthouse Accessibility check on `/admin/dishes/new` (empty and with errors) and on `/admin/dishes` with photos: each must score at least 90 (UI-12). Record the measured scores in quickstart §6, or leave the task open with a note if it can't be run here; never claim a score that was not measured
- [ ] T057 Restore test on Railway staging (REL-2, SC-005), after 008 is deployed there: [quickstart §7](quickstart.md#7-photo-folder-restart-start-up-rule-backup) steps 4-6 (photo survives a redeploy; MySQL and volume backed up together, photo removed, both restored, FreshBite-AI restarted, photo back on the same dish; runbook Step 10). These steps are in Railway, so the **user** does them; I never run `railway` commands. Record the outcome and the date the user reports under "Baseline", or leave the task open
- [X] T058 Run `./mvnw verify` and report the real summary line (tests run, failures, errors), compared with the T001 baseline, with the new tests counted by class

---

## Dependencies and execution order

### Phase dependencies

- **Setup (Phase 1)**: none. T002 and T003 need the user's answer. **No feature code starts
  until T003 is answered.**
- **Foundational (Phase 2)**: after Setup. **Blocks every story.**
- **US1 (Phase 3)**: after Foundational. It needs no photo folder.
- **US2 (Phase 4)**: after US1:
  - T036 extends `AdminMenuService.add` from T012;
  - T040 extends `dish-new.html` from T014;
  - T039 changes the Dishes page T015 changed.

  T029-T033 and T035 (photo package, serving) don't touch US1 files and can start alongside US1.
  T034 changes `AdminMenuService.java` and `StaffDishView.java`, so it waits for T012.
- **US3 (Phase 5)**: after US2. It tests the photo errors of the add form and extends the
  `admin.js` from T041. T048 and T049 (properties, filter, 413 page) can start alongside US2.
- **Polish (Phase 6)**: after US3. T052 and T053 can be written at any time after Setup. T057
  needs 008 deployed to Railway staging and the user's hands.

### Within each story

Tests first, run and seen failing → plain records → repository and service → controller →
templates → script → CSS → targeted test run.

### Parallel opportunities

- **Foundational**: none (T005 needs T004).
- **US1**: T006, T007, T008 and T009 together; T011 alongside T010.
- **US2**:
  - T018-T028 together, after T018's helpers exist;
  - T030 and T031 together, alongside T029;
  - T035 alongside T034 once T033 is done.
- **US3**: T044-T047 together; T048 and T049 alongside US2's template and script work.
- **Polish**: T052 and T053 together.

### Parallel example: User Story 2

```text
Task: "T020 [US2] DishPhotoProcessorTest: types by content, 10 MB edge, centre square, ≤150 KB, EXIF orientation, no metadata"
Task: "T021 [US2] DishPhotoServiceTest: atomic save, replace, remove, index rebuild, left-over file, rollback"
Task: "T022 [US2] DishPhotoServeTest: immutable cache by version, no-cache otherwise, friendly 404"
Task: "T027 [US2] AdminPhotoScriptTest: preview, postForm upload, remove dialog, textContent only"
```

## Implementation strategy

### MVP first (US1)

1. Phase 1: the baseline, the docs commit and the branch if asked, and the `CLAUDE.md` line after
   the OK.
2. Phase 2: the exact messages.
3. US1: staff add dishes with the category placeholder; no photo folder is needed yet. Stop and
   check quickstart §3.

### Incremental delivery

4. US2: the photo folder, processing, serving and the photo controls.
   **Before this reaches Railway**, the volume and `FRESHBITE_PHOTO_DIR` must exist (T052).
   Otherwise staging refuses to start and Railway keeps the previous version running.
5. US3: the friendly size limits and the full error matrix.
6. Polish: the runbook, notes on specs 001, 003 and 006, leftovers, screenshots, Lighthouse, and a
   full `./mvnw verify`.

The feature ships after US3 as one change. US1 alone would be safe to deploy, but the agreed F5
text describes adding a dish **with** its photo and all the messages.

---

## Baseline

(Filled in while the tasks are done: real command output and dates only.)

- **T001** (2026-12-29): `./mvnw -q verify` on `main` (`aed5dfe`, plus the uncommitted 008 docs),
  JDK 23 (`--release 21`): exit 0, BUILD SUCCESS. The quiet run prints no summary line; the
  surefire reports add up to `Tests run: 1329, Failures: 0, Errors: 0, Skipped: 0`. The ERROR
  lines in the log come from tests that cause failures on purpose (error pages).
- **T002** (2026-12-29): `docs/REQUIREMENTS.md` holds C-1 to C-4, the F5 "Add a dish" and
  "Dish photo" rules (folder on a volume, named after the dish id, refuse to start without it),
  the 12 FR-020 messages, "Remove the photo of [item]?", UI-11 and the section 7 row. The user
  chose to create the branch `008-staff-add-dish-photo` and commit the docs before any code.
- **T003** (2026-12-29): the user approved the line; `CLAUDE.md` "Environment variables" now lists
  `FRESHBITE_PHOTO_DIR`. The constitution is unchanged.
- **T004** (2026-12-29): `UserMessagesTest` was run before T005 and failed to compile
  (`cannot find symbol`: `CHOOSE_PORTION`, `CHOOSE_CATEGORY`), as expected. After T005: 4 tests,
  0 failures.
- **T006-T009** (2026-12-29): run before the code, they failed to compile (`NewDishForm`,
  `AddDishResult`, `existsSameName` missing), as expected.
- **T006, a test changed while writing the code**: the first version said "79 letters and one
  emoji (80 characters) are accepted". On H2 that name is refused by the `VARCHAR(80)` column,
  because H2 counts an emoji as 2 characters (MySQL with utf8mb4 counts it as 1). The rule still
  counts what the reader sees, the same way the F3 checkout name does (`ContactDetailsRules`). The
  test now checks the short end instead: one emoji alone is 1 character and is refused, and "Fu" with
  an emoji is accepted. **Known local-only limit**: an 80-character name that contains an emoji
  passes the check but is too long for H2's column. This was already true for checkout names on H2;
  MySQL stores it.
- **T012**: `AdminMenuService` now takes the `PlatformTransactionManager` as well. `add` is not
  `@Transactional`: it runs a `TransactionTemplate` inside the lock, so the lock is released only
  after the commit.
- **T014-T016**: the "[name] added." message uses a new `.staff-flash` box in the page flow. The
  existing `.staff-notice` floats fixed over the page and is kept for the new-orders alert. One new
  token, `--fb-form-w: 40rem` (640 px). `admin.js` sets "Adding…" on the add form while the browser
  waits, like the staff login button.
- **T017** (2026-12-29): `NewDishValidationTest` 54, `AdminDishAddPageTest` 14,
  `NewDishConcurrencyTest` 20, `MenuItemRepositoryTest` 10, `AdminDishPageTest` 7,
  `AdminAccessTest` 7, `StaffPagesMarkupTest` 11, `LookAndFeelMarkupTest` 25, `DesignTokensTest` 11,
  `MenuPageTest` 15, `AdminMenuServiceTest` 49, `AccessibilityMarkupTest` 13, `AdminDishFetchTest` 4,
  `AdminLoggingTest` 2, `UserMessagesTest` 4: 0 failures, 0 errors. Quickstart §3 steps 3.1-3.5 are
  covered by `AdminDishAddPageTest`. The by-hand check in a browser is done with the screenshots
  (T055), once the whole feature is in.
- **T018-T028** (2026-12-29): written before the code. They were not run before the code was
  written (they used classes that did not exist yet, so they could not compile). First run after
  the code: 2 failures, both from line breaks in the drawn HTML. The cart image is now on one line;
  the "Remove photo" check in `AdminDishPhotoPageTest` allows a line break between attributes.
- **US2, choices made while writing the code**:
  - **Test folder**: no `@DynamicPropertySource`. Each test context gets its own temporary folder
    from the empty setting, and the tests empty it in `@BeforeEach`.
  - **Empty file part**: on the add form an empty file part means "no photo", with no message.
    On a card upload an empty or missing file gets "Choose a JPG or PNG photo.". The upload's file
    name and claimed type are never read.
  - **CMYK JPEG**: not made in the tests (the JDK can't write one). The JDK can't read one either,
    so it gets "Choose a JPG or PNG photo." through the same catch as any broken file.
  - **HEAD**: `HEAD /dish-photos/*` is allowed as well as GET (analysis F2).
  - **"Remove photo"**: drawn on every card, with `hidden` when the dish has no uploaded photo, so
    the script can show it after an upload. Hidden, it is not seen or reached with the keyboard.
    `AdminDishPhotoPageTest` was changed to this before its first run.
  - **Dialog title**: the server writes "Remove the photo of [item]?" into `data-remove-question`
    (`UserMessages.removePhotoQuestion`); the script copies it with `textContent`, like the cancel
    dialog. It is not put together in the script. `AdminPhotoScriptTest` checks this.
  - **Constructors**: `MenuService` and `CartService` keep their one-argument constructors for unit
    tests. When the photo helpers are missing (`MenuServiceTest` uses `@InjectMocks`), only sample
    photos and placeholders are used.
  - **Thymeleaf**: a bean call (`@dishPhotos`) is not allowed inside `th:src`, so the placeholder
    stays in `th:with`.
  - **Folder can't be written**: the card upload answers 500 `{"ok":false}` (fetch) or the
    friendly 500 page (plain form). The old photo and its address stay. On the add form the dish is
    not saved and the friendly 500 page is shown.
  - **Extra tests**: T026 also covers a wrong file and an empty file part on the add form. T043
    adds one `MenuLoadTest` case.
- **T043** (2026-12-29): `PhotoFolderTest` 10, `DishPhotoProcessorTest` 23, `DishPhotoServiceTest` 10,
  `DishPhotoServeTest` 7, `DishPhotoDisplayTest` 5, `AdminDishPhotoFetchTest` 7,
  `AdminDishPhotoPageTest` 8, `AdminDishAddPageTest` 19, `AdminPhotoScriptTest` 6, `AdminLoggingTest` 3,
  `MenuLoadTest` 3, `MenuPageTest` 15, `CartPageTest` 48, `HealthEndpointTest` 5,
  `DeploymentSettingsTest` 7: 0 failures, 0 errors. The first run of this list had 16 errors (a
  bean call inside `th:src` in `cart.html`); fixed and run again. Then `./mvnw -o verify`: first
  25 errors in `MenuServiceTest` (`@InjectMocks` passed null for `DishPhotos`), fixed. Final run:
  `Tests run: 1508, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS. **Not done yet**: the
  by-hand check of quickstart §5 and §7 steps 1-3 in a browser; it is done with the screenshots
  (T055).
- **T044, expired session** (2026-12-31): a probe test (deleted afterwards) recorded what the
  site answered to the add form sent after 31 idle minutes: **302 to the staff login** while the
  server still had the session (the idle rule), but **403** when the server had already thrown the
  session away, which is what happens on the real site (both timeouts are 30 minutes): the form's
  CSRF token ends with the session. No dish was added in either case. As the task says, I stopped
  and asked; the user chose "send to login". `SecurityConfig.staffChain` now has an access-denied
  handler. A CSRF refusal on a staff address, where the browser still sends the id of a session the
  server no longer has, goes to the staff login (fetch: 401). Every other refusal keeps the 403 page
  (SEC-3). The spec edge case already said "goes to the staff login", so the spec is unchanged. That
  handler was written before its tests. The tests are in `StaffSessionTimeoutTest`, not
  `AdminDishAddPageTest`, because that class already has the movable clock and a real login:
  - after 31 minutes, session still on the server → login;
  - session already ended → login, and a card upload by fetch → 401;
  - a wrong token in a live session → still 403.
- **T044, other cases**: added to `AdminDishAddPageTest`:
  - every row of quickstart §4 (8 cases);
  - several wrong fields;
  - a WebP photo;
  - a 15 MB photo;
  - the folder can't be written.

  All passed on their first run, because US1 and US2 already drew them. The exception was one
  counting mistake in the test itself: `autofocus="autofocus"` holds the word twice. The "folder
  can't be written" case first needed an `@ExceptionHandler` in `NewDishController` (friendly 500,
  as on the card upload). The "empty" photo in the task text is not a refusal: an empty file part
  means "no photo" (see US2), and `addWithEmptyFilePart` covers it. `AdminDishAddPageTest` now uses
  `@MockitoSpyBean` for `DishPhotoService`.
- **T045-T047** (2026-12-31): run before the code. `UploadLimitTest` got 5 errors (the connection
  broke at Boot's default upload limit), `ApplicationPropertiesTest.uploadLimits` failed and the two
  size-check script tests failed, as expected.
- **T048**: as the task allowed, `max-file-size` is now **21MB** (not 20MB). With 20MB, a 20.1 MB
  file got a bare 413 when the form was first read, instead of the 10 MB message. This is noted
  in research R6, and `ApplicationPropertiesTest` checks 21MB.
- **T049**: `UploadSizeFilter` (order -110, before Spring Security at -100) answers a multipart
  request over 21 MB with 413. The first version gave the 413 with an empty body: the error page's
  own dispatch tried to read the 22 MB upload again (`MaxUploadSizeExceededException` in the log).
  The filter now marks the request as an upload-size error, so Spring skips that second read and
  draws `error/413.html`. `UploadLimitTest` sends `Accept: text/html`, as a browser does; without
  it the error answer is JSON.
- **T050**: `admin.js` refuses a file over 10,485,760 bytes on the add form and on each card, with
  the exact message under the field and focus on it, and sends nothing. "Adding…" is now set only if
  no listener stopped the form.
- **T051** (2026-12-31): `AdminDishAddPageTest` 31, `UploadLimitTest` 5, `ApplicationPropertiesTest` 6,
  `AdminPhotoScriptTest` 9, `ErrorPageTest` 6, `AdminAccessTest` 7, `StaffSessionTimeoutTest` 8: 0
  failures, 0 errors. `./mvnw -o verify`: `Tests run: 1532, Failures: 0, Errors: 0, Skipped: 0`, BUILD
  SUCCESS. **Not done yet**: the by-hand check of quickstart §4 in a browser (JavaScript on and off,
  two tabs with the same name). It is done with the screenshots (T055).
- **T052** (2026-12-31): `docs/DEPLOY-RAILWAY.md` changes:
  - a note at the top: do Step 6b before 008 reaches `main`;
  - **new Step 6b**: attach a volume at `/data`, add `FRESHBITE_PHOTO_DIR=/data/photos`, the
    expected log lines, one copy only, and the short pause on deploys;
  - Step 5 now points to "Add a dish";
  - Step 8 shows the photo folder log line;
  - Step 10 has rows 14-18 (add a dish, upload, replace, remove, photo kept after a restart);
  - Step 11 covers the 008 rollback and the new section "Backups: database and photos together";
  - Step 12 backs up the photos too;
  - 3 troubleshooting rows (`RAILWAY_RUN_UID=0`, marked [CHECK IN RAILWAY DOCS]);
  - a team note.

  Every Railway button is marked [CHECK IN RAILWAY DOCS]. Not checked against a live Railway
  project (I don't use Railway).
- **T053** (2026-12-31): "Changed by 008" notes added under the status of specs 001, 003 and 006.
- **T054** (2026-12-31), searches in `src/main`, all with **no matches**:
  - `style="` in `admin/dish-new.html`, `admin/dishes.html`, `admin/fragments.html`,
    `admin/photo-remove.html`, `error/413.html`, `menu.html` and `cart.html`;
  - `innerHTML`, `scrollIntoView` or `location.hash` in `admin.js`;
  - `getOriginalFilename` anywhere;
  - `@dishPhotos.url(` in `menu.html` and `cart.html`.

  `git diff --stat` shows no change to `db/`, `data.sql`, `MenuItem.java` or `MySqlSchemaFileTest`.
  The properties files hold only `${...}` references for secrets and the photo folder (no value,
  no path).
- **T058** (2026-12-31): `./mvnw verify` (JDK 23, `--release 21`): `Tests run: 1532, Failures: 0,
  Errors: 0, Skipped: 0`, BUILD SUCCESS. Compared with T001 (1329): **+203**.
  - **New classes (193)**: `NewDishValidationTest` 54, `AdminDishAddPageTest` 31,
    `DishPhotoProcessorTest` 23, `NewDishConcurrencyTest` 20, `PhotoFolderTest` 10,
    `DishPhotoServiceTest` 10, `AdminPhotoScriptTest` 9, `AdminDishPhotoPageTest` 8,
    `DishPhotoServeTest` 7, `AdminDishPhotoFetchTest` 7, `DishPhotoDisplayTest` 5,
    `UploadLimitTest` 5, `UserMessagesTest` 4.
  - **Added to existing classes (10)**: `MenuItemRepositoryTest` +4, `StaffSessionTimeoutTest` +3,
    `AdminLoggingTest` +1, `MenuLoadTest` +1, `ApplicationPropertiesTest` +1.
- **Still open**:
  - **T055**: screenshots at 375 and 1280 px. No browser tool here; the user takes them.
  - **T056**: Lighthouse. Not run, no score claimed.
  - **T057**: the Railway restore test, for the user.
  - Also the by-hand browser checks noted at T043 and T051.
