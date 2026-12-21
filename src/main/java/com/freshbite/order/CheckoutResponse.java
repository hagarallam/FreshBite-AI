package com.freshbite.order;

import java.util.List;
import java.util.Map;

import com.freshbite.cart.CartSummary;

/**
 * The answer to "Place order" sent in the background by static/js/checkout.js
 * (contracts/ui-routes.md "Background request"). Every message is an exact F3/F4 text.
 *
 * @param redirect    where to go next: the order or payment page when placed; "/checkout" when the
 *                    page must be loaded again (an old form)
 * @param message     the first problem, in check order; null when placed
 * @param fieldErrors field ("name", "mobile", "address") → message
 * @param lineErrors  the cart lines that cannot be ordered
 * @param cartEmpty   true when the cart was empty
 * @param cart        after a refusal: the order total and header summary without the refused lines,
 *                    the same numbers the page shows when it is loaded again; null otherwise
 */
public record CheckoutResponse(
        boolean ok,
        String redirect,
        String message,
        Map<String, String> fieldErrors,
        List<LineError> lineErrors,
        boolean cartEmpty,
        CartTotals cart) {

    public record LineError(long dishId, String message) {
    }

    /** The checkout total and the header cart button after a refusal (UI-4). */
    public record CartTotals(String totalText, int itemCount, String itemsText, String label) {

        static CartTotals of(CartSummary summary) {
            return new CartTotals(summary.totalText(), summary.itemCount(), summary.itemsText(), summary.label());
        }
    }

    static CheckoutResponse placed(String redirect) {
        return new CheckoutResponse(true, redirect, null, Map.of(), List.of(), false, null);
    }

    /** 503: card chosen but the provider cannot be reached; nothing was created (FR-029). */
    static CheckoutResponse unavailable(String message) {
        return new CheckoutResponse(false, null, message, Map.of(), List.of(), false, null);
    }

    static CheckoutResponse reload() {
        return new CheckoutResponse(false, "/checkout", null, Map.of(), List.of(), false, null);
    }

    static CheckoutResponse refused(CheckoutErrors errors, CartSummary summary) {
        List<LineError> lines = errors.lines().entrySet().stream()
                .map(e -> new LineError(e.getKey(), e.getValue()))
                .toList();
        return new CheckoutResponse(false, null, errors.firstMessage(), errors.fields(), lines, errors.cartEmpty(),
                CartTotals.of(summary));
    }
}
