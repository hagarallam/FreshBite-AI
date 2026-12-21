package com.freshbite.cart;

/**
 * The cart summary in the page header (FR-012, UI-4): a badge with the item count and the total.
 *
 * @param itemCount number of items in counted lines, shown in the badge
 * @param itemsText "0 items", "1 item", "3 items" (counted lines only)
 * @param totalText e.g. "160.00 AED"
 */
public record CartSummary(int itemCount, String itemsText, String totalText) {

    /** Accessible name of the header cart button: "Cart: 3 items · 160.00 AED". */
    public String label() {
        return "Cart: " + itemsText + " · " + totalText;
    }
}
