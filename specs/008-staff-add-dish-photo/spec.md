# Feature Specification: Staff Add New Dishes and Upload Dish Photos

**Feature Branch**: `008-staff-add-dish-photo` (spec directory name; no git branch was created,
work continues on the current branch until you choose otherwise)

**Created**: 2026-12-29

**Status**: Draft (changes C-1 to C-4 approved by the product owner on 2026-12-29 and written
into `docs/REQUIREMENTS.md`, F1, F5 and UI-11)

**Input**: User description: "make new feature that staff can add new item and upload its photo".
Earlier in the same conversation the user asked why the staff account has no option to add new
items, after deploying the site to Railway and adding dishes by hand with SQL.

**Source requirements**: `docs/REQUIREMENTS.md` F1 (Menu), F5 (Staff admin), section 7 (Data),
UI-6, UI-10, UI-11, SEC-3, SEC-6, PRI-1, PERF-1, USE-1 to USE-3.

**Builds on**: `specs/003-staff-admin` (staff login, the staff Dishes page, price and stock rules
and messages) and `specs/006-menu-search-and-login-checkout` (dish cards, portions, photos and
placeholders).

### This request changes the agreed requirements

The constitution says that when a request and `docs/REQUIREMENTS.md` disagree, work stops and the
product owner decides. These parts of the request change the current requirements. All four were
approved by the product owner on 2026-12-29 and written into `docs/REQUIREMENTS.md` (F1, F5,
UI-11):

| # | Current requirement | What this spec asks for instead |
|---|---|---|
| C-1 | F5 "Not included": "adding new dishes with photos (staff edit the existing list; adding is a later item)" | Staff can add a new dish on the staff Dishes page (User Story 1). F5 gains the rules and messages in this spec |
| C-2 | F1 "Not included": "photos uploaded by staff (sample images are fine)" | Staff can upload a photo for a dish; the menu (and search results) and the cart show it (User Story 2) |
| C-3 | UI-11: every photo is supplied for the owner, used only with the owner's written OK, saved in the project, and listed in `static/images/dishes/CREDITS.md` | Photos uploaded by staff are stored by the site, not in the project, and are not listed in `CREDITS.md`. Staff act for the kitchen: uploading a photo counts as the owner's OK, with no extra step. The `CREDITS.md` rules stay for the sample photos only |
| C-4 | F5 "When it goes wrong" lists messages for price and stock only | New exact messages for the dish name, description, category, portion and photo (FR-020), to be written into F5 word for word |

Nothing else changes: the order, cart, checkout and payment rules, the menu layout (UI-5, UI-6)
and the existing price, stock and visible/hidden editing stay exactly as they are.

## Clarifications

### Session 2026-12-29

- Q: Are changes C-1 to C-4 (staff add dishes; staff upload photos; uploaded photos stored by the
  site and not listed in `CREDITS.md`; new F5 messages) approved? → A: Yes, all four, written into
  `docs/REQUIREMENTS.md` (F1, F5, UI-11).
- Q: May staff upload, replace and remove the photo of any dish, or only add a photo when adding a
  new dish? → A: Any dish, including the sample dishes and dishes added earlier with SQL
  (User Story 2, FR-009).
- Q: How is the owner's OK (UI-11) recorded for a photo uploaded by staff? → A: Uploading counts as
  the owner's OK: staff act for the kitchen, with no extra step. `CREDITS.md` stays for the sample
  photos only (C-3).
- Q: What is the largest photo file staff may upload? → A: 10 MB; the message is "The photo must be
  10 MB or smaller." (FR-010, FR-020, F5).
- Q: How does a photo that isn't square become the square customers see? → A: The site keeps the
  centre square automatically and cuts the edges of the longer side; the preview shows exactly that
  square before saving (FR-011, FR-018).
- Q: Must uploaded photos come back from the same database backup as the dishes? → A: Yes. Photos
  are saved together with the dish data, so one backup and one restore cover dishes, orders and
  photos together (FR-016, SC-005). *Replaced later the same day by the next answer.*
