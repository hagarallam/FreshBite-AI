package com.freshbite.cart;

/**
 * The result of an add, quantity change or remove (data-model.md "Results of cart actions").
 *
 * @param ok      true when the request was accepted (or there was nothing to change)
 * @param message the exact F2 message when refused; null when ok
 * @param dishId  the dish (cart line) the result belongs to; null when the dish was not in the cart
 */
public record CartResult(boolean ok, String message, Long dishId) {

    static CartResult done(long dishId) {
        return new CartResult(true, null, dishId);
    }

    static CartResult nothingToChange() {
        return new CartResult(true, null, null);
    }

    static CartResult refused(String message, long dishId) {
        return new CartResult(false, message, dishId);
    }
}
