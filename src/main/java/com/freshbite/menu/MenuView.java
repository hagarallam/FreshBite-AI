package com.freshbite.menu;

import java.util.List;

/**
 * The menu as shown to visitors (data-model.md "MenuView").
 *
 * @param sections categories in menu order, only those with at least one visible dish
 * @param empty    true when no dish is visible at all
 */
public record MenuView(List<MenuSection> sections, boolean empty) {

    public MenuView {
        sections = List.copyOf(sections);
    }
}