- Q: Can photos be stored as files in a folder instead, so the Railway database needs no upgrade? →
  A: Yes. Each photo is a file in a photo folder on permanent storage (on Railway: a volume
  attached to the site), named after the dish id. The database is not changed at all, and
  same-moment duplicate names are stopped by the site itself. Photos get their own backup (the
  volume's), made together with the database backup (FR-004, FR-016, SC-005, Assumptions).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Add a new dish to the menu (Priority: P1)

The kitchen starts cooking Hawawshi with cheese. A staff member logs in, opens **Dishes**, and
presses **Add a dish**. They fill in the name, a short description, the category, the portion,
the price and the stock, leave **Show on the menu** ticked, and press **Add dish**. The page says
"Hawawshi with Cheese added." and the new dish appears in the Dishes list under its category. A
customer who opens the menu now sees the dish with the branded placeholder picture for its
category, can search for it, and can add it to the cart and order it like any other dish.

**Why this priority**: without it, every new dish needs someone who can run SQL on the database.
This is the gap the user hit. It delivers value on its own, even before photo upload exists,
because a dish without a photo already shows a branded placeholder (UI-11).

**Independent Test**: log in as staff, add a dish with valid values and no photo, then open the
menu as a visitor, find the dish, add it to the cart and place a cash order.

**Acceptance Scenarios**:

1. **Given** staff are logged in on the Dishes page, **When** they press "Add a dish", **Then** an
   empty form opens with the fields Name, Description, Category, Portion, Price (AED), Stock,
   Photo (optional) and Show on the menu (ticked), each with a label above it.
2. **Given** the form is filled in with valid values, **When** staff press "Add dish", **Then** the
   dish is saved, staff see the Dishes list with "[name] added." and the new dish in its category.
3. **Given** a new dish was added with "Show on the menu" ticked and stock above 0, **When** a
   visitor opens the menu, **Then** the dish is shown in its category with its price, portion and
   an Add button, and a search for part of its name finds it.
4. **Given** a new dish was added with "Show on the menu" not ticked, **When** a visitor opens or
   searches the menu, **Then** the dish is not shown; it appears in the staff Dishes list as
   hidden, and staff can show it later with the existing visible/hidden setting.
5. **Given** a new dish was added with stock 0, **When** a visitor opens the menu, **Then** the
   dish shows "Sold out" with no Add button (F1).
6. **Given** a new dish is on the menu, **When** a customer orders it, **Then** the order keeps the
   dish's name and price as they were when the order was placed (R-5), exactly like other dishes.
7. **Given** a visitor or a logged-in customer, **When** they open the add-dish form or send it,
   **Then** they are refused exactly like any other staff page (visitors to the staff login,
   customers 403), and no dish is added.

---

### User Story 2 - Upload, replace or remove a dish photo (Priority: P2)

When adding Hawawshi with Cheese, the staff member taps **Photo**, takes a picture with the phone
camera (or chooses a file), sees a preview, and saves. The new dish shows that photo on the menu,
and in the cart. Later they take a better photo and replace it on the Dishes list.
For a dish that should go back to the placeholder, they press **Remove photo** and confirm. The
same works for every dish already on the list, including the sample dishes and dishes added
earlier with SQL.

**Why this priority**: photos make the menu appetising (UI direction, UI-6), but a dish can be
sold without one, so this comes after adding the dish itself.

**Independent Test**: add a dish with a valid JPG photo, check the menu card and the cart line
show it; replace it with a PNG; upload a photo for an existing sample dish; remove it and
check the sample photo or placeholder is back; restart the site and check the uploaded photos are
still shown.

**Acceptance Scenarios**:

1. **Given** the add-dish form, **When** staff choose a JPG or PNG photo of up to 10 MB and save,
   **Then** the dish is added with that photo, and the menu card and the cart line show it; on the
   menu card its text alternative is the dish name.
2. **Given** staff choose a photo in the form and JavaScript is on, **When** the file is chosen,
   **Then** a square preview appears in the form before saving, showing exactly the centre square
   customers will see, without the page moving.
3. **Given** a large phone photo (for example 8 MB, 8000×6000 pixels), **When** it is saved,
   **Then** customers receive the centre square of the photo (here the middle 6000×6000), at
   about 800×800 pixels and at most 150 KB, like the sample photos (UI-6, UI-11), and the menu
   still meets PERF-1.
4. **Given** any dish on the staff Dishes list (a sample dish, a dish added with SQL, or a dish
   added with this form), **When** staff upload a photo for it, **Then** the dish shows that photo
   everywhere, and "Photo saved." is shown next to that dish without the page moving.
5. **Given** a dish that already has an uploaded photo, **When** staff upload a new one for it,
   **Then** the new photo replaces the old one everywhere, and the old one is no longer kept.
6. **Given** a dish with an uploaded photo, **When** staff press "Remove photo" and answer "Yes" to
   "Remove the photo of [item]?", **Then** the photo is deleted and the dish shows its sample photo
   if the site has one for that name, otherwise the placeholder. "No" changes nothing.
7. **Given** a dish with an uploaded photo, **When** the site restarts or a new version is
   deployed, **Then** the photo is still shown.
8. **Given** a phone photo that contains hidden details (the place where it was taken, the camera
   model), **When** customers load it from the site, **Then** none of those details are in it.

---

### User Story 3 - Clear messages for mistakes, nothing half-saved (Priority: P3)

The staff member forgets the price, types a name that already exists, or picks a 25 MB video by
mistake. Each problem is shown under its own field with a plain message, everything they typed
stays in the form, the first wrong field gets focus, and nothing is saved until every field is
right.

**Why this priority**: the server checks are required from the start (SEC-6) and are part of
User Stories 1 and 2. This story makes sure every refusal is friendly and nothing is half-saved.

**Independent Test**: send the form with each wrong value in the "When it goes wrong" list
(FR-020) and check the exact message, the kept values, and that no dish or photo was saved.

**Acceptance Scenarios**:

1. **Given** the form with one or more wrong fields, **When** staff press "Add dish", **Then** each
   wrong field shows its exact message (FR-020) under it, in the danger colour with a red border,
   the first wrong field gets focus, the other values stay as typed, and no dish is added.
2. **Given** a name that matches an existing dish, ignoring capital letters and spaces before
   and after (for example " koshari " when "Koshari" exists, even if it is hidden), **When** staff
   press "Add dish", **Then** the form shows "A dish with this name already exists." and no dish is
   added.
3. **Given** a valid dish with a wrong photo (not a JPG or PNG, larger than 10 MB, or a file that
   only pretends to be an image), **When** staff press "Add dish", **Then** the photo field shows
   its message, the dish is **not** added, and the other values stay as typed (the photo must be
   chosen again).
4. **Given** JavaScript is turned off, **When** staff add a dish, with or without a photo, **Then**
   the same form works by a normal page load, with the same checks and messages.

---

### Edge Cases

- **Two tabs add the same name at once**: only one dish is added; the other form shows
  "A dish with this name already exists."
- **Name with an apostrophe or special characters** (for example "Sogo' Sandwich" or
  "<b>Kofta</b>"): saved and shown as plain text, never as page code.
- **Name or description with spaces before or after**: the spaces are removed before checking and
  saving.
- **The staff session ends while the form is open** (30 minutes without activity): sending the
  form goes to the staff login, and nothing is added (F5).
- **The form is sent without its CSRF token**: refused with the friendly 403 page, nothing saved
  (SEC-3).
- **A file larger than the limit**: the message under the photo field, never an error page or a
  technical message.
- **A very small or very narrow photo** (for example 300×300, or a 3000×500 panorama): accepted,
  only its centre square is kept (for the panorama, the middle 500×500); small photos are not
  stretched beyond their size.
- **A photo saved upside down by the phone** (orientation stored as a hidden setting): shown the
  right way up.
- **The name of a new dish matches a sample photo file** (for example a re-added "Koshari" after
  an old one was renamed): if no photo is uploaded, the sample photo is shown, as today.
- **A customer has the dish in the cart while staff replace its photo**: the cart shows the new
  photo at the next page load; nothing else in the cart changes.
- **The photo folder is full or can't be written**: nothing is saved (neither the dish nor the
  photo), and staff see the existing friendly "Something went wrong" answer; the problem is in the
  log, without the file's content or name.
