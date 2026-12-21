package com.freshbite.menu;

/**
 * The checked search text and category of the menu (data-model.md "MenuFilter"). A plain record:
 * every rule that fills it lives in {@link MenuService#filter(String, String)}, the only place that
 * builds one for a request.
 *
 * @param query    search text after trimming; {@code ""} when empty, only spaces, or refused
 * @param typed    the text as typed, shown again in the search box (escaped by Thymeleaf)
 * @param category the chosen category, or {@code null} for "All"
 * @param error    {@code null}, or "Use up to 100 characters." when the text was refused
 */
public record MenuFilter(String query, String typed, Category category, String error) {

    /** True when nothing narrows the menu: no search text and "All". */
    public boolean isEmpty() {
        return query.isEmpty() && category == null;
    }

    /** The category's address key ({@code "mains"}), or {@code ""} for "All". */
    public String categoryKey() {
        return category == null ? "" : category.key();
    }
}
