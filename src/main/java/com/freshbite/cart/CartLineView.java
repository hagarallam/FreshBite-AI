package com.freshbite.cart;

/**
 * One cart line as shown on the cart page. Name and prices are read from the dish each time.
 *
 * @param lineTotalText price x quantity, e.g. "130.00 AED"; null when the line is not counted
 * @param message       the FR-023 message for a marked line; null when the line is OK
 * @param counted       true when the line counts in the total and the header (status OK)
 * @param category      the dish's category name, e.g. "Mains" (chooses the placeholder picture, UI-11)
 * @param portionUnit   how one portion is served, e.g. "plate", for "65.00 AED / plate" (UI-8,
 *                      data-model.md {@code MenuItem.portion})
 * @param maxQuantity   how many this line may hold now: min(20, stock), 0 when hidden or sold out
 *                      (007 data-model.md {@code CartLineView.maxQuantity}); the menu card greys
 *                      out + at this number
 * @param photoUrl      the uploaded photo, else the sample photo, else "" for the category
 *                      placeholder (008 data-model.md {@code CartLineView.photoUrl})
 */
public record CartLineView(
        long dishId,
        String name,
        int quantity,
        String unitPriceText,
        String lineTotalText,
        LineStatus status,
        String message,
        boolean counted,
        String category,
        String portionUnit,
        int maxQuantity,
        String photoUrl) {
}
