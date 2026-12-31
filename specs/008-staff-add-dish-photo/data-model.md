# Data Model: Staff Add New Dishes and Upload Dish Photos

**Feature**: [spec.md](spec.md) · **Research**: [research.md](research.md) · **Date**: 2026-12-29
(revised the same day: photos are files, and the database is not changed)

**No database change.** `menu_item`, `customer`, `customer_order`, `order_line`, `schema.sql` and
`data.sql` all stay exactly as they are, so nothing needs running on the Railway database. Photos
live in a **photo folder** ([R1](research.md), [R2](research.md)).

---

## MenuItem (table `menu_item`): unchanged columns, new way in

Staff can now **create** a dish. The checks happen in `AdminMenuService.add`, before anything is
saved. Spaces before and after are removed (`strip()`) first.

| Form field | Rule | Message (exact, F5) |
|---|---|---|
| Name | 2–80 characters | "Enter a dish name (2 to 80 characters)." |
| Name | no dish (hidden ones too) with the same `lower(trim(name))`. Checked while holding the in-app name lock, so two forms at once can't both pass (research R3) | "A dish with this name already exists." |
| Description | 2–300 characters | "Enter a description (2 to 300 characters)." |
| Category | `MAINS`, `SANDWICHES`, `DESSERTS` or `DRINKS` | "Choose a category." |
| Portion | `PLATE`, `SANDWICH`, `PIECE`, `GLASS` or `BOWL` | "Choose a portion." |
| Price | existing `AdminMenuService.parsePrice` | "Enter a price from 0.01 to 10,000.00 with up to 2 decimals." |
| Stock | existing `AdminMenuService.parseStock` | "Stock must be 0 to 10,000." |
| Show on the menu | ticked (`on`) means visible; missing means hidden | none |
| Photo | optional; see Dish photo | photo messages below |

Characters are counted as Unicode code points after `strip()`. Every message for a wrong field is
shown together; the first wrong field gets focus, in the form's order.

**Lifecycle**: created by staff (or by SQL, as before). Staff edit price, stock and visible, as
before. A dish is **never deleted**: it is hidden.

## Dish photo (a file in the photo folder; no table)

| Thing | Value |
|---|---|
| Folder | `freshbite.photos.dir` = `FRESHBITE_PHOTO_DIR`. On Railway `/data/photos`, on the volume. Locally when empty: a new temporary folder per run (research R2) |
| File name | `{dishId}.jpg`, for example `31.jpg`: at most one per dish (FR-013). Built only from the numeric id, never from the upload's name |
| Content | the finished JPEG only (research R5): square, ≤ 800×800, ≤ 153,600 bytes, no metadata |
| Version | the file's last-modified time in epoch milliseconds, used in the photo address `?v=`. Set explicitly on every save to the later of now and the previous version + 1 ms, so a new photo always gets a new address, even for two saves in the same millisecond |
| Ignored | any other file in the folder (anything not `{digits}.jpg`, for example `.tmp` files left by a crash) |

**What is checked on an upload** (`DishPhotoProcessor`, research R4):

| Check | Refused when | Message (exact, F5) |
|---|---|---|
| Size | more than 10,485,760 bytes (10 MB) | "The photo must be 10 MB or smaller." |
| Kind | first bytes aren't the JPEG or PNG signature, or no file was chosen | "Choose a JPG or PNG photo." |
| Real picture | can't be decoded, width or height outside 1–16,384 px, or an empty file | "Choose a JPG or PNG photo." |

**Lifecycle**:

```
(no file) --upload--> {id}.jpg (version t1) --upload--> {id}.jpg (version t2)   ({id}.jpg.tmp written, then moved over the old one)
{id}.jpg --remove (Yes)--> (no file)                                             (file deleted)
new dish gets id N --> any left-over N.jpg is replaced by its photo or deleted   (research R2)
```

**Start-up rule**: with the `staging` or `prod` profile and `FRESHBITE_PHOTO_DIR` empty, the site
**refuses to start**, with a message naming the variable. If the folder can't be created or
written, start-up fails with a clear message.

## Photo index (in memory, in `DishPhotoService`)

| Field | Meaning |
|---|---|
| `Map<Long, Long>` dishId → version | Built once at start-up from the folder listing. Changed only by `DishPhotoService` after a successful save or remove. Restart after restoring the volume (research R9) |

## Which photo a page shows

For a dish with id `id` and name `name`, `DishPhotos.resolve(id, name, index)` gives:

1. `/dish-photos/{id}?v={version}` when the index has `id`;
2. otherwise the sample photo `DishPhotos.url(name)`, unchanged;
3. otherwise `""`, and the template shows `DishPhotos.placeholder(category)`, unchanged.

New fields in existing views:

| View | New field | Used by |
|---|---|---|
| `MenuDishView` | `photoUrl` (`String`, may be `""`) | `menu.html` (card `img`, `alt` = dish name) |
| `CartLineView` | `photoUrl` | `cart.html` (thumbnail, `alt=""` as today) |
| `StaffDishView` | `photoUrl`, `hasUploadedPhoto`, `photoError` | `admin/fragments.html :: dishCard` |

New view for the add form:

| View | Fields |
|---|---|
| `NewDishForm` | `name`, `description`, `category`, `portion`, `price`, `stock`, `visible` (all typed text, kept on errors); errors map, field → message; `firstError` |

## Backup and restore (operations, not schema)

- **Back up** MySQL (MySQL → Backups) **and** the FreshBite-AI volume (its Backups) at the same time.
- **Restore** both from the same time, then **restart** FreshBite-AI so the photo index is rebuilt.
- **Rollback of this release**: deploy the previous version. The database needs nothing. The photo
  folder can stay (the old version ignores it) or the volume can be removed.
