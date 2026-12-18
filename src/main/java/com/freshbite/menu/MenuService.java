package com.freshbite.menu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.common.AedFormat;

/**
 * F1 menu rules: only visible dishes, grouped by category in a fixed order, A to Z by name,
 * sold out when stock is 0, and prices read fresh every time (FR-002 to FR-007).
 */
@Service
public class MenuService {

    private static final Comparator<MenuItem> BY_NAME =
            Comparator.comparing(MenuItem::getName, String.CASE_INSENSITIVE_ORDER);

    private final MenuItemRepository repository;

    public MenuService(MenuItemRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public MenuView menu() {
        List<MenuItem> visible = new ArrayList<>(repository.findByActiveTrueOrderByNameAsc());
        // Hidden dishes never appear, even if a caller passes them (FR-005).
        visible.removeIf(item -> !item.isActive());
        visible.sort(BY_NAME);

        // EnumMap keeps categories in their declared (menu) order; empty categories never get a key.
        Map<Category, List<MenuDishView>> byCategory = new EnumMap<>(Category.class);
        for (MenuItem item : visible) {
            byCategory.computeIfAbsent(item.getCategory(), category -> new ArrayList<>()).add(toView(item));
        }

        List<MenuSection> sections = byCategory.entrySet().stream()
                .map(entry -> new MenuSection(entry.getKey().displayName(), entry.getValue()))
                .toList();
        return new MenuView(sections, sections.isEmpty());
    }

    private static MenuDishView toView(MenuItem item) {
        return new MenuDishView(
                item.getId(),
                item.getName(),
                item.getDescription(),
                AedFormat.format(item.getPrice()),
                item.getStock() == 0);
    }
}
