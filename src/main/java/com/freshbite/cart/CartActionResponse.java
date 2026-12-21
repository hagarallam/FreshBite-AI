package com.freshbite.cart;

/**
 * Answer to a cart action sent in the background by static/js/cart.js (UI-7, UI-8). It carries
 * everything the page needs to update itself without a reload. All numbers and texts come from
 * the server (R-1); the browser only shows them.
 *
 * @param ok           true when the action was accepted
 * @param message      the exact F2 message when refused; null when ok
 * @param confirmation "[item] added to your cart." after a successful add; null otherwise
 * @param dishId       the dish the action was about
 * @param summary      the header summary after the action
 * @param line         the cart line after the action; null when the dish is not in the cart
 * @param empty        true when the cart has no lines after the action
 */
public record CartActionResponse(
        boolean ok,
        String message,
        String confirmation,
        long dishId,
        Summary summary,
        Line line,
        boolean empty) {

    /** Header and cart-page totals. */
    public record Summary(int itemCount, String itemsText, String totalText, String label) {

        static Summary of(CartSummary summary) {
            return new Summary(summary.itemCount(), summary.itemsText(), summary.totalText(), summary.label());
        }
    }

    /** One cart line as the cart page shows it. */
    public record Line(int quantity, String lineTotalText, String message, boolean counted, int maxQuantity) {

        static Line of(CartLineView view) {
            return view == null ? null
                    : new Line(view.quantity(), view.lineTotalText(), view.message(), view.counted(),
                            view.maxQuantity());
        }
    }
}
