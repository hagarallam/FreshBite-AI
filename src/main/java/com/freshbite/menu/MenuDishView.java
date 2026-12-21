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
 */
public record MenuDishView(long id, String name, String description, String priceText, boolean soldOut,
        String portionText, String categoryKey, String searchText, boolean shown) {
}
