package com.freshbite.menu;

import java.util.Locale;

/** Menu categories, declared in the order they are shown on the menu (data-model.md "Category"). */
public enum Category {
    MAINS("Mains"),
    SANDWICHES("Sandwiches"),
    DESSERTS("Desserts"),
    DRINKS("Drinks");

    private final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** The key used in addresses and in the page, e.g. {@code "mains"} for {@code /?category=mains}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
