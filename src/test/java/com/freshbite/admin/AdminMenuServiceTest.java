package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.common.DishNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuDishView;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.menu.MenuService;
import com.freshbite.order.CheckoutForm;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PlaceOrderResult;

/** Staff dish edits (F5 FR-022 to FR-029; data-model.md "Entity: MenuItem" and "Examples"). */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Staff dish edits: price, stock and visible, all or nothing (F5)")
class AdminMenuServiceTest {

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private AdminMenuService service;

    @Autowired
    private MenuService menuService;

    @Autowired
    private CartService cartService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    private StaffFixtures fx;
    private MenuItem koshari;

    @BeforeEach
    void setUp() {
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
        koshari = fx.dish("Koshari", "65.00", 12);
    }

    private DishUpdateResult save(String price, String stock, String visible) {
        return service.update(koshari.getId(), price, stock, visible);
    }

    @ParameterizedTest(name = "price \"{0}\" is saved as {1}")
    @CsvSource(delimiter = '|', value = {
            "65|65.00", "65.5|65.50", "65.50|65.50", "' 65.50 '|65.50", "0.01|0.01", "10000|10000.00",
            "10000.00|10000.00"})
    @DisplayName("Good prices are saved with 2 decimals")
    void goodPrices(String typed, String stored) {
        assertThat(save(typed, "12", "VISIBLE")).isInstanceOf(DishUpdateResult.Saved.class);
        assertThat(fx.reload(koshari).getPrice()).isEqualByComparingTo(stored);
        assertThat(fx.reload(koshari).getPrice().scale()).isEqualTo(2);
    }

    @ParameterizedTest(name = "price \"{0}\" is refused")
    @ValueSource(strings = {"0", "0.00", "-5", "5.555", "10000.01", "10,000.00", "65,50", "1e3", "6 5", "٦٥", "", "+5",
            "٥", "abc"})
    @DisplayName("Wrong prices give \"Enter a price from 0.01 to 10,000.00 with up to 2 decimals.\" and nothing is saved")
    void wrongPrices(String typed) {
        DishUpdateResult result = save(typed, "3", "HIDDEN");

        assertThat(result).isInstanceOf(DishUpdateResult.Invalid.class);
        DishUpdateResult.Invalid invalid = (DishUpdateResult.Invalid) result;
        assertThat(invalid.fieldErrors()).containsEntry("price", UserMessages.PRICE_INVALID).doesNotContainKey("stock");
        assertThat(invalid.typedPrice()).isEqualTo(typed);
        assertThat(invalid.typedStock()).isEqualTo("3");
        MenuItem after = fx.reload(koshari);
        assertThat(after.getPrice()).isEqualByComparingTo("65.00");
        assertThat(after.getStock()).isEqualTo(12);
        assertThat(after.isActive()).isTrue();
    }

    @ParameterizedTest(name = "stock \"{0}\" is saved as {1}")
    @CsvSource(delimiter = '|', value = {"0|0", "10000|10000", "' 12 '|12"})
    @DisplayName("Good stock values are saved")
    void goodStock(String typed, int stored) {
        assertThat(save("65.00", typed, "VISIBLE")).isInstanceOf(DishUpdateResult.Saved.class);
        assertThat(fx.stock(koshari)).isEqualTo(stored);
    }

    @ParameterizedTest(name = "stock \"{0}\" is refused")
    @ValueSource(strings = {"-1", "20000", "10001", "5.5", "5.0", "abc", "1 2", "", "+5", "٥"})
    @DisplayName("Wrong stock gives \"Stock must be 0 to 10,000.\" and nothing is saved")
    void wrongStock(String typed) {
        DishUpdateResult result = save("70.00", typed, "VISIBLE");

        assertThat(result).isInstanceOf(DishUpdateResult.Invalid.class);
        assertThat(((DishUpdateResult.Invalid) result).fieldErrors())
                .containsEntry("stock", UserMessages.STOCK_INVALID).doesNotContainKey("price");
        assertThat(fx.reload(koshari).getPrice()).isEqualByComparingTo("65.00");
        assertThat(fx.stock(koshari)).isEqualTo(12);
    }

    @Test
    @DisplayName("Both wrong: both messages, nothing saved")
    void bothWrong() {
        DishUpdateResult result = save("0", "-1", "VISIBLE");

        assertThat(((DishUpdateResult.Invalid) result).fieldErrors())
                .containsEntry("price", UserMessages.PRICE_INVALID)
                .containsEntry("stock", UserMessages.STOCK_INVALID);
        assertThat(fx.stock(koshari)).isEqualTo(12);
    }

    @Test
    @DisplayName("Missing price and stock are wrong values, not an error page")
    void missingValues() {
        DishUpdateResult result = service.update(koshari.getId(), null, null, "VISIBLE");
        assertThat(((DishUpdateResult.Invalid) result).fieldErrors()).containsOnlyKeys("price", "stock");
    }

    @Test
    @DisplayName("VISIBLE and HIDDEN are saved; BANANA is refused and nothing is saved")
    void visibility() {
        save("65.00", "12", "HIDDEN");
        assertThat(fx.reload(koshari).isActive()).isFalse();
        save("65.00", "12", "VISIBLE");
        assertThat(fx.reload(koshari).isActive()).isTrue();

        assertThatThrownBy(() -> save("70.00", "3", "BANANA")).isInstanceOf(InvalidVisibilityException.class);
        assertThatThrownBy(() -> save("70.00", "3", null)).isInstanceOf(InvalidVisibilityException.class);
        assertThatThrownBy(() -> save("70.00", "3", "visible")).isInstanceOf(InvalidVisibilityException.class);
        assertThat(fx.reload(koshari).getPrice()).isEqualByComparingTo("65.00");
        assertThat(fx.stock(koshari)).isEqualTo(12);
    }

