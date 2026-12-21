package com.freshbite.common;

import java.util.Locale;

/**
 * User-facing messages, word for word from docs/REQUIREMENTS.md (F1 and F2). See the "Exact
 * messages used by this feature" list in specs/001-menu-and-cart/data-model.md.
 */
public final class UserMessages {

    public static final String MENU_EMPTY = "Our menu is being updated. Please check back soon.";
    public static final String SOLD_OUT = "Sold out";
    public static final String CHOOSE_1_TO_20 = "Choose 1 to 20.";
    public static final String ONLY_N_LEFT = "Sorry, only %d left.";
    public static final String NOT_AVAILABLE = "Sorry, %s is not available right now.";
    public static final String CART_EMPTY = "Your cart is empty.";
    public static final String ADDED_TO_CART = "%s added to your cart.";

    private UserMessages() {
    }

    /** "Sorry, only 5 left." (digits are always 0-9, whatever the server language). */
    public static String onlyNLeft(int stockLeft) {
        return String.format(Locale.ROOT, ONLY_N_LEFT, stockLeft);
    }

    /** "Koshari added to your cart." (F2, UI-7) */
    public static String addedToCart(String dishName) {
        return String.format(Locale.ROOT, ADDED_TO_CART, dishName);
    }

    /** "Sorry, Hawawshi is not available right now." */
    public static String notAvailable(String dishName) {
        return String.format(Locale.ROOT, NOT_AVAILABLE, dishName);
    }
}
