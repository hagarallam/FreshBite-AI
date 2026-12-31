package com.freshbite.menu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.cart.CartQuantity;
import com.freshbite.common.AedFormat;
import com.freshbite.common.UserMessages;
import com.freshbite.photo.DishPhotoService;

/**
 * F1 menu rules: only visible dishes, grouped by category in a fixed order, A to Z by name,
 * sold out when stock is 0, and prices read fresh every time (FR-002 to FR-007). Also the search
 * and category rules (data-model.md "MenuFilter" and "Matching").
 */
@Service
public class MenuService {

    /** Longest accepted search text, after trimming (F1). */
    static final int MAX_SEARCH_LENGTH = 100;

    private static final Comparator<MenuItem> BY_NAME =
            Comparator.comparing(MenuItem::getName, String.CASE_INSENSITIVE_ORDER);

    private final MenuItemRepository repository;
    private final DishPhotoService uploadedPhotos;
    private final DishPhotos dishPhotos;

    /** Without uploaded photos: sample photos and placeholders only (used by unit tests). */
    public MenuService(MenuItemRepository repository) {
        this(repository, null, new DishPhotos());
    }

    @Autowired
    public MenuService(MenuItemRepository repository, DishPhotoService uploadedPhotos, DishPhotos dishPhotos) {
        this.repository = repository;
        this.uploadedPhotos = uploadedPhotos;
        this.dishPhotos = dishPhotos == null ? new DishPhotos() : dishPhotos;
    }

    /**
     * Checks the search text and category from the address or a form. Text is trimmed; only spaces
     * is empty; more than 100 characters is refused with "Use up to 100 characters." and then not
     * used. The category is one of the keys "mains", "sandwiches", "desserts", "drinks", exactly;
     * anything else is "All". Special characters are plain text.
     */
    public MenuFilter filter(String q, String category) {
        String typed = q == null ? "" : q;
        String trimmed = typed.strip();
        String error = null;
        if (trimmed.length() > MAX_SEARCH_LENGTH) {
            error = UserMessages.SEARCH_TOO_LONG;
            trimmed = "";
        }
        return new MenuFilter(trimmed, typed, categoryOf(category), error);
    }

    /** The whole menu, with nothing filtered. */
    @Transactional(readOnly = true)
    public MenuView menu() {
        return menu(filter(null, null));
    }

    /** The menu with every visible dish, each marked shown or not by the filter. */
    public MenuView menu(MenuFilter filter) {
        return menu(filter, Map.of());
    }

    /**
     * The menu with every visible dish, each marked shown or not by the filter, and each carrying
     * the visitor's cart numbers (007, FR-001). The numbers are only copied here: how far + may go
     * is worked out by {@code CartService}. A dish with no entry is not in the cart.
     */
    @Transactional(readOnly = true)
    public MenuView menu(MenuFilter filter, Map<Long, CartQuantity> inCart) {
        List<MenuItem> visible = new ArrayList<>(repository.findByActiveTrueOrderByNameAsc());
        // Hidden dishes never appear, even if a caller passes them (FR-005).
        visible.removeIf(item -> !item.isActive());
        visible.sort(BY_NAME);

        // EnumMap keeps categories in their declared (menu) order; empty categories never get a key.
        Map<Category, List<MenuDishView>> byCategory = new EnumMap<>(Category.class);
        int shownCount = 0;
        for (MenuItem item : visible) {
            boolean shown = matches(item, filter);
            if (shown) {
                shownCount++;
            }
            byCategory.computeIfAbsent(item.getCategory(), category -> new ArrayList<>())
                    .add(toView(item, shown, inCart.get(item.getId())));
        }

        List<MenuSection> sections = byCategory.entrySet().stream()
                .map(entry -> new MenuSection(entry.getKey().key(), entry.getKey().displayName(), entry.getValue(),
                        entry.getValue().stream().anyMatch(MenuDishView::shown)))
                .toList();
        boolean empty = sections.isEmpty();
        return new MenuView(sections, filter, shownCount, !empty && shownCount == 0, empty);
    }

    /** data-model.md "Matching": category first, then the text anywhere in "name description". */
    private static boolean matches(MenuItem item, MenuFilter filter) {
        if (filter.category() != null && filter.category() != item.getCategory()) {
            return false;
        }
        return filter.query().isEmpty() || searchText(item).contains(filter.query().toLowerCase(Locale.ROOT));
    }

    private static String searchText(MenuItem item) {
        String description = item.getDescription() == null ? "" : item.getDescription();
        return (item.getName() + " " + description).toLowerCase(Locale.ROOT);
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

    private MenuDishView toView(MenuItem item, boolean shown, CartQuantity inCart) {
        return new MenuDishView(
                item.getId(),
                item.getName(),
                item.getDescription(),
                AedFormat.format(item.getPrice()),
                item.getStock() == 0,
                item.getPortion().text(),
                item.getCategory().key(),
                searchText(item),
                shown,
                inCart == null ? 0 : inCart.quantity(),
                inCart == null ? 0 : inCart.maxQuantity(),
                dishPhotos.resolve(uploadedPhotos == null ? null : uploadedPhotos.url(item.getId()), item.getName()));
    }
}