    @Test
    @DisplayName("Stock 0 shows the dish as sold out on the menu")
    void stockZeroSoldOut() {
        save("65.00", "0", "VISIBLE");

        MenuDishView dish = menuService.menu().sections().get(0).dishes().get(0);
        assertThat(dish.soldOut()).isTrue();
    }

    @Test
    @DisplayName("Hidden: gone from the menu, and a cart holding it marks the line per F2")
    void hiddenLeavesMenu() {
        Cart cart = new Cart();
        cartService.addOne(cart, koshari.getId());

        save("65.00", "12", "HIDDEN");

        assertThat(menuService.menu().sections()).flatExtracting(s -> s.dishes()).isEmpty();
        assertThat(cartService.view(cart).lines().get(0).message())
                .isEqualTo(UserMessages.notAvailable("Koshari"));
    }

    @Test
    @DisplayName("A new price is used by the menu and the cart; an order placed before keeps 65.00")
    void newPriceUsed() {
        CustomerOrder before = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        Cart cart = new Cart();
        cartService.addOne(cart, koshari.getId());

        save("70", "12", "VISIBLE");

        assertThat(menuService.menu().sections().get(0).dishes().get(0).priceText()).isEqualTo("70.00 AED");
        assertThat(cartService.view(cart).totalText()).isEqualTo("70.00 AED");
        assertThat(fx.reload(before).getTotal()).isEqualByComparingTo("65.00");
    }

    @Test
    @DisplayName("Typed stock is final: 5 left, an order for 2, then staff save 10 -> stock is 10")
    void typedStockIsFinal() {
        save("65.00", "5", "VISIBLE");
        Cart cart = new Cart();
        cartService.addOne(cart, koshari.getId());
        cartService.addOne(cart, koshari.getId());
        assertThat(orderService.placeOrder(cart, new CheckoutForm("Flat 4, Dubai", "CASH"),
                null, AccountFixtures.buyer(accounts)))
                .isInstanceOf(PlaceOrderResult.Placed.class);
        assertThat(fx.stock(koshari)).isEqualTo(3);

        save("65.00", "10", "VISIBLE");

        assertThat(fx.stock(koshari)).isEqualTo(10);
    }

    @Test
    @DisplayName("Stock saved lower than a cart: 5 Om Ali in a cart, staff save 3 -> \"Sorry, only 3 left.\"")
    void lowerThanCart() {
        MenuItem omAli = fx.dish("Om Ali", "35.00", 10);
        Cart cart = new Cart();
        for (int i = 0; i < 5; i++) {
            cartService.addOne(cart, omAli.getId());
        }

        service.update(omAli.getId(), "35.00", "3", "VISIBLE");

        assertThat(cartService.view(cart).lines().get(0).message()).isEqualTo(UserMessages.onlyNLeft(3));
    }

    @Test
    @DisplayName("An unknown dish id is \"not found\"")
    void unknownDish() {
        assertThatThrownBy(() -> service.update(999_999L, "65.00", "1", "VISIBLE"))
                .isInstanceOf(DishNotFoundException.class);
        assertThatThrownBy(() -> service.update(999_999L, "0", "1", "VISIBLE"))
                .isInstanceOf(DishNotFoundException.class);
    }

    @Test
    @DisplayName("The dishes page lists every dish, hidden ones too, by category in menu order")
    void dishesByCategory() {
        fx.dish("Fatta", "70.00", 4, false, Category.MAINS);
        fx.dish("Hawawshi", "40.00", 0, true, Category.SANDWICHES);
        fx.dish("Karkade", "15.00", 9, true, Category.DRINKS);

        List<StaffDishCategory> sections = service.dishesByCategory();

        assertThat(sections).extracting(StaffDishCategory::name).containsExactly("Mains", "Sandwiches", "Drinks");
        assertThat(sections.get(0).dishes()).extracting(StaffDishView::name).containsExactly("Fatta", "Koshari");
        assertThat(sections.get(0).dishes().get(0).hidden()).isTrue();
        assertThat(sections.get(1).dishes().get(0).soldOut()).isTrue();
    }

    @RepeatedTest(5)
    @DisplayName("A staff save and an order for the last portion at the same moment: stock never goes below 0")
    void saveAndOrderTogether() throws Exception {
        MenuItem omAli = fx.dish("Om Ali", "35.00", 1);
        Cart cart = new Cart();
        cartService.addOne(cart, omAli.getId());
        CheckoutForm form = new CheckoutForm("Flat 4, Dubai", "CASH");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            Long buyer = AccountFixtures.buyer(accounts);
            List<Callable<Object>> tasks = List.of(
                    () -> service.update(omAli.getId(), "35.00", "1", "VISIBLE"),
                    () -> orderService.placeOrder(cart, form, null, buyer));
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            for (Future<Object> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        // Either order of the two is fine (the typed stock is final), but never below 0.
        assertThat(fx.stock(omAli)).isBetween(0, 1);
    }
}
