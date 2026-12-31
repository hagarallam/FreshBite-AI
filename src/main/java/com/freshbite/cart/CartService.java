package com.freshbite.cart;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.common.AedFormat;
import com.freshbite.common.DishNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.DishPhotos;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.photo.DishPhotoService;

/**
 * Every F2 cart rule lives here (FR-008 to FR-018, FR-023).
 *
 * <p>Each add and quantity change is checked on the server in the order of FR-013: (1) the dish is
 * visible and has stock, (2) the new quantity is a whole number from 1 to 20, (3) it is not above
 * the stock left. The cart is changed only after every check passes (FR-014). Adding never
 * reserves or reduces stock (FR-018). Prices and totals always come from the database (FR-011).
 */
@Service
public class CartService {

    static final int MIN_QUANTITY = 1;
    static final int MAX_QUANTITY = 20;

    /** A whole number of at most 9 digits, so parsing it can never overflow. */
    private static final Pattern WHOLE_NUMBER = Pattern.compile("-?[0-9]{1,9}");

    private final MenuItemRepository repository;
    private final DishPhotoService uploadedPhotos;
    private final DishPhotos dishPhotos;

    /** Without uploaded photos: sample photos and placeholders only (used by unit tests). */
    public CartService(MenuItemRepository repository) {
        this(repository, null, new DishPhotos());
    }

    @Autowired
    public CartService(MenuItemRepository repository, DishPhotoService uploadedPhotos, DishPhotos dishPhotos) {
        this.repository = repository;
        this.uploadedPhotos = uploadedPhotos;
        this.dishPhotos = dishPhotos == null ? new DishPhotos() : dishPhotos;
    }

    /** The menu's Add button: adds exactly 1 of the dish. */
    @Transactional(readOnly = true)
    public CartResult addOne(Cart cart, long dishId) {
        MenuItem dish = findDish(dishId);
        synchronized (cart) {
            int newQuantity = cart.quantityOf(dishId) + 1;
            CartResult result = check(dish, newQuantity);
            if (result.ok()) {
                cart.put(dishId, newQuantity);
            }
            return result;
        }
    }

    /** The cart page's quantity box: sets the line to the typed quantity (raw text from the form). */
    @Transactional(readOnly = true)
    public CartResult setQuantity(Cart cart, long dishId, String rawQuantity) {
        MenuItem dish = findDish(dishId);
        synchronized (cart) {
            if (!cart.contains(dishId)) {
                return CartResult.nothingToChange();
            }
            Integer quantity = parseQuantity(rawQuantity);
            CartResult result = check(dish, quantity);
            if (result.ok()) {
                cart.put(dishId, quantity);
            }
            return result;
        }
    }

    /** Removes a line. A dish that is not in the cart changes nothing. */
    @Transactional(readOnly = true)
    public CartResult remove(Cart cart, long dishId) {
        findDish(dishId);
        cart.remove(dishId);
        return CartResult.done(dishId);
    }

    /** Empties the cart once an order has been placed (F3; called after the order is saved). */
    public void empty(Cart cart) {
        cart.clear();
    }

    /**
     * Puts the lines of a cancelled card order back into the cart (F4, FR-030). A returned quantity
     * replaces a smaller one already in the cart and is never added to it; it is capped at 20.
     * Dishes that are now sold out or hidden come back and are shown with the usual marks.
     */
    public void refill(Cart cart, Map<Long, Integer> lines) {
        for (Map.Entry<Long, Integer> line : lines.entrySet()) {
            int quantity = Math.min(MAX_QUANTITY, line.getValue());
            if (quantity > 0 && cart.quantityOf(line.getKey()) < quantity) {
                cart.put(line.getKey(), quantity);
            }
        }
    }

