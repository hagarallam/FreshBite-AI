# Data Model: Richer Menu with Search, and Checkout for Logged-in Customers

Builds on `specs/001-menu-and-cart/data-model.md`, `specs/002-checkout-and-payment/data-model.md`
and `specs/004-customer-accounts/data-model.md`. Only changes are listed.

## Stored data

### `menu_item`: one new column

| Column | Type | Rule |
|---|---|---|
| `portion` | `VARCHAR(10) NOT NULL DEFAULT 'PLATE'` | One of `PLATE`, `SANDWICH`, `PIECE`, `GLASS`, `BOWL` (check constraint `chk_menu_item_portion`). Shown as "per plate", "per sandwich", "per piece", "per glass", "per bowl". Not editable by staff. |

Entity: `MenuItem.portion` (`Portion` enum, stored by name as VARCHAR like `category`).
MySQL upgrade and rollback statements: [research R8](research.md#r8-portion-column-sample-dishes-and-the-mysql-upgrade).

### `customer_order`: no column change

- `customer_id` stays nullable, so old guest orders keep no link.
- **New rule**: every order created from now on has `customer_id` set; `OrderService` refuses
  without it.
- `customer_name`, `mobile` and `address` are still copied into the order (taken from the account
  for name and mobile).

### `customer`: no column change

- `default_address` may now also be set from checkout. That happens only when it is empty, the
  customer ticked "Save as my default address", and the order is placed in the same transaction.
- `CustomerAccount.setDefaultAddressIfMissing(String checkedAddress)` returns whether it saved.

## Objects that are not stored

### `MenuFilter` (record, `menu` package)

| Field | Meaning |
|---|---|
| `query` | Search text after trimming, `""` when empty, only spaces, or refused |
| `typed` | The text as typed, for showing it again in the box (escaped by Thymeleaf) |
| `category` | `Category` or `null` for "All". From `?category=` keys `mains`, `sandwiches`, `desserts`, `drinks`; anything else is `null` |
| `error` | `null`, or "Use up to 100 characters." when the trimmed text is longer than 100 characters (then `query` is `""`) |

`MenuService.filter(String q, String category)` is the only place these rules live; it returns a
`MenuFilter`. `MenuController` and the no-JavaScript cart redirect call `MenuService.filter` and never
build a `MenuFilter` themselves (constitution Principle III: rules live in `*Service` classes).

**Matching** (in `MenuService`): a dish matches when the filter's category is null or equals the
dish's category, and (`query` is empty or `(name + " " + description).toLowerCase(Locale.ROOT)`
contains `query.toLowerCase(Locale.ROOT)`). Only visible dishes are considered.

### `MenuView` (changed)

| Field | Meaning |
|---|---|
| `sections` | Every category with at least one visible dish, in order Mains, Sandwiches, Desserts, Drinks. Each holds all its visible dishes. |
| `filter` | The `MenuFilter` used |
| `shownCount` | Number of dishes matching the filter, shown as "1 dish" / "[n] dishes" |
| `noMatch` | `true` when there are visible dishes but none matches; the page then shows `No dishes match "[text]".` and "Clear search" |
| `empty` | `true` when no dish is visible at all ("Our menu is being updated…" wins over `noMatch`) |

### `MenuSection` (changed): `key` (`"mains"`), `name` (`"Mains"`), `dishes`, `shown`. `shown` is
false when none of its dishes match, and the section then gets `hidden`.

### `MenuDishView` (changed)

Adds:
- `categoryKey`;
- `portionText` ("per plate");
- `searchText`: lower-cased "name description", for `data-search`;
- `shown`: matches the filter; if false the card gets `hidden`.

### `CheckoutForm` (changed)

| Field | Rule |
|---|---|
| `address` | 5-300 characters after trimming (existing rule and message) |
| `paymentMethod` | `CASH` or `CARD` (existing) |
| `saveAddress` | `true` only when the box was ticked; ignored when the account already has a default address |
| `checkoutToken` | Existing double-submit guard |

`name` and `mobile` are **removed**. The binder never reads them, even if sent.

### `CheckoutDetails` (unchanged shape)

Built from the account's name and mobile plus the checked address and method.

### `PlaceOrderResult` (changed)

Adds `LoginRequired`: no account, or the account no longer exists. Nothing is locked or written.

### `PaymentService.Prefill` (changed)

After a failed card payment, only `address` is used to refill the form.

### Checkout page model (new attributes)

- `deliveringTo` (name, mobile in the stored international form);
- `showSaveAddress` (`true` when the account has no default address).

`showLoginLine` is removed.

## Sample dishes

28 dishes: 27 visible (Fatta hidden), Hawawshi sold out. Fake stock, AED prices, local runs only.
Final names may change only under the photo-swap rule ([R5](research.md#r5-free-licence-stock-photos)).

| Category | Dish | Price (AED) | Portion | Stock | Notes |
|---|---|---|---|---|---|
| Mains | Koshari | 65.00 | plate | 30 | existing, F1/F2 example |
| Mains | Molokhia with Rice | 55.00 | plate | 12 | existing |
| Mains | Fatta | 70.00 | plate | 8 | existing, **hidden** |
| Mains | Mahshi | 60.00 | plate | 15 | new |
| Mains | Macarona Bechamel | 55.00 | plate | 18 | new |
| Mains | Kofta with Rice | 70.00 | plate | 14 | new |
| Mains | Chicken Shawarma Plate | 65.00 | plate | 20 | new |
| Sandwiches | Hawawshi | 35.00 | sandwich | 0 | existing, **sold out** |
| Sandwiches | Taameya Sandwich | 15.00 | sandwich | 40 | existing |
| Sandwiches | Ful Medames Sandwich | 12.00 | sandwich | 40 | new |
| Sandwiches | Kebda Eskandarani | 20.00 | sandwich | 25 | new |
| Sandwiches | Shawarma Sandwich | 25.00 | sandwich | 30 | new |
| Sandwiches | Sogo' Sandwich | 20.00 | sandwich | 25 | new |
| Sandwiches | Basterma with Egg Sandwich | 22.00 | sandwich | 20 | new |
| Desserts | Basbousa | 30.00 | piece | 20 | existing, F2 example |
| Desserts | Om Ali | 35.00 | bowl | 5 | existing |
| Desserts | Roz bel Laban | 20.00 | bowl | 25 | new |
| Desserts | Konafa | 35.00 | piece | 15 | new |
| Desserts | Qatayef | 30.00 | plate | 15 | new |
| Desserts | Zalabya | 25.00 | plate | 20 | new |
| Desserts | Mahalabiya | 20.00 | bowl | 20 | new |
| Drinks | Karkadeh | 12.00 | glass | 50 | existing |
| Drinks | Sugarcane Juice | 15.00 | glass | 25 | existing |
| Drinks | Tamr Hindi | 12.00 | glass | 40 | new |
| Drinks | Lemon Mint Juice | 15.00 | glass | 30 | new (replaces Sobia under the R5 swap rule: no free-licence photo of the drink itself) |
| Drinks | Mango Juice | 18.00 | glass | 30 | new |
| Drinks | Mint Tea | 10.00 | glass | 50 | new |
| Drinks | Sahlab | 18.00 | glass | 20 | new |

Visible per category: Mains 6, Sandwiches 7, Desserts 7, Drinks 7 (each at least 5, total 27 at
least 24).
