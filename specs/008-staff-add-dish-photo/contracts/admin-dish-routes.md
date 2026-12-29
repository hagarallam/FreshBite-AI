# UI Contract: Add a dish and dish photos (F5, shown on F1 and F2)

**Date**: 2026-12-29 | **Plan**: [../plan.md](../plan.md) | **Builds on**:
[003 admin-routes](../../003-staff-admin/contracts/admin-routes.md) (its "Rules for every staff
route" apply here unchanged: CSRF, the two ways in, the access table, `Cache-Control: no-store`)

✱ marks a message that must match `docs/REQUIREMENTS.md` F5 word for word.

## Routes

| Method | Path | Parameters (only these are read) | Result |
|---|---|---|---|
| GET | `/admin/dishes/new` | none | 200, the add-dish form, empty, "Show on the menu" ticked |
| POST | `/admin/dishes/new` | multipart: `name`, `description`, `category`, `portion`, `price`, `stock`, `visible`, `photo` (file, optional) | see "Add a dish" |
| POST | `/admin/dishes/{dishId}/photo` | multipart: `photo` (file) | see "Upload or replace a photo" |
| GET | `/admin/dishes/{dishId}/photo/remove` | none | 200, the question page ✱ `Remove the photo of [item]?` with "Yes" and "No". A dish without an uploaded photo → `303` to `/admin/dishes` |
| POST | `/admin/dishes/{dishId}/photo/remove` | none | see "Remove a photo" |
| GET | `/dish-photos/{dishId}` | `v` (version, optional) | **public**; see "Serving a photo" |

- `dishId`: 1 to 18 digits, as today. Anything else, or an unknown dish → 404 (page) or
  `404 {"ok":false}` (fetch).
- `GET /admin/dishes` (existing) gains: an "Add a dish" button (link to `/admin/dishes/new`) at the
  top; a status box for flash messages; and on every dish card the photo block below.

## Add a dish (`/admin/dishes/new`)

**Form** (`enctype="multipart/form-data"`, `novalidate`, one column, labels above the fields):

| Field | Element | Label | Notes |
|---|---|---|---|
| `name` | `<input type="text" id="dish-name" maxlength="200" autocomplete="off">` | Name | |
| `description` | `<textarea id="dish-description" rows="3" maxlength="600">` | Description | |
| `category` | `<select id="dish-category">`: "" "Choose…", `MAINS` "Mains", `SANDWICHES` "Sandwiches", `DESSERTS` "Desserts", `DRINKS` "Drinks" | Category | |
| `portion` | `<select id="dish-portion">`: "" "Choose…", `PLATE` "Plate", `SANDWICH` "Sandwich", `PIECE` "Piece", `GLASS` "Glass", `BOWL` "Bowl" | Portion | |
| `price` | `<input type="text" inputmode="decimal" id="dish-price">` | Price (AED) | as on Dishes |
| `stock` | `<input type="text" inputmode="numeric" id="dish-stock">` | Stock | as on Dishes |
| `photo` | `<input type="file" id="dish-photo" accept="image/jpeg,image/png">` + square preview box | Photo (optional) | hint "JPG or PNG, up to 10 MB" |
| `visible` | `<input type="checkbox" id="dish-visible" value="on" checked>` | Show on the menu | |

- **Buttons**: "Add dish" (pill, primary), which shows "Adding…" and is disabled while busy; and
  "Cancel", a quiet link back to `/admin/dishes`.
- **Field length limits**: the `maxlength` values are higher than the rules on purpose, so the
  server sees what was typed and gives the message.

**Answers** (this page is a plain form post, with or without JavaScript; with JavaScript the
script only adds the preview, the size check and the busy state):

| Case | Answer |
|---|---|
| All valid | `303` to `/admin/dishes`; flash ✱ `[name] added.` in the status box at the top; the dish is in its category |
| Wrong input | `200`, the form drawn again: the ✱ message under each wrong field (`field__error`, `role="alert"`), `aria-invalid="true"`, `aria-describedby`, a red border; `autofocus` on the first wrong field; the typed values kept; the file field empty. Nothing saved |
| Unknown `category`, `portion` or `visible` value | treated as wrong input (✱ `Choose a category.` / ✱ `Choose a portion.`); a `visible` other than `on` or missing means hidden |
| File 10–20 MB | as "Wrong input", with ✱ `The photo must be 10 MB or smaller.` |
| Request over 21 MB | `413`, the friendly page `error/413.html`: heading "Photo too large", ✱ `The photo must be 10 MB or smaller.`, link "Back to Dishes" (research R6) |
| Without the CSRF token | `403` friendly page; nothing saved |

## Upload or replace a photo (`POST /admin/dishes/{dishId}/photo`)

**On each dish card** (`admin/fragments.html :: dishCard`), above the price form:
- a square photo (96 px), `alt=""` because the card heading already names the dish;
- a form (`enctype="multipart/form-data"`, `data-photo-form`) with:
  - `<input type="file" name="photo" id="photo-{id}" accept="image/jpeg,image/png">`, label
    "Photo";
  - the button "Upload photo" (busy text "Uploading…");
  - a message box `data-photo-message`;
- the link "Remove photo" (`href="/admin/dishes/{id}/photo/remove"`, `data-photo-remove`), only when
  the dish has an uploaded photo.

| Way in | Success | Wrong file |
|---|---|---|
| fetch | `200 {"ok":true,"dishId":4,"photoUrl":"/dish-photos/4?v=1767000000000","hasUploadedPhoto":true,"message":"✱ Photo saved."}`; the script swaps the image, shows "Remove photo" and the message; focus stays on the button | `422 {"ok":false,"dishId":4,"fieldErrors":{"photo":"✱ …"}}`; nothing changed |
| plain | `303` to `/admin/dishes`; flash ✱ `Photo saved.` | `200`, Dishes drawn again with the message under that card's Photo field and `autofocus` on it |

- **No file chosen** → ✱ `Choose a JPG or PNG photo.`
- **Before sending** (JavaScript on), the script refuses a file over 10,485,760 bytes with
  ✱ `The photo must be 10 MB or smaller.` and sends nothing.

## Remove a photo (`/admin/dishes/{dishId}/photo/remove`)

- **JavaScript on with `<dialog>` support**: "Remove photo" opens a dialog with the title
  ✱ `Remove the photo of [item]?` and the buttons "Yes" and "No", the same pattern as the
  cancel-order dialog.
  - "Yes" sends a fetch POST:
    `200 {"ok":true,"dishId":4,"photoUrl":"/images/dishes/koshari.jpg","hasUploadedPhoto":false,"message":"✱ Photo removed."}`.
    `photoUrl` is the sample photo or `""`; the script then shows the category placeholder.
  - "No" (or Escape) closes the dialog and changes nothing; focus goes back to the link.
- **Otherwise**: the link opens the GET question page.
  - "Yes" is a form that POSTs → `303` to `/admin/dishes`, flash ✱ `Photo removed.`
  - "No" is a link back to `/admin/dishes`.
- **A dish without an uploaded photo**: POST → `303` to `/admin/dishes` (fetch: `200` with
  `hasUploadedPhoto:false`); nothing changes, and there is no message.

## Serving a photo (`GET /dish-photos/{dishId}`)

| Case | Answer |
|---|---|
| A photo exists, and `v` equals its version | `200`, `Content-Type: image/jpeg`, `Cache-Control: public, max-age=31536000, immutable`, `X-Content-Type-Options: nosniff`, the JPEG bytes |
| A photo exists, and `v` is missing or different | `200`, the same bytes, `Cache-Control: no-cache` |
| No uploaded photo, unknown dish, or `dishId` not a number | `404` friendly page |
| Any method other than GET or HEAD | refused (`403`/`405`), as on any other non-public address |

The **version** `v` is the photo file's last-modified time in epoch milliseconds, set on every
save to the later of now and the previous version + 1 ms, so every new upload gets a new address ([data-model.md](../data-model.md)). The address is public, with no
login, like the menu. It serves only the stored JPEG; nothing
from the upload is passed through.

## Where the photo address is used

| Page | Element | Address |
|---|---|---|
| Menu card (and search results) | `img.dish-card__photo`, `alt` = dish name | `MenuDishView.photoUrl`, else the category placeholder |
| Cart line | `img.cart-line__thumb`, `alt=""` | `CartLineView.photoUrl`, else the category placeholder |
| Staff Dishes card | `img.dish-admin__photo`, `alt=""` | `StaffDishView.photoUrl`, else the category placeholder |

## Words used on these pages (exact)

- **Dishes page**: "Add a dish", "Photo", "Upload photo", "Uploading…", "Remove photo".
- **Add form**: "Add a dish" (h1), "Name", "Description", "Category", "Portion", "Price (AED)",
  "Stock", "Photo (optional)", "JPG or PNG, up to 10 MB", "Show on the menu", "Choose…",
  "Add dish", "Adding…", "Cancel".
- **Dialog and question page**: "Yes", "No".
- **413 page**: "Photo too large", "Back to Dishes".
- **Messages**: see `docs/REQUIREMENTS.md` F5 "When it goes wrong" (✱ above).