    /** The cart with current prices, line statuses and totals. */
    @Transactional(readOnly = true)
    public CartView view(Cart cart) {
        Map<Long, Integer> lines = cart.lines();
        Map<Long, MenuItem> dishes = new HashMap<>();
        if (!lines.isEmpty()) {
            for (MenuItem dish : repository.findAllById(lines.keySet())) {
                dishes.put(dish.getId(), dish);
            }
        }

        List<CartLineView> views = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        int itemCount = 0;
        for (Map.Entry<Long, Integer> line : lines.entrySet()) {
            MenuItem dish = dishes.get(line.getKey());
            if (dish == null) {
                // Dishes are never deleted in version 1 (F5 only hides them), so this should not
                // happen; such a line is not shown and not counted.
                continue;
            }
            int quantity = line.getValue();
            LineStatus status = statusOf(dish, quantity);
            boolean counted = status == LineStatus.OK;
            BigDecimal lineTotal = dish.getPrice().multiply(BigDecimal.valueOf(quantity));
            if (counted) {
                total = total.add(lineTotal);
                itemCount += quantity;
            }
            views.add(new CartLineView(
                    dish.getId(),
                    dish.getName(),
                    quantity,
                    AedFormat.format(dish.getPrice()),
                    counted ? AedFormat.format(lineTotal) : null,
                    status,
                    messageFor(status, dish),
                    counted,
                    dish.getCategory().displayName(),
                    dish.getPortion().unit(),
                    maxQuantityOf(dish),
                    dishPhotos.resolve(uploadedPhotos == null ? null : uploadedPhotos.url(dish.getId()),
                            dish.getName())));
        }
        return new CartView(views, itemCount, total, AedFormat.format(total), views.isEmpty());
    }

    /** The header summary: "3 items" and "160.00 AED", counting only lines that are OK. */
    @Transactional(readOnly = true)
    public CartSummary summary(Cart cart) {
        CartView view = view(cart);
        String itemsText = view.itemCount() == 1 ? "1 item" : view.itemCount() + " items";
        return new CartSummary(view.itemCount(), itemsText, view.totalText());
    }

    /**
     * How many of this dish a cart line may hold right now (007, FR-006): the F2 limit of 20 or the
     * stock left, whichever is smaller; 0 when the dish is hidden or sold out. The menu card greys
     * out + at this number; every change is still checked by {@link #check}.
     */
    static int maxQuantityOf(MenuItem dish) {
        if (!dish.isActive() || dish.getStock() <= 0) {
            return 0;
        }
        return Math.min(MAX_QUANTITY, dish.getStock());
    }

    private MenuItem findDish(long dishId) {
        return repository.findById(dishId).orElseThrow(DishNotFoundException::new);
    }

    /** The FR-013 checks, in order. A null quantity means the text was not a whole number. */
    private static CartResult check(MenuItem dish, Integer quantity) {
        long dishId = dish.getId();
        if (!dish.isActive() || dish.getStock() <= 0) {
            return CartResult.refused(UserMessages.notAvailable(dish.getName()), dishId);
        }
        if (quantity == null || quantity < MIN_QUANTITY || quantity > MAX_QUANTITY) {
            return CartResult.refused(UserMessages.CHOOSE_1_TO_20, dishId);
        }
        if (quantity > dish.getStock()) {
            return CartResult.refused(UserMessages.onlyNLeft(dish.getStock()), dishId);
        }
        return CartResult.done(dishId);
    }

    /** Spaces around the text are ignored; anything else that is not a whole number gives null. */
    static Integer parseQuantity(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.strip();
        if (!WHOLE_NUMBER.matcher(text).matches()) {
            return null;
        }
        return Integer.parseInt(text);
    }

    private static LineStatus statusOf(MenuItem dish, int quantity) {
        if (!dish.isActive() || dish.getStock() <= 0) {
            return LineStatus.UNAVAILABLE;
        }
        if (quantity > dish.getStock()) {
            return LineStatus.NOT_ENOUGH_STOCK;
        }
        return LineStatus.OK;
    }

    private static String messageFor(LineStatus status, MenuItem dish) {
        return switch (status) {
            case OK -> null;
            case UNAVAILABLE -> UserMessages.notAvailable(dish.getName());
            case NOT_ENOUGH_STOCK -> UserMessages.onlyNLeft(dish.getStock());
        };
    }
}
