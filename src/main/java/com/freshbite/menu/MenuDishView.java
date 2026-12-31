package com.freshbite.menu;

/**
 * One dish as shown on the menu (data-model.md "MenuDishView").
 *
 * @param priceText   current stored price, e.g. "65.00 AED"
 * @param soldOut     true when stock is 0: shows "Sold out" and has no Add button
 * @param portionText what the price buys, e.g. "per plate" (from {@link MenuItem#getPortion()})
 * @param categoryKey the dish's category key, e.g. "mains", for {@code data-category}
 * @param searchText  lower-case "name description", for {@code data-search}
 * @param shown       true when the dish matches the filter; otherwise the card is hidden
 * @param cartQuantity how many are in the visitor's cart; 0 shows "+ Add", 1 or more shows
 *                     "− [n] +" (007 data-model.md {@code MenuDishView.cartQuantity})
 * @param maxQuantity  how far + may go, copied from the cart; 0 when not in the cart
 *                     (007 data-model.md {@code MenuDishView.maxQuantity})
 * @param photoUrl     the uploaded photo, else the sample photo, else "" for the category
 *                     placeholder (008 data-model.md {@code MenuDishView.photoUrl})
 */
public record MenuDishView(long id, String name, String description, String priceText, boolean soldOut,
        String portionText, String categoryKey, String searchText, boolean shown, int cartQuantity,
        int maxQuantity, String photoUrl) {
}
