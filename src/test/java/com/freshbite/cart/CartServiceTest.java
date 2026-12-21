package com.freshbite.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.freshbite.common.DishNotFoundException;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("Cart rules (F2)")
class CartServiceTest {

    @Mock
    private MenuItemRepository repository;

    private CartService cartService;

    /** Dishes "in the database", looked up by the mocked repository. */
    private final Map<Long, MenuItem> dishes = new HashMap<>();
    private long nextId = 1;

    private Cart cart;
    private MenuItem koshari;
    private MenuItem basbousa;
    private MenuItem hawawshi;
    private MenuItem fatta;
    private MenuItem omAli;

    @BeforeEach
    void setUp() {
        lenient().when(repository.findById(anyLong()))
                .thenAnswer(call -> Optional.ofNullable(dishes.get(call.<Long>getArgument(0))));
        lenient().when(repository.findAllById(any())).thenAnswer(call -> {
            List<MenuItem> found = new ArrayList<>();
            for (Long id : call.<Iterable<Long>>getArgument(0)) {
                if (dishes.containsKey(id)) {
                    found.add(dishes.get(id));
                }
            }
            return found;
        });
        cartService = new CartService(repository);
        cart = new Cart();

        koshari = dish("Koshari", "65.00", 30, true);
        basbousa = dish("Basbousa", "30.00", 20, true);
        hawawshi = dish("Hawawshi", "35.00", 0, true);
        fatta = dish("Fatta", "70.00", 8, false);
        omAli = dish("Om Ali", "35.00", 5, true);
    }

    @Nested
    @DisplayName("When everything is valid")
    class WhenEverythingIsValid {

        @Test
        @DisplayName("Adding a dish puts 1 of it in the cart")
        void addCreatesLineWithOne() {
            CartResult result = cartService.addOne(cart, koshari.getId());

            assertThat(result.ok()).isTrue();
            assertThat(cart.lines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("Adding a dish already in the cart adds 1 to the same line")
        void addAgainAddsToSameLine() {
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, koshari.getId());

            assertThat(cart.lines()).containsExactly(Map.entry(koshari.getId(), 2));
        }

        @Test
        @DisplayName("Quantity 1 and quantity 20 are accepted")
        void quantityOneAndTwentyAccepted() {
            cartService.addOne(cart, koshari.getId());

            assertThat(cartService.setQuantity(cart, koshari.getId(), "1").ok()).isTrue();
            assertThat(cart.lines()).containsEntry(koshari.getId(), 1);
            assertThat(cartService.setQuantity(cart, koshari.getId(), "20").ok()).isTrue();
            assertThat(cart.lines()).containsEntry(koshari.getId(), 20);
        }

        @Test
        @DisplayName("Spaces around a typed quantity are ignored: ' 5 ' sets 5")
        void spacesAroundQuantityIgnored() {
            cartService.addOne(cart, koshari.getId());

            assertThat(cartService.setQuantity(cart, koshari.getId(), " 5 ").ok()).isTrue();
            assertThat(cart.lines()).containsEntry(koshari.getId(), 5);
        }

        @Test
        @DisplayName("A quantity equal to the stock left is accepted")
        void quantityEqualToStockAccepted() {
            cartService.addOne(cart, omAli.getId());

            assertThat(cartService.setQuantity(cart, omAli.getId(), "5").ok()).isTrue();
            assertThat(cart.lines()).containsEntry(omAli.getId(), 5);
        }

        @Test
        @DisplayName("Removing a line takes it out of the cart")
        void removeDeletesLine() {
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, basbousa.getId());

            cartService.remove(cart, basbousa.getId());

            assertThat(cart.lines()).containsOnlyKeys(koshari.getId());
        }

        @Test
        @DisplayName("Removing or changing a dish that is not in the cart changes nothing")
        void removeOrUpdateOfMissingLineChangesNothing() {
            cartService.addOne(cart, koshari.getId());
            Map<Long, Integer> before = cart.lines();

            cartService.remove(cart, basbousa.getId());
            CartResult update = cartService.setQuantity(cart, basbousa.getId(), "3");

            assertThat(update.ok()).isTrue();
            assertThat(update.dishId()).isNull();
            assertThat(cart.lines()).isEqualTo(before);
        }