- **A dish is never deleted** by this feature; staff hide it instead, and past orders keep their
  copied name and price (R-5).

## Requirements *(mandatory)*

### Functional Requirements

**Adding a dish (User Story 1)**

- **FR-001**: Staff MUST be able to open an "Add a dish" form from the staff Dishes page.
- **FR-002**: The form MUST ask for: Name, Description, Category (Mains, Sandwiches, Desserts,
  Drinks), Portion (plate, sandwich, piece, glass, bowl), Price (AED), Stock, Photo (optional) and
  "Show on the menu" (ticked by default). Every field MUST have a label above it (UI-10, USE-3).
- **FR-003**: The server MUST check every field (SEC-6), with spaces before and after removed:
  name 2 to 80 characters; description 2 to 300 characters; category and portion each one of the
  listed values; price and stock by the existing F5 rules (price 0.01 to 10,000.00 with up to 2
  decimals, stock 0 to 10,000 whole numbers).
- **FR-004**: The server MUST refuse a name that matches an existing dish (visible or hidden),
  ignoring capital letters and spaces before and after, also when two forms are sent at the same
  moment.
- **FR-005**: When every field is valid, the dish MUST be saved, and staff MUST see the Dishes
  list with the message "[name] added." and the new dish in its category.
- **FR-006**: A dish saved with "Show on the menu" ticked MUST appear on the menu and in search
  results at once (next page load), in name order within its category like every other dish,
  following every F1 rule (sold out at stock 0, price format
  R-1, portion wording).
