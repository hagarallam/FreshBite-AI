package com.freshbite.admin;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.common.AedFormat;
import com.freshbite.common.DishNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

/**
 * Staff edits of a dish's price, stock and visibility (F5 US4, FR-022 to FR-029; research.md R9):
 * <ul>
 * <li>price: digits with up to 2 decimals, 0.01 to 10,000.00, stored with 2 decimals;</li>
 * <li>stock: a whole number, 0 to 10,000; the typed value replaces the stock (FR-029);</li>
 * <li>visible: VISIBLE or HIDDEN;</li>
 * <li>all or nothing: one wrong value and nothing is saved. The dish row is locked while it is
 * saved, like at checkout, so stock never goes below 0.</li>
 * </ul>
 * Only ASCII digits are accepted, so "٦٥", "1e3", "+5" or "65,50" are refused.
 */
@Service
public class AdminMenuService {

    private static final Logger log = LoggerFactory.getLogger(AdminMenuService.class);

    private static final Pattern PRICE = Pattern.compile("[0-9]{1,5}(\\.[0-9]{1,2})?");
    private static final Pattern STOCK = Pattern.compile("[0-9]{1,5}");
    private static final BigDecimal MIN_PRICE = new BigDecimal("0.01");
    private static final BigDecimal MAX_PRICE = new BigDecimal("10000.00");
    static final int MAX_STOCK = 10_000;

    private final MenuItemRepository dishes;

    public AdminMenuService(MenuItemRepository dishes) {
        this.dishes = dishes;
    }

    /** Every dish, hidden ones included, by category in menu order, then by name. */
    @Transactional(readOnly = true)
    public List<StaffDishCategory> dishesByCategory() {
        return dishesByCategory(null);
    }

    /** The same, with one dish drawn from a refused save: its typed values and messages. */
    @Transactional(readOnly = true)
    public List<StaffDishCategory> dishesByCategory(DishUpdateResult.Invalid refused) {
        Map<Category, List<StaffDishView>> byCategory = new LinkedHashMap<>();
        for (Category category : Category.values()) {
            byCategory.put(category, new ArrayList<>());
        }
        dishes.findAll().stream()
                .sorted(Comparator.comparing(MenuItem::getName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(MenuItem::getId))
                .forEach(dish -> byCategory.get(dish.getCategory()).add(
                        refused != null && refused.dishId() == dish.getId() ? view(dish, refused) : view(dish)));
        List<StaffDishCategory> sections = new ArrayList<>();
        byCategory.forEach((category, list) -> {
            if (!list.isEmpty()) {
                sections.add(new StaffDishCategory(category.displayName(), List.copyOf(list)));
            }
        });
        return sections;
    }

    /**
     * Saves all three values, or nothing.
     *
     * @throws InvalidVisibilityException for a visible value other than VISIBLE or HIDDEN
     * @throws DishNotFoundException for an unknown dish
     */
    @Transactional
    public DishUpdateResult update(long dishId, String priceText, String stockText, String visibleText) {
        boolean visible = parseVisible(visibleText);
        String typedPrice = priceText == null ? "" : priceText;
        String typedStock = stockText == null ? "" : stockText;

        Map<String, String> errors = new LinkedHashMap<>();
        BigDecimal price = parsePrice(typedPrice);
        if (price == null) {
            errors.put("price", UserMessages.PRICE_INVALID);
        }
        Integer stock = parseStock(typedStock);
        if (stock == null) {
            errors.put("stock", UserMessages.STOCK_INVALID);
        }
        if (!errors.isEmpty()) {
            // Nothing is read or written; the dish must still exist for the page to show it.
            dishes.findById(dishId).orElseThrow(DishNotFoundException::new);
            return new DishUpdateResult.Invalid(dishId, Map.copyOf(errors), typedPrice, typedStock, visible);
        }

        List<MenuItem> locked = dishes.findAllByIdInForUpdate(List.of(dishId));
        if (locked.isEmpty()) {
            throw new DishNotFoundException();
        }
        MenuItem dish = locked.get(0);
        dish.setPrice(price);
        dish.setStock(stock);
        dish.setActive(visible);
        log.info("Dish {} updated by staff", dish.getId());
        return new DishUpdateResult.Saved(view(dish));
    }

    /** 0.01 to 10,000.00 with up to 2 decimals, scale 2; null when refused. */
    static BigDecimal parsePrice(String text) {
        String value = text.strip();
        if (!PRICE.matcher(value).matches()) {
            return null;
        }
        BigDecimal price = new BigDecimal(value).setScale(2, RoundingMode.UNNECESSARY);
        return price.compareTo(MIN_PRICE) < 0 || price.compareTo(MAX_PRICE) > 0 ? null : price;
    }

    /** 0 to 10,000; null when refused. */
    static Integer parseStock(String text) {
        String value = text.strip();
        if (!STOCK.matcher(value).matches()) {
            return null;
        }
        int stock = Integer.parseInt(value);
        return stock > MAX_STOCK ? null : stock;
    }

    private static boolean parseVisible(String text) {
        if ("VISIBLE".equals(text)) {
            return true;
        }
        if ("HIDDEN".equals(text)) {
            return false;
        }
        throw new InvalidVisibilityException();
    }

    private static StaffDishView view(MenuItem dish) {
        return new StaffDishView(dish.getId(), dish.getName(), AedFormat.format(dish.getPrice()),
                dish.getPrice().setScale(2, RoundingMode.HALF_UP).toPlainString(), String.valueOf(dish.getStock()),
                dish.isActive(), dish.getStock() <= 0, null, null);
    }

    private static StaffDishView view(MenuItem dish, DishUpdateResult.Invalid refused) {
        return new StaffDishView(dish.getId(), dish.getName(), AedFormat.format(dish.getPrice()),
                refused.typedPrice(), refused.typedStock(), refused.typedVisible(), dish.getStock() <= 0,
                refused.fieldErrors().get("price"), refused.fieldErrors().get("stock"));
    }
}
