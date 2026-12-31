# Quickstart: check "Add a dish" and dish photos end to end

**Feature**: [spec.md](spec.md) · **Routes**: [contracts/admin-dish-routes.md](contracts/admin-dish-routes.md)
· **Data**: [data-model.md](data-model.md)

Commands are for the Windows Command Prompt (cmd). Use a JDK 21 or newer: `mvnw` needs
`JAVA_HOME` to point to it, not to Java 8.

## 0. Test photos you need

Put these in a folder outside the project, for example `C:\fb-photos\`. Don't commit them.

| File | What it is |
|---|---|
| `phone.jpg` | A real phone photo, 4–10 MB, portrait (taller than wide), with location turned on |
| `big.jpg` | Any photo between 10 and 20 MB (for example a high-resolution photo) |
| `huge.jpg` | Any file over 25 MB (rename a large video to `.jpg`) |
| `logo.png` | A PNG with a transparent background |
| `fake.jpg` | A text file renamed to `.jpg` |
| `photo.webp` | Any WebP picture |

## 1. Automated tests

```cmd
mvnw verify
```

Expected: `BUILD SUCCESS`, and the summary line `Tests run: N, Failures: 0, Errors: 0, Skipped: 0`.
Report the real line.

The feature's test classes (see plan.md "Testing") must be in the run, for example:

```cmd
mvnw test -Dtest=DishPhotoProcessorTest,AdminDishAddPageTest,AdminDishPhotoPageTest
```

## 2. Run locally (H2, sample data)

```cmd
mvnw spring-boot:run
```

Open <http://localhost:8080/admin/login>. Use the user `admin` and the password printed once in
the console.

## 3. Add a dish (User Story 1)

| # | Do | Expect |
|---|---|---|
| 3.1 | Dishes → **Add a dish** | The form: Name, Description, Category, Portion, Price (AED), Stock, Photo (optional), Show on the menu (ticked) |
| 3.2 | Name `Hawawshi with Cheese`, a description, Sandwiches, Sandwich, `38.50`, `20`, no photo → **Add dish** | Back on Dishes, at the top: "Hawawshi with Cheese added."; the dish is in Sandwiches, in name order |
| 3.3 | Open <http://localhost:8080/>, search `cheese` | The dish, with the sandwich placeholder picture, `38.50 AED`, "per sandwich", Add |
| 3.4 | Add it to the cart, log in as a customer, order with cash | The order shows the dish name and `38.50 AED` |
| 3.5 | Add another dish with **Show on the menu** unticked | On Dishes with "Hidden"; not on the menu, and not found by search |

## 4. Mistakes (User Story 3)

Send the add form with each value below and check the **exact** message (F5) under the field,
with the other values kept and nothing added:

| Field | Value | Message |
|---|---|---|
| Name | `K` | Enter a dish name (2 to 80 characters). |
| Name | ` koshari ` | A dish with this name already exists. |
| Name | `Fatta` (a hidden sample dish) | A dish with this name already exists. |
| Description | empty | Enter a description (2 to 300 characters). |
| Category | Choose… | Choose a category. |
| Portion | Choose… | Choose a portion. |
| Price | `5.555` | Enter a price from 0.01 to 10,000.00 with up to 2 decimals. |
| Stock | `20000` | Stock must be 0 to 10,000. |
| Photo | `fake.jpg`, `photo.webp` | Choose a JPG or PNG photo. |
| Photo | `big.jpg` | The photo must be 10 MB or smaller. (JavaScript on: at once, before sending) |

Also check:
- **Several wrong fields together**: every message shows, and focus is on the first one.
- **`huge.jpg` with JavaScript off** (browser setting): the "Photo too large" page with the
  message and "Back to Dishes". (Known limit, research R6: above about 25 MB a browser may show
  its own connection error instead.)
- **Two tabs, same new name, press Add dish in both quickly**: one dish is added; the other tab
  shows "A dish with this name already exists."

## 5. Photos (User Story 2)

| # | Do | Expect |
|---|---|---|
| 5.1 | Add a dish with `phone.jpg` | Before saving: a square preview of the middle of the photo, the right way up. After: the menu card shows that square |
| 5.2 | Open the photo address in a new tab (right-click the menu photo → open image) | About 800×800, under 150 KB. Browser dev tools → Network: `image/jpeg`, `Cache-Control: public, max-age=31536000, immutable` |
| 5.3 | Save that image and check its details (Windows: right-click → Properties → Details) | No GPS location, no camera model, no date taken |
| 5.4 | On Dishes, **Upload photo** on the sample dish **Koshari** with `logo.png` | "Photo saved." next to the card, with no page jump; the menu shows the logo on a white background |
| 5.5 | **Remove photo** on Koshari → "Remove the photo of Koshari?" → **No**, then again → **Yes** | No: nothing changes. Yes: "Photo removed.", and the Koshari sample photo is back |
| 5.6 | Remove the photo of the new dish from 5.1 | The sandwich placeholder is back |
| 5.7 | Do 5.4 and 5.5 with **JavaScript off** | The same results by page loads, the question on its own page, and the message at the top of Dishes |

Local runs without `FRESHBITE_PHOTO_DIR` use a new temporary photo folder each run (H2 also starts
empty each run). For the restart test, set a folder: see step 7.

## 6. Look and feel (UI-12)

At **375 px** and **1280 px**:
- Dishes with photos;
- the add form, empty and with errors;
- the remove dialog;
- the JS-off question page;
- the menu with an uploaded photo;
- the 413 page.

Check UI-1 to UI-11: no sideways scrolling, 44 px buttons, 48 px inputs, focus outlines, and no
movement with reduced motion. Chrome Lighthouse Accessibility must be at least 90. Save the
screenshots in `docs/screenshots/` with the names in research R12.

## 7. Photo folder: restart, start-up rule, backup

**Locally**:

1. Start the site with a fixed photo folder and MySQL (no database change is needed):

   ```cmd
   set FRESHBITE_DB_PASSWORD=your-local-password
   set FRESHBITE_PHOTO_DIR=C:\fb-data\photos
   mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
   ```

   Expected: the site starts and the log names the photo folder.
2. Add a dish with a photo, stop and start the site, and reload the menu: the photo is still there
   (SC-005). `C:\fb-data\photos` holds `{id}.jpg`, about 100–150 KB.
3. Start with `-Dspring-boot.run.profiles=mysql,staging` and **without** `FRESHBITE_PHOTO_DIR` (and
   with `FRESHBITE_ADMIN_PASSWORD` set). Expected: the site refuses to start, and the message names
   `FRESHBITE_PHOTO_DIR`.

**On Railway** (after the runbook's new volume step):

4. Check that the deploy log names `/data/photos`. Upload a photo, then **Redeploy**: the photo is
   still there.
5. Back up **MySQL** and the **FreshBite-AI volume** together. Remove the photo, restore both
   backups, then restart FreshBite-AI: the photo is back, on the same dish (SC-005).
6. Run the full smoke test of `docs/DEPLOY-RAILWAY.md` Step 10.