- **FR-007**: A new dish MUST behave like every other dish in the cart, at checkout and in orders
  (F2, F3, R-5), and in staff price, stock and visible/hidden editing (F5).
- **FR-008**: Only staff (ADMIN role) MUST be able to open the form or add a dish; everyone else
  is refused as on any staff page (F5).

**Dish photos (User Story 2)**

- **FR-009**: Staff MUST be able to add an optional photo when adding a dish, and to upload,
  replace and remove the photo of **any** dish on the staff Dishes list (sample dishes and dishes
  added earlier included). "Remove photo" is offered only for a dish with an uploaded photo.
- **FR-010**: The site MUST accept only JPG and PNG photos of at most 10 MB, and MUST check that the
  file really is a JPG or PNG picture, not just that its name ends in `.jpg` or `.png`.
- **FR-011**: The site MUST give customers a square version of each uploaded photo, about 800×800
  pixels (never larger than the original), at most 150 KB, turned the right way up and cut
  automatically to the **centre square** (the largest square in the middle of the photo; the
  edges of the longer side are cut off). Staff do not choose the square, so the menu keeps the UI-11 look and PERF-1.
- **FR-012**: The photos customers receive MUST NOT contain hidden details from the original file
  (location, date taken, camera or phone model).
- **FR-013**: Each dish MUST have at most one uploaded photo. A new upload MUST replace the old one,
  and the old one MUST NOT be kept.
- **FR-014**: Removing a photo MUST first ask "Remove the photo of [item]?" with "Yes" and "No".
  Only "Yes" removes it.