        @Test
        @DisplayName("2 x Koshari (65.00) + 1 x Basbousa (30.00) = 160.00 AED and 3 items")
        void totalsFromStoredPrices() {
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, basbousa.getId());

            CartView view = cartService.view(cart);

            assertThat(view.lines()).extracting(CartLineView::name).containsExactly("Koshari", "Basbousa");
            assertThat(view.lines().get(0).unitPriceText()).isEqualTo("65.00 AED");
            assertThat(view.lines().get(0).lineTotalText()).isEqualTo("130.00 AED");
            assertThat(view.lines().get(1).lineTotalText()).isEqualTo("30.00 AED");
            assertThat(view.totalText()).isEqualTo("160.00 AED");
            assertThat(view.total()).isEqualByComparingTo("160.00");
            assertThat(view.itemCount()).isEqualTo(3);
            assertThat(view.empty()).isFalse();
        }

        @Test
        @DisplayName("After a price change the cart shows the new price: Koshari 70.00 x 2 = 140.00 AED")
        void priceChangeGivesNewTotal() {
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, koshari.getId());

            koshari.setPrice(new BigDecimal("70.00"));
            CartView view = cartService.view(cart);

            assertThat(view.lines().getFirst().unitPriceText()).isEqualTo("70.00 AED");
            assertThat(view.lines().getFirst().lineTotalText()).isEqualTo("140.00 AED");
            assertThat(view.totalText()).isEqualTo("140.00 AED");
        }

        @Test
        @DisplayName("20 x Koshari shows a line total of 1,300.00 AED")
        void thousandsInLineTotal() {
            cartService.addOne(cart, koshari.getId());
            cartService.setQuantity(cart, koshari.getId(), "20");

            assertThat(cartService.view(cart).lines().getFirst().lineTotalText()).isEqualTo("1,300.00 AED");
        }

        @Test
        @DisplayName("An empty cart is empty, with 0 items and 0.00 AED")
        void emptyCart() {
            CartView view = cartService.view(cart);

            assertThat(view.empty()).isTrue();
            assertThat(view.itemCount()).isZero();
            assertThat(view.totalText()).isEqualTo("0.00 AED");
        }

        @Test
        @DisplayName("The cart holds only dish ids and quantities")
        void cartHoldsOnlyIdsAndQuantities() {
            cartService.addOne(cart, koshari.getId());

            assertThat(Cart.class.getDeclaredFields())
                    .filteredOn(field -> !java.lang.reflect.Modifier.isStatic(field.getModifiers()))
                    .extracting(java.lang.reflect.Field::getName)
                    .containsExactly("lines");
            assertThat(cart.lines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("A hidden dish in the cart is marked 'not available' and left out of the total and count")
        void hiddenLineMarkedAndLeftOut() {
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, basbousa.getId());

            basbousa.setActive(false);
            CartView view = cartService.view(cart);

            CartLineView line = view.lines().get(1);
            assertThat(line.status()).isEqualTo(LineStatus.UNAVAILABLE);
            assertThat(line.message()).isEqualTo("Sorry, Basbousa is not available right now.");
            assertThat(line.counted()).isFalse();
            assertThat(view.totalText()).isEqualTo("130.00 AED");
            assertThat(view.itemCount()).isEqualTo(2);
            assertThat(cart.lines()).containsEntry(basbousa.getId(), 1);
        }

        @Test
        @DisplayName("A dish in the cart that sold out is marked 'not available' and left out")
        void soldOutLineMarkedAndLeftOut() {
            cartService.addOne(cart, basbousa.getId());

            basbousa.setStock(0);
            CartView view = cartService.view(cart);

            assertThat(view.lines().getFirst().status()).isEqualTo(LineStatus.UNAVAILABLE);
            assertThat(view.lines().getFirst().message()).isEqualTo("Sorry, Basbousa is not available right now.");
            assertThat(view.itemCount()).isZero();
            assertThat(view.totalText()).isEqualTo("0.00 AED");
        }

        @Test
        @DisplayName("When stock drops to 5 under a line of 6, the line says 'Sorry, only 5 left.', is left out, then counts again at 5")
        void stockDropMarksLineUntilFixed() {
            cartService.addOne(cart, koshari.getId());
            cartService.setQuantity(cart, koshari.getId(), "6");

            koshari.setStock(5);
            CartView marked = cartService.view(cart);

            assertThat(marked.lines().getFirst().quantity()).isEqualTo(6);
            assertThat(marked.lines().getFirst().status()).isEqualTo(LineStatus.NOT_ENOUGH_STOCK);
            assertThat(marked.lines().getFirst().message()).isEqualTo("Sorry, only 5 left.");
            assertThat(marked.itemCount()).isZero();
            assertThat(marked.totalText()).isEqualTo("0.00 AED");
            assertThat(cart.lines()).containsEntry(koshari.getId(), 6);

            assertThat(cartService.setQuantity(cart, koshari.getId(), "5").ok()).isTrue();
            CartView fixed = cartService.view(cart);

            assertThat(fixed.lines().getFirst().status()).isEqualTo(LineStatus.OK);
            assertThat(fixed.lines().getFirst().message()).isNull();
            assertThat(fixed.itemCount()).isEqualTo(5);
            assertThat(fixed.totalText()).isEqualTo("325.00 AED");
        }

        @Test
        @DisplayName("Adding to the cart never changes the stock (stock is reduced only when an order is placed)")
        void addingDoesNotReserveStock() {
            cartService.addOne(cart, koshari.getId());
            cartService.setQuantity(cart, koshari.getId(), "10");

            assertThat(koshari.getStock()).isEqualTo(30);
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("The header summary shows '3 items' and '160.00 AED', and '1 item' for one")
        void summaryText() {
            cartService.addOne(cart, basbousa.getId());
            assertThat(cartService.summary(cart).itemsText()).isEqualTo("1 item");

            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, koshari.getId());
            CartSummary summary = cartService.summary(cart);

            assertThat(summary.itemsText()).isEqualTo("3 items");
            assertThat(summary.totalText()).isEqualTo("160.00 AED");
            assertThat(cartService.summary(new Cart()).itemsText()).isEqualTo("0 items");
        }
    }

    @Nested
    @DisplayName("When input is wrong")
    class WhenInputIsWrong {

        @Test
        @DisplayName("Adding a sold-out dish says 'Sorry, Hawawshi is not available right now.' and changes nothing")
        void addSoldOut() {
            assertRefused(() -> cartService.addOne(cart, hawawshi.getId()),
                    "Sorry, Hawawshi is not available right now.", hawawshi.getId());
        }

        @Test
        @DisplayName("Adding a hidden dish says 'Sorry, Fatta is not available right now.' and changes nothing")
        void addHidden() {
            assertRefused(() -> cartService.addOne(cart, fatta.getId()),
                    "Sorry, Fatta is not available right now.", fatta.getId());
        }

        @Test
        @DisplayName("Changing the quantity of a dish that became hidden or sold out is refused with 'not available'")
        void updateUnavailable() {
            cartService.addOne(cart, basbousa.getId());
            cartService.addOne(cart, koshari.getId());
            basbousa.setActive(false);
            koshari.setStock(0);

            assertRefused(() -> cartService.setQuantity(cart, basbousa.getId(), "2"),
                    "Sorry, Basbousa is not available right now.", basbousa.getId());
            assertRefused(() -> cartService.setQuantity(cart, koshari.getId(), "2"),
                    "Sorry, Koshari is not available right now.", koshari.getId());
        }

        @Test
        @DisplayName("The availability check comes first: a hidden dish with quantity 'abc' says 'not available'")
        void availabilityCheckedFirst() {
            cartService.addOne(cart, basbousa.getId());
            basbousa.setActive(false);

            assertRefused(() -> cartService.setQuantity(cart, basbousa.getId(), "abc"),
                    "Sorry, Basbousa is not available right now.", basbousa.getId());
        }

        @Test
        @DisplayName("Adding a 21st Koshari says 'Choose 1 to 20.' and changes nothing")
        void twentyFirstAdd() {
            cartService.addOne(cart, koshari.getId());
            cartService.setQuantity(cart, koshari.getId(), "20");

            assertRefused(() -> cartService.addOne(cart, koshari.getId()), "Choose 1 to 20.", koshari.getId());
            assertThat(cart.lines()).containsEntry(koshari.getId(), 20);
        }

        @Test
        @DisplayName("Adding one more when the cart already holds all 5 left says 'Sorry, only 5 left.'")
        void addAboveStock() {
            cartService.addOne(cart, omAli.getId());
            cartService.setQuantity(cart, omAli.getId(), "5");

            assertRefused(() -> cartService.addOne(cart, omAli.getId()), "Sorry, only 5 left.", omAli.getId());
            assertThat(cart.lines()).containsEntry(omAli.getId(), 5);
        }

        @ParameterizedTest(name = "quantity \"{0}\" is refused")
        @ValueSource(strings = {"0", "21", "-1", "999", "99999999999", "2.5", "1e2", "abc", "+", " ", "2 3", "٣"})
        @NullAndEmptySource
        @DisplayName("A quantity that is not a whole number from 1 to 20 says 'Choose 1 to 20.' and changes nothing")
        void badQuantities(String quantity) {
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, koshari.getId());

            assertRefused(() -> cartService.setQuantity(cart, koshari.getId(), quantity),
                    "Choose 1 to 20.", koshari.getId());
            assertThat(cart.lines()).containsEntry(koshari.getId(), 2);
        }

        @Test
        @DisplayName("Asking for 6 when 5 are left says 'Sorry, only 5 left.' and changes nothing")
        void sixAskedFiveLeft() {
            cartService.addOne(cart, omAli.getId());

            assertRefused(() -> cartService.setQuantity(cart, omAli.getId(), "6"), "Sorry, only 5 left.", omAli.getId());
        }

        @Test
        @DisplayName("21 with only 5 left says 'Choose 1 to 20.' (the range check comes before the stock check)")
        void rangeCheckBeforeStockCheck() {
            cartService.addOne(cart, omAli.getId());

            assertRefused(() -> cartService.setQuantity(cart, omAli.getId(), "21"), "Choose 1 to 20.", omAli.getId());
        }

        @Test
        @DisplayName("An unknown dish id on add, change or remove is 'not found' and changes nothing")
        void unknownDish() {
            cartService.addOne(cart, koshari.getId());
            Map<Long, Integer> before = cart.lines();

            assertThatThrownBy(() -> cartService.addOne(cart, 999L)).isInstanceOf(DishNotFoundException.class);
            assertThatThrownBy(() -> cartService.setQuantity(cart, 999L, "2"))
                    .isInstanceOf(DishNotFoundException.class);
            assertThatThrownBy(() -> cartService.remove(cart, 999L)).isInstanceOf(DishNotFoundException.class);
            assertThat(cart.lines()).isEqualTo(before);
        }

        private void assertRefused(Supplier<CartResult> action, String message, long dishId) {
            Map<Long, Integer> before = cart.lines();

            CartResult result = action.get();

            assertThat(result.ok()).isFalse();
            assertThat(result.message()).isEqualTo(message);
            assertThat(result.dishId()).isEqualTo(dishId);
            assertThat(cart.lines()).as("cart unchanged").isEqualTo(before);
        }
    }

    private MenuItem dish(String name, String price, int stock, boolean active) {
        MenuItem item = new MenuItem(name, "Fake description", Category.MAINS, new BigDecimal(price), stock, active);
        long id = nextId++;
        ReflectionTestUtils.setField(item, "id", id);
        dishes.put(id, item);
        return item;
    }

    @Nested
    @DisplayName("Emptying the cart after an order (F3)")
    class Emptying {

        @Test
        @DisplayName("empty() removes every line and the header then shows '0 items · 0.00 AED'")
        void emptyRemovesEverything() {
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, basbousa.getId());

            cartService.empty(cart);

            assertThat(cart.lines()).isEmpty();
            assertThat(cartService.summary(cart).label()).isEqualTo("Cart: 0 items · 0.00 AED");
        }
    }

    @Nested
    @DisplayName("Giving the cart back after a failed card payment (F4, FR-030)")
    class Refill {

        @Test
        @DisplayName("The cancelled order's lines come back into an empty cart")
        void linesComeBack() {
            cartService.refill(cart, Map.of(koshari.getId(), 2, basbousa.getId(), 1));

            assertThat(cart.lines()).isEqualTo(Map.of(koshari.getId(), 2, basbousa.getId(), 1));
            assertThat(cartService.view(cart).totalText()).isEqualTo("160.00 AED");
        }

        @Test
        @DisplayName("A smaller quantity already in the cart is replaced, never added to")
        void replacedNotDoubled() {
            cartService.addOne(cart, koshari.getId());

            cartService.refill(cart, Map.of(koshari.getId(), 2));
            cartService.refill(cart, Map.of(koshari.getId(), 2));

            assertThat(cart.lines()).isEqualTo(Map.of(koshari.getId(), 2));
        }

        @Test
        @DisplayName("A larger quantity already in the cart is kept")
        void largerKept() {
            cartService.addOne(cart, koshari.getId());
            assertThat(cartService.setQuantity(cart, koshari.getId(), "5").ok()).isTrue();

            cartService.refill(cart, Map.of(koshari.getId(), 2));

            assertThat(cart.lines()).isEqualTo(Map.of(koshari.getId(), 5));
        }

        @Test
        @DisplayName("Never more than 20 of a dish")
        void cappedAt20() {
            cartService.refill(cart, Map.of(koshari.getId(), 25));

            assertThat(cart.lines()).isEqualTo(Map.of(koshari.getId(), 20));
        }

        @Test
        @DisplayName("A dish sold out meanwhile comes back marked \"Sorry, Hawawshi is not available right now.\" and is left out of the total")
        void soldOutComesBackMarked() {
            cartService.refill(cart, Map.of(koshari.getId(), 1, hawawshi.getId(), 2));

            CartView view = cartService.view(cart);

            assertThat(cart.lines()).containsEntry(hawawshi.getId(), 2);
            CartLineView line = view.lines().stream().filter(l -> l.dishId() == hawawshi.getId()).findFirst()
                    .orElseThrow();
            assertThat(line.message()).isEqualTo("Sorry, Hawawshi is not available right now.");
            assertThat(view.totalText()).isEqualTo("65.00 AED");
        }
    }

    @Nested
    @DisplayName("How far + may go on the dish card (007, FR-006): maxQuantity of each line")
    class MaxQuantity {

        private CartLineView lineOf(MenuItem dish) {
            return cartService.view(cart).lines().stream().filter(l -> l.dishId() == dish.getId()).findFirst()
                    .orElseThrow();
        }

        @Test
        @DisplayName("Plenty of stock (30): at most 20, the F2 limit")
        void cappedAt20() {
            cartService.addOne(cart, koshari.getId());

            assertThat(lineOf(koshari).maxQuantity()).isEqualTo(20);
        }

        @Test
        @DisplayName("Exactly 20 left: 20")
        void twentyLeft() {
            cartService.addOne(cart, basbousa.getId());

            assertThat(lineOf(basbousa).maxQuantity()).isEqualTo(20);
        }

        @Test
        @DisplayName("Only 3 left: 3, so + is greyed out at 3")
        void stockBelow20() {
            MenuItem kunafa = dish("Kunafa", "25.00", 3, true);
            cartService.addOne(cart, kunafa.getId());

            assertThat(lineOf(kunafa).maxQuantity()).isEqualTo(3);
        }

        @Test
        @DisplayName("A line above the stock left (8 in the cart, 5 left): 5, the stock")
        void lineAboveStock() {
            cartService.refill(cart, Map.of(omAli.getId(), 8));

            CartLineView line = lineOf(omAli);
            assertThat(line.status()).isEqualTo(LineStatus.NOT_ENOUGH_STOCK);
            assertThat(line.maxQuantity()).isEqualTo(5);
        }

        @Test
        @DisplayName("Sold out (stock 0): 0")
        void soldOut() {
            cartService.refill(cart, Map.of(hawawshi.getId(), 2));

            assertThat(lineOf(hawawshi).maxQuantity()).isZero();
        }

        @Test
        @DisplayName("Hidden by staff: 0")
        void hidden() {
            cartService.refill(cart, Map.of(fatta.getId(), 1));

            assertThat(lineOf(fatta).maxQuantity()).isZero();
        }
    }
}
