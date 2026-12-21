package com.freshbite.menu;

import java.util.List;

/**
 * One category on the menu (data-model.md "MenuSection").
 *
 * @param key    address key, e.g. "mains"
 * @param name   display name, e.g. "Mains"
 * @param dishes visible dishes in this category, by name A to Z
 * @param shown  false when none of its dishes is in the chosen category: the section is then hidden
 */
public record MenuSection(String key, String name, List<MenuDishView> dishes, boolean shown) {

    public MenuSection {
        dishes = List.copyOf(dishes);
    }
}
