package com.freshbite.menu;

/**
 * One dish as shown on the menu (data-model.md "MenuDishView").
 *
 * @param priceText current stored price, e.g. "65.00 AED"
 * @param soldOut   true when stock is 0: shows "Sold out" and has no Add button
 */
public record MenuDishView(long id, String name, String description, String priceText, boolean soldOut) {
}
