package com.freshbite.menu;

import java.util.List;

/**
 * The menu as shown to visitors (data-model.md "MenuView").
 *
 * @param sections   every category with at least one visible dish, in menu order; each holds all its
 *                   visible dishes, matching or not, so the page script can show them again
 * @param filter     the checked search text and category used
 * @param shownCount number of dishes matching the filter ("1 dish" / "[n] dishes")
 * @param noMatch    true when dishes are visible but none matches the filter
 * @param empty      true when no dish is visible at all; wins over {@code noMatch}
 */
public record MenuView(List<MenuSection> sections, MenuFilter filter, int shownCount, boolean noMatch,
        boolean empty) {

    public MenuView {
        sections = List.copyOf(sections);
    }
}
