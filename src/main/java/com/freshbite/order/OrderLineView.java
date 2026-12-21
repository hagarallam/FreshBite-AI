package com.freshbite.order;

/** One line of an order as the confirmation page shows it, from the copied name and price (R-5). */
public record OrderLineView(String name, int quantity, String unitPriceText, String lineTotalText) {
}
