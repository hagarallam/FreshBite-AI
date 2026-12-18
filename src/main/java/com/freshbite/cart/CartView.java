package com.freshbite.cart;

import java.math.BigDecimal;
import java.util.List;

/**
 * The cart as shown on the cart page (data-model.md "CartView").
 *
 * @param lines     one line per cart entry, in cart order
 * @param itemCount sum of the quantities of counted (OK) lines
 * @param total     sum of the line totals of counted lines
 * @param totalText the total as text, e.g. "160.00 AED"
 * @param empty     true when the cart has no lines: "Your cart is empty."
 */
public record CartView(List<CartLineView> lines, int itemCount, BigDecimal total, String totalText, boolean empty) {

    public CartView {
        lines = List.copyOf(lines);
    }
}
