package com.freshbite.menu;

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
}
