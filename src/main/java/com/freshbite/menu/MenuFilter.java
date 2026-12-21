package com.freshbite.menu;

/**
 * The checked category of the menu (data-model.md "MenuFilter"). A plain record: the rule that fills
 * it lives in {@link MenuService#filter(String)}, the only place that builds one for a request.
 *
 * @param category the chosen category, or {@code null} for "All"
 */
public record MenuFilter(Category category) {

    /** "All": every visible dish is shown. */
    public static final MenuFilter ALL = new MenuFilter(null);

    /** True when nothing narrows the menu: "All". */
    public boolean isEmpty() {
        return category == null;
    }

    /** The category's address key ({@code "mains"}), or {@code ""} for "All". */
    public String categoryKey() {
        return category == null ? "" : category.key();
    }
}
