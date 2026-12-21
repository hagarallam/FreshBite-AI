package com.freshbite.menu;

import java.util.List;

/**
 * The menu as shown to visitors (data-model.md "MenuView").
 *
 * @param sections   every category with at least one visible dish, in menu order; each holds all its
 *                   visible dishes, in the chosen category or not, so the page script can show them again
 * @param filter     the category used ("All" when the chosen category has no visible dish)
 * @param shownCount number of dishes shown ("1 dish" / "[n] dishes")
 * @param empty      true when no dish is visible at all
 */
public record MenuView(List<MenuSection> sections, MenuFilter filter, int shownCount, boolean empty) {

    public MenuView {
        sections = List.copyOf(sections);
    }
}
