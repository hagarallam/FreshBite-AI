package com.freshbite.menu;

import java.util.List;

/**
 * One category on the menu.
 *
 * @param name   display name, e.g. "Mains"
 * @param dishes visible dishes in this category, by name A to Z
 */
public record MenuSection(String name, List<MenuDishView> dishes) {

    public MenuSection {
        dishes = List.copyOf(dishes);
    }
}
