package com.freshbite.cart;

/**
 * The cart summary in the page header: "Cart: 3 items · 160.00 AED" (FR-012).
 *
 * @param itemsText "0 items", "1 item", "3 items" (counted lines only)
 * @param totalText e.g. "160.00 AED"
 */
public record CartSummary(String itemsText, String totalText) {
}
