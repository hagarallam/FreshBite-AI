package com.freshbite.cart;

/** Status of a cart line, worked out again each time the cart is shown (FR-023). */
public enum LineStatus {
    /** Dish visible, stock above 0, quantity not above stock: counted in the total and header. */
    OK,
    /** Dish hidden or stock 0: "Sorry, [item] is not available right now.", not counted. */
    UNAVAILABLE,
    /** Dish visible but quantity above the stock left: "Sorry, only N left.", not counted. */
    NOT_ENOUGH_STOCK
}
