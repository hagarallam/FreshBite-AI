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
 * sold out when stock is 0, and prices read fresh every time (FR-002 to FR-007). Also the category
 * rule (data-model.md "MenuFilter").
 */
@Service
public class MenuService {

    private static final Comparator<MenuItem> BY_NAME =
            Comparator.comparing(MenuItem::getName, String.CASE_INSENSITIVE_ORDER);

    private final MenuItemRepository repository;

    public MenuService(MenuItemRepository repository) {
        this.repository = repository;
    }

    /**
     * Checks the category from the address or a form. It is one of the keys "mains", "sandwiches",
     * "desserts", "drinks", exactly; anything else is "All".
     */
    public MenuFilter filter(String category) {
        return new MenuFilter(categoryOf(category));
    }

    /** The whole menu, with nothing filtered. */
    @Transactional(readOnly = true)
    public MenuView menu() {
        return menu(MenuFilter.ALL);
    }

    /**
     * The menu with every visible dish, each marked shown or not by the chosen category. A category
     * with no visible dish (an old link, or every dish of it hidden since) shows "All".
     */
    @Transactional(readOnly = true)
    public MenuView menu(MenuFilter filter) {
        List<MenuItem> visible = new ArrayList<>(repository.findByActiveTrueOrderByNameAsc());
        // Hidden dishes never appear, even if a caller passes them (FR-005).
        visible.removeIf(item -> !item.isActive());
        visible.sort(BY_NAME);

        MenuFilter used = filter.category() != null
                && visible.stream().noneMatch(item -> item.getCategory() == filter.category())
                ? MenuFilter.ALL : filter;

        // EnumMap keeps categories in their declared (menu) order; empty categories never get a key.
        Map<Category, List<MenuDishView>> byCategory = new EnumMap<>(Category.class);
        int shownCount = 0;
        for (MenuItem item : visible) {
            boolean shown = used.category() == null || used.category() == item.getCategory();
            if (shown) {
                shownCount++;
            }
            byCategory.computeIfAbsent(item.getCategory(), category -> new ArrayList<>()).add(toView(item, shown));
        }

        List<MenuSection> sections = byCategory.entrySet().stream()
                .map(entry -> new MenuSection(entry.getKey().key(), entry.getKey().displayName(), entry.getValue(),
                        entry.getValue().stream().anyMatch(MenuDishView::shown)))
                .toList();
        return new MenuView(sections, used, shownCount, sections.isEmpty());
    }

    private static Category categoryOf(String key) {
        if (key == null) {
            return null;
        }
        for (Category category : Category.values()) {
            if (category.key().equals(key)) {
                return category;
            }
        }
        return null;
    }

    private static MenuDishView toView(MenuItem item, boolean shown) {
        return new MenuDishView(
                item.getId(),
                item.getName(),
                item.getDescription(),
                AedFormat.format(item.getPrice()),
                item.getStock() == 0,
                item.getPortion().text(),
                item.getCategory().key(),
                shown);
    }
}