- **FR-015**: Wherever a dish photo appears (menu card, search results, cart line), the site
  MUST show the uploaded photo if there is one; otherwise the sample photo for that dish name if
  the site has one; otherwise the branded placeholder for its category (UI-11). As today,
  the menu card's text alternative MUST be the dish name, and the cart line's small photo stays
  decorative because the dish name is printed next to it. (The checkout page shows no dish
  photos; this feature doesn't add any.)
- **FR-016**: Uploaded photos MUST be kept as files in a photo folder on permanent storage, outside
  the database, and MUST survive a restart of the site and the deployment of a new version. The
  site MUST NOT start in the staging or production setup when no photo folder is configured, so
  photos are never silently lost. A photo file left over from an earlier database (for example
  after a restore) MUST NOT appear on a newly added dish.
- **FR-017**: The site MUST NOT use or show the name of the uploaded file, and MUST NOT log the
  photo's content.
- **FR-018**: With JavaScript on, choosing a photo MUST show a square preview in the form that
  shows exactly the centre square customers will see (FR-011), without the page moving (UI-9).
  With JavaScript off there is no preview; the saved photo is visible on the Dishes list.

**Mistakes and look (User Story 3)**

- **FR-019**: When anything is wrong, nothing MUST be saved (neither the dish nor the photo); each
  wrong field MUST show its message under it in the danger colour with a red border; the first
  wrong field MUST get focus; and the other typed values MUST stay in the form (UI-10). A chosen
  photo has to be chosen again.
- **FR-020**: The messages MUST be these, word for word, and MUST be written into F5 "When it goes
  wrong" (change C-4):

  | Situation | Message |
  |---|---|
  | Name empty, 1 character, or longer than 80 | "Enter a dish name (2 to 80 characters)." |
  | Name already used by another dish | "A dish with this name already exists." |
  | Description empty, 1 character, or longer than 300 | "Enter a description (2 to 300 characters)." |
  | No category chosen, or an unknown one | "Choose a category." |
  | No portion chosen, or an unknown one | "Choose a portion." |
  | Price wrong | "Enter a price from 0.01 to 10,000.00 with up to 2 decimals." (existing F5 message) |
  | Stock wrong | "Stock must be 0 to 10,000." (existing F5 message) |
  | Photo not a JPG or PNG picture | "Choose a JPG or PNG photo." |
  | Photo larger than 10 MB | "The photo must be 10 MB or smaller." |
  | Dish added | "[name] added." |
  | Photo uploaded or replaced (on the Dishes list) | "Photo saved." |
  | Photo removed | "Photo removed." |

- **FR-021**: The add-dish form, the photo controls and their messages MUST follow UI-1 to UI-12
  (staff page look, 375 px with no sideways scrolling, 44 px tap targets, 48 px inputs, keyboard
  use, reduced motion) and work with JavaScript turned off.
- **FR-022**: Every form in this feature MUST keep CSRF protection (SEC-3).

### Key Entities *(include if feature involves data)*

- **Dish (menu item)**: as today: name, description, category, price (AED), portion, stock,
  shown or hidden. New: it can be created by staff, and its name is unique, ignoring capital
  letters and spaces before and after.
- **Dish photo** (new): the one uploaded photo of a dish: the picture customers receive (always a
  JPEG, also when a PNG was uploaded) and when it was last saved. It belongs to exactly one dish and is deleted
  when replaced or removed. It is a file in the photo folder, named after the dish (FR-016), not a
  database record, so it is backed up with the folder, not with the database. It holds no
  personal data and no hidden details from the original file.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A staff member can add a new dish with a photo taken on a phone in under 2 minutes,
  without help and without using the database.
- **SC-002**: A new visible dish can be found on the menu and ordered by a customer straight
  after it is saved (at the next page load), in 100% of tries.
- **SC-003**: 100% of the wrong inputs in the FR-020 list are refused with their exact message,
  and none of them leaves a dish or photo half-saved.
- **SC-004**: Every photo customers receive is square, at most 150 KB, and contains no location,
  date or camera details; the menu still loads in under 2 seconds with 50 shoppers at once
  (PERF-1).
- **SC-005**: After a restart and after a new deployment, 100% of uploaded photos are still shown,
  each on its own dish. After restoring the database and the photo folder from backups made at
  the same time, every dish shows the photo it had then.
- **SC-006**: Visitors and customers can never add a dish or change a photo: every such attempt
  is refused (0 successes).

## Assumptions

- **New dishes are shown at once by default**: "Show on the menu" is ticked when the form opens;
  staff untick it to prepare a dish before customers see it.
- **No deleting dishes**: hiding is the way to take a dish off the menu, so past orders and
  reports stay correct (R-5, F8). Deleting is not included.
- **Editing the name, description, category or portion of an existing dish is not included**: a
  typo in a new dish is fixed by hiding it and adding it again. (This could be a later item.)
- **Photo types**: JPG and PNG only. Phones in their usual settings, and the camera option in
  phone browsers, give JPG. Other types (WebP, HEIC, GIF) are refused with
  "Choose a JPG or PNG photo." and could be added later.
- **10 MB limit**: large enough for almost every ordinary phone photo, including today's high-resolution phone cameras, while keeping uploads reasonably quick on mobile data.
- **One staff account** (F5): no record of *which* staff member added a dish is needed.
- **The sample photos shipped with the site stay as they are** (UI-11, `CREDITS.md`); an
  uploaded photo only takes their place for its own dish, and removing it brings the sample photo
  back.
- **Photo rights**: staff act for the kitchen, so an uploaded photo counts as approved by the owner
  (C-3). Staff are expected to upload only photos the kitchen may use.
- **Hosting**: the site runs on Railway (`docs/DEPLOY-RAILWAY.md`), where the app's own disk is
  wiped on each deployment. The photo folder is therefore on a Railway **volume** attached to the
  site, set with a new environment variable. The database needs **no upgrade**. Staff (or the
  team) back up the volume together with the database.
- **One running copy of the site**: a Railway service with a volume runs as a single copy, so the
  site itself can make sure that two forms sent at the same moment can't add the same name
  (FR-004) without a database change.
- **No new personal data**: photos show dishes, not people. Staff are asked not to upload photos
  with people in them (PRI-1).
