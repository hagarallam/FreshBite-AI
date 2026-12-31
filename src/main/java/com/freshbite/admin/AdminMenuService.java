package com.freshbite.admin;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.freshbite.common.AedFormat;
import com.freshbite.common.DishNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.DishPhotos;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.menu.Portion;
import com.freshbite.photo.DishPhotoProcessor;
import com.freshbite.photo.DishPhotoService;
import com.freshbite.photo.PhotoCheck;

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
 *
 * <p>Feature 008 adds new dishes ({@link #add}): every field is checked here, with the exact F5
 * messages (specs/008 data-model.md "MenuItem" form-field rules), and dish photos
 * ({@link #uploadPhoto}, {@link #removePhoto}; research.md R10).
 */
@Service
public class AdminMenuService {

    private static final Logger log = LoggerFactory.getLogger(AdminMenuService.class);

    private static final Pattern PRICE = Pattern.compile("[0-9]{1,5}(\\.[0-9]{1,2})?");
    private static final Pattern STOCK = Pattern.compile("[0-9]{1,5}");
    private static final BigDecimal MIN_PRICE = new BigDecimal("0.01");
    private static final BigDecimal MAX_PRICE = new BigDecimal("10000.00");
    static final int MAX_STOCK = 10_000;
    static final int NAME_MIN = 2;
    static final int NAME_MAX = 80;
    static final int DESCRIPTION_MIN = 2;
    static final int DESCRIPTION_MAX = 300;

    private final MenuItemRepository dishes;
    private final TransactionTemplate transactions;
    private final DishPhotoService photos;
    private final DishPhotoProcessor processor;
    private final DishPhotos dishPhotos;

    /**
     * Held from the name check until the new dish is committed, so two forms with the same name
     * are handled one after the other. Enough for one running copy of the site (research.md R3).
     */
    private final ReentrantLock addLock = new ReentrantLock();

    public AdminMenuService(MenuItemRepository dishes, PlatformTransactionManager transactionManager,
            DishPhotoService photos, DishPhotoProcessor processor, DishPhotos dishPhotos) {
        this.dishes = dishes;
        this.transactions = new TransactionTemplate(transactionManager);
        this.photos = photos;
        this.processor = processor;
        this.dishPhotos = dishPhotos;
    }

    /** Every dish, hidden ones included, by category in menu order, then by name. */
    @Transactional(readOnly = true)
    public List<StaffDishCategory> dishesByCategory() {
        return dishesByCategory((DishUpdateResult.Invalid) null);
    }

    /** The same, with one dish drawn from a refused save: its typed values and messages. */
    @Transactional(readOnly = true)
    public List<StaffDishCategory> dishesByCategory(DishUpdateResult.Invalid refused) {
        return sections(dish -> refused != null && refused.dishId() == dish.getId()
                ? view(dish, refused) : view(dish));
    }

    /** The same, with a refused plain-form photo upload: its message under that card's Photo field. */
    @Transactional(readOnly = true)
    public List<StaffDishCategory> dishesByCategory(PhotoChangeResult refusedPhoto) {
        return sections(dish -> refusedPhoto.dishId() == dish.getId()
                ? view(dish).withPhotoError(refusedPhoto.error()) : view(dish));
    }

    private List<StaffDishCategory> sections(Function<MenuItem, StaffDishView> toView) {
        Map<Category, List<StaffDishView>> byCategory = new LinkedHashMap<>();
        for (Category category : Category.values()) {
            byCategory.put(category, new ArrayList<>());
        }
        dishes.findAll().stream()
                .sorted(Comparator.comparing(MenuItem::getName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(MenuItem::getId))
                .forEach(dish -> byCategory.get(dish.getCategory()).add(toView.apply(dish)));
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

    /** Adds a new dish without a photo. */
    public AddDishResult add(NewDishForm form) {
        return add(form, null);
    }

    /**
     * Adds a new dish when every field is right; otherwise saves nothing and returns the form with
     * every message (FR-003 to FR-005, FR-019). Not {@code @Transactional}: the transaction runs
     * inside the add lock, so the lock is released only after the commit.
     *
     * <p>The optional photo (research.md R10): it is checked and made small before the transaction;
     * no file or an empty file part means no photo, with no message. Inside the transaction the dish
     * is inserted, any file left over for its new id is deleted, and the photo is written. If the
     * transaction rolls back, the written file is deleted; the photo's address appears only after
     * the commit.
     */
    public AddDishResult add(NewDishForm form, MultipartFile photo) {
        byte[] jpeg = null;
        if (photo != null && !photo.isEmpty()) {
            PhotoCheck check = check(photo);
            if (check instanceof PhotoCheck.Accepted accepted) {
                jpeg = accepted.jpeg();
            } else {
                form.reject("photo", ((PhotoCheck.Refused) check).message());
            }
        }
        byte[] photoToSave = jpeg;
        String name = form.getName().strip();
        String description = form.getDescription().strip();
        boolean nameLengthOk = between(name, NAME_MIN, NAME_MAX);
        if (!nameLengthOk) {
            form.reject("name", UserMessages.DISH_NAME_INVALID);
        }
        if (!between(description, DESCRIPTION_MIN, DESCRIPTION_MAX)) {
            form.reject("description", UserMessages.DISH_DESCRIPTION_INVALID);
        }
        Category category = enumValue(Category.class, form.getCategory());
        if (category == null) {
            form.reject("category", UserMessages.CHOOSE_CATEGORY);
        }
        Portion portion = enumValue(Portion.class, form.getPortion());
        if (portion == null) {
            form.reject("portion", UserMessages.CHOOSE_PORTION);
        }
        BigDecimal price = parsePrice(form.getPrice());
        if (price == null) {
            form.reject("price", UserMessages.PRICE_INVALID);
        }
        Integer stock = parseStock(form.getStock());
        if (stock == null) {
            form.reject("stock", UserMessages.STOCK_INVALID);
        }

        addLock.lock();
        try {
            return transactions.execute(status -> {
                if (nameLengthOk && dishes.existsSameName(name.toLowerCase(Locale.ROOT))) {
                    form.reject("name", UserMessages.DISH_NAME_TAKEN);
                }
                if (form.hasErrors()) {
                    return new AddDishResult.Invalid(form);
                }
                MenuItem dish = dishes.save(new MenuItem(name, description, category, price, stock,
                        form.isVisible(), portion));
                long id = dish.getId();
                long[] version = {0};
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int completion) {
                        if (completion != STATUS_COMMITTED) {
                            photos.discard(id);
                        } else if (photoToSave != null) {
                            photos.publish(id, version[0]);
                        }
                    }
                });
                photos.clearLeftover(id);
                if (photoToSave != null) {
                    version[0] = photos.write(id, photoToSave);
                }
                log.info("Dish {} added by staff", id);
                return new AddDishResult.Added(id, dish.getName());
            });
        } finally {
            addLock.unlock();
        }
    }

    /**
     * Uploads or replaces the photo of a dish (FR-010 to FR-013). A refused file changes nothing.
     *
     * @throws DishNotFoundException for an unknown dish
     * @throws com.freshbite.photo.PhotoStorageException when the folder can't be written
     */
    public PhotoChangeResult uploadPhoto(long dishId, MultipartFile photo) {
        MenuItem dish = dishes.findById(dishId).orElseThrow(DishNotFoundException::new);
        PhotoCheck check = photo == null || photo.isEmpty()
                ? new PhotoCheck.Refused(UserMessages.PHOTO_TYPE_INVALID)
                : check(photo);
        if (check instanceof PhotoCheck.Refused refused) {
            return new PhotoChangeResult(dishId, null, photos.url(dishId) != null, null, refused.message());
        }
        byte[] jpeg = ((PhotoCheck.Accepted) check).jpeg();
        photos.save(dishId, jpeg);
        log.info("Photo of dish {} saved by staff ({} bytes)", dishId, jpeg.length);
        return new PhotoChangeResult(dishId, photoUrl(dish), true, UserMessages.PHOTO_SAVED, null);
    }

    /**
     * Removes the uploaded photo of a dish; the sample photo or the placeholder is shown again. With
     * no uploaded photo nothing changes and there is no message.
     *
     * @throws DishNotFoundException for an unknown dish
     */
    public PhotoChangeResult removePhoto(long dishId) {
        MenuItem dish = dishes.findById(dishId).orElseThrow(DishNotFoundException::new);
        boolean removed = photos.remove(dishId);
        if (removed) {
            log.info("Photo of dish {} removed by staff", dishId);
        }
        return new PhotoChangeResult(dishId, photoUrl(dish), false, removed ? UserMessages.PHOTO_REMOVED : null,
                null);
    }

    /**
     * "Remove the photo of [item]?" for the question page; empty when the dish has no uploaded photo.
     *
     * @throws DishNotFoundException for an unknown dish
     */
    public Optional<String> removePhotoQuestion(long dishId) {
        MenuItem dish = dishes.findById(dishId).orElseThrow(DishNotFoundException::new);
        return photos.url(dishId) == null ? Optional.empty()
                : Optional.of(UserMessages.removePhotoQuestion(dish.getName()));
    }

    /** Size first (without reading a too-large file), then the picture itself. */
    private PhotoCheck check(MultipartFile photo) {
        if (DishPhotoProcessor.tooLarge(photo.getSize())) {
            return new PhotoCheck.Refused(UserMessages.PHOTO_TOO_LARGE);
        }
        try {
            return processor.process(photo.getBytes());
        } catch (IOException e) {
            return new PhotoCheck.Refused(UserMessages.PHOTO_TYPE_INVALID);
        }
    }

    /** The uploaded photo, else the sample photo, else "". */
    private String photoUrl(MenuItem dish) {
        return dishPhotos.resolve(photos.url(dish.getId()), dish.getName());
    }

    /** Length in characters as the reader sees them (Unicode code points), after strip(). */
    private static boolean between(String text, int min, int max) {
        int length = text.codePointCount(0, text.length());
        return length >= min && length <= max;
    }

    /** The enum constant with exactly this name ("MAINS", "PLATE"); null for anything else. */
    private static <E extends Enum<E>> E enumValue(Class<E> type, String text) {
        for (E value : type.getEnumConstants()) {
            if (value.name().equals(text)) {
                return value;
            }
        }
        return null;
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

    private StaffDishView view(MenuItem dish) {
        return new StaffDishView(dish.getId(), dish.getName(), AedFormat.format(dish.getPrice()),
                dish.getPrice().setScale(2, RoundingMode.HALF_UP).toPlainString(), String.valueOf(dish.getStock()),
                dish.isActive(), dish.getStock() <= 0, null, null, photoUrl(dish),
                dishPhotos.placeholder(dish.getCategory().displayName()), photos.url(dish.getId()) != null, null);
    }

    private StaffDishView view(MenuItem dish, DishUpdateResult.Invalid refused) {
        return new StaffDishView(dish.getId(), dish.getName(), AedFormat.format(dish.getPrice()),
                refused.typedPrice(), refused.typedStock(), refused.typedVisible(), dish.getStock() <= 0,
                refused.fieldErrors().get("price"), refused.fieldErrors().get("stock"), photoUrl(dish),
                dishPhotos.placeholder(dish.getCategory().displayName()), photos.url(dish.getId()) != null, null);
    }
}
