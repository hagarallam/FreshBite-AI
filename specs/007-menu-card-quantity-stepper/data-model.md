# Data Model: Quantity Buttons on the Dish Card after Add

**Feature**: [spec.md](spec.md) | **Research**: [research.md](research.md)

**Nothing new is stored.** No table, column, index, `data.sql` row or MySQL schema change. The cart
stays in the visitor's session as dish id → quantity (F2). This feature only adds values that are
worked out when a page or answer is drawn.

## Cart line view (`CartLineView`, existing, one new value)

| Field | Type | Rule |
|---|---|---|
| … existing fields … | | unchanged |
| `maxQuantity` | int | **New.** The most this line may hold now: `min(20, stock)` when the dish is visible and its stock is above 0; otherwise 0. Worked out in `CartService` (the owner of the 1-20 and stock rules). |

## Card quantity (`CartQuantity`, new plain record, no rules)

| Field | Type | Meaning |
|---|---|---|
| `quantity` | int | How many of this dish are in the cart (1-20). |
| `maxQuantity` | int | Copied from `CartLineView.maxQuantity`. |

`MenuController` builds `Map<Long, CartQuantity>` from `CartService.view(cart)` and passes it to
`MenuService.menu(filter, inCart)`. A dish that has no entry is not in the cart.

## Menu dish view (`MenuDishView`, existing, two new values)

| Field | Type | Rule |
|---|---|---|
| … existing fields … | | unchanged |
| `cartQuantity` | int | **New.** The quantity in the cart, or 0 when the dish is not in the cart. |
| `maxQuantity` | int | **New.** From `CartQuantity`, or 0 when the dish is not in the cart. |

The card shows:

| Dish state | What the card shows |
|---|---|
| Sold out (`soldOut`) | "Sold out", no Add and no quantity control (FR-013), whatever `cartQuantity` is |
| `cartQuantity` = 0 | "+ Add"; the quantity control is in the page but `hidden` |
| `cartQuantity` ≥ 1 | `− [n] +`; "+ Add" is in the page but `hidden` |
| `cartQuantity` ≥ `maxQuantity` | as above, with `+` greyed out (`disabled` without JavaScript, `aria-disabled` with it) |

A line whose quantity is above the stock now left (status `NOT_ENOUGH_STOCK`) shows its real
quantity with `+` greyed out. Pressing `−` asks for n − 1. If that is still above the stock, the
server answers "Sorry, only N left.", and the visitor can fix it on the cart page as today.

## JSON answer (`CartActionResponse.Line`, existing, one new value)

| Field | Type | Rule |
|---|---|---|
| `quantity`, `lineTotalText`, `message`, `counted` | | unchanged |
| `maxQuantity` | int | **New.** From `CartLineView.maxQuantity`. |

`line` is `null` when the dish is not in the cart after the request (removed, or the Add was
refused). The card then shows "+ Add".

## Card state in the page script (not stored on the server)

| Value | Meaning |
|---|---|
| `confirmed` | The quantity from the last server answer, or from the page as drawn |
| `max` | The `maxQuantity` from the last answer, or from the page |
| `queue` | Taps not yet sent, each +1 or −1, in the order tapped |
| `busy` | A request for this card is on its way |

What the card shows = `confirmed` + the sum of `queue` (plus the request that is on its way).
`+` is ignored while that number is at or above `max`. After a refusal or a network error, `queue`
is emptied and the card shows `confirmed` again (spec FR-014).
