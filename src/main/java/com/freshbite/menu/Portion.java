package com.freshbite.menu;

/**
 * How one portion of a dish is served, shown on the dish card and in the cart: "65.00 AED per plate"
 * (UI-6, specs/006-menu-search-and-login-checkout/data-model.md {@code MenuItem.portion}). Stored by
 * name; staff do not edit it (F5).
 */
public enum Portion {
    PLATE("per plate"),
    SANDWICH("per sandwich"),
    PIECE("per piece"),
    GLASS("per glass"),
    BOWL("per bowl");

    private final String text;

    Portion(String text) {
        this.text = text;
    }

    /** The words shown after the price, e.g. "per plate". */
    public String text() {
        return text;
    }

    /** The unit alone, e.g. "plate", for "65.00 AED / plate" in the cart. */
    public String unit() {
        return text.substring("per ".length());
    }
}
