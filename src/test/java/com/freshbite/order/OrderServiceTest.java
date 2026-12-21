package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Placing an order (F3 order rules)")
class OrderServiceTest {

    private static final CheckoutForm CASH_FORM =
            new CheckoutForm(" Villa 12, Al Wasl Road, Dubai ", "CASH");

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartService cartService;

    @MockitoSpyBean
    private MenuItemRepository dishes;

    @MockitoSpyBean
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private TransactionTemplate transaction;

    private MenuItem koshari;
    private MenuItem basbousa;
    private MenuItem fatta;
    private MenuItem omAli;
    private Cart cart;
    private Long buyer;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        buyer = AccountFixtures.buyer(accounts);
        koshari = save("Koshari", Category.MAINS, "65.00", 30, true);
        basbousa = save("Basbousa", Category.DESSERTS, "30.00", 20, true);
        fatta = save("Fatta", Category.MAINS, "70.00", 8, true);
        omAli = save("Om Ali", Category.DESSERTS, "35.00", 5, true);
        cart = new Cart();
    }

    @Nested
    @DisplayName("Happy path")
    class HappyPath {

        @Test
        @DisplayName("2 Koshari and 1 Basbousa, cash: order Received, not paid, total 160.00, copied lines, stock reduced, cart emptied")
        void cashOrder() {
            add(koshari, 2);
            add(basbousa, 1);

            PlaceOrderResult.Placed placed = place(CASH_FORM);

            inOrder(placed.publicId(), order -> {
                assertThat(order.getStatus()).isEqualTo(OrderStatus.NEW);
                assertThat(order.getPaymentMethod()).isEqualTo(PaymentMethod.CASH);
                assertThat(order.isPaid()).isFalse();
                assertThat(order.getTotal()).isEqualByComparingTo("160.00");
                assertThat(order.getLines()).hasSize(2);
                assertThat(order.getLines().get(0).getItemName()).isEqualTo("Koshari");
                assertThat(order.getLines().get(0).getUnitPrice()).isEqualByComparingTo("65.00");
                assertThat(order.getLines().get(0).getQuantity()).isEqualTo(2);
                assertThat(order.getLines().get(0).getMenuItemId()).isEqualTo(koshari.getId());
                assertThat(order.getLines().get(1).getItemName()).isEqualTo("Basbousa");
                assertThat(order.getLines().get(1).getUnitPrice()).isEqualByComparingTo("30.00");
                assertThat(order.getLines().get(1).getQuantity()).isEqualTo(1);
            });
            assertThat(stockOf(koshari)).isEqualTo(28);
            assertThat(stockOf(basbousa)).isEqualTo(19);
            assertThat(cart.lines()).isEmpty();
            assertThat(placed.redirect()).isEqualTo("/orders/" + placed.publicId());
        }

        @Test
        @DisplayName("The order total is the sum of its lines")
        void totalIsSumOfLines() {
            add(koshari, 3);
            add(omAli, 2);
            add(basbousa, 1);

            PlaceOrderResult.Placed placed = place(CASH_FORM);

            inOrder(placed.publicId(), order -> {
                BigDecimal sum = order.getLines().stream().map(OrderLine::lineTotal)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                assertThat(order.getTotal()).isEqualByComparingTo(sum).isEqualByComparingTo("295.00");
            });
        }

        @Test
        @DisplayName("The order stores the account's name and mobile (+971...) and the address without spaces around it")
        void storedValues() {
            add(koshari, 1);

            PlaceOrderResult.Placed placed = place(CASH_FORM);

            inOrder(placed.publicId(), order -> {
                assertThat(order.getMobile()).isEqualTo(AccountFixtures.MOBILE).isEqualTo("+971501234567");
                assertThat(order.getCustomerName()).isEqualTo(AccountFixtures.NAME);
                assertThat(order.getAddress()).isEqualTo("Villa 12, Al Wasl Road, Dubai");
            });
        }
    }

    @Nested
    @DisplayName("Price changes")
    class PriceChanges {

        @Test
        @DisplayName("A price changed after adding to the cart: the order uses the new price from the database")
        void newPriceUsed() {
            add(koshari, 2);
            setPrice(koshari, "70.00");

            PlaceOrderResult.Placed placed = place(CASH_FORM);

            inOrder(placed.publicId(), order -> {
                assertThat(order.getLines().get(0).getUnitPrice()).isEqualByComparingTo("70.00");
                assertThat(order.getTotal()).isEqualByComparingTo("140.00");
            });
        }

        @Test
        @DisplayName("A price or name changed after ordering: the order keeps its copied price, name and total")
        void orderUnchangedAfterwards() {
            add(koshari, 2);
            PlaceOrderResult.Placed placed = place(CASH_FORM);

            setPrice(koshari, "99.00");

            inOrder(placed.publicId(), order -> {
                assertThat(order.getLines().get(0).getUnitPrice()).isEqualByComparingTo("65.00");
                assertThat(order.getTotal()).isEqualByComparingTo("130.00");
            });
            assertThat(orderService.view(placed.publicId()).totalText()).isEqualTo("130.00 AED");
        }
    }

    @Nested
    @DisplayName("Refusals change nothing")
    class Refusals {

        @Test
        @DisplayName("A dish hidden after adding: \"Fatta is no longer available.\", no order, stock and cart unchanged")
        void hiddenDish() {
            add(koshari, 1);
            add(fatta, 2);
            fatta.setActive(false);
            dishes.save(fatta);

            CheckoutErrors errors = refused(CASH_FORM);

            assertThat(errors.line(fatta.getId())).isEqualTo("Fatta is no longer available.");
            assertNothingChanged(Map.of(koshari.getId(), 1, fatta.getId(), 2));
            assertThat(stockOf(fatta)).isEqualTo(8);
        }

        @Test
        @DisplayName("A dish sold out after adding: \"Om Ali is no longer available.\", nothing changed")
        void soldOut() {
            add(omAli, 1);
            add(koshari, 1);
            setStock(omAli, 0);

            CheckoutErrors errors = refused(CASH_FORM);

            assertThat(errors.line(omAli.getId())).isEqualTo(UserMessages.noLongerAvailable("Om Ali"))
                    .isEqualTo("Om Ali is no longer available.");
            assertNothingChanged(Map.of(omAli.getId(), 1, koshari.getId(), 1));
            assertThat(stockOf(omAli)).isZero();
        }

        @Test
        @DisplayName("5 in the cart and only 3 left: \"Sorry, only 3 left.\", the quantity stays 5, nothing changed")
        void onlyNLeft() {
            add(omAli, 5);
            setStock(omAli, 3);

            CheckoutErrors errors = refused(CASH_FORM);

            assertThat(errors.line(omAli.getId())).isEqualTo("Sorry, only 3 left.");
            assertNothingChanged(Map.of(omAli.getId(), 5));
            assertThat(stockOf(omAli)).isEqualTo(3);
        }

        @Test
        @DisplayName("An empty cart: \"Your cart is empty.\", no order")
        void emptyCart() {
            CheckoutErrors errors = refused(CASH_FORM);

            assertThat(errors.cartEmpty()).isTrue();
            assertThat(errors.formMessage()).isEqualTo("Your cart is empty.");
            assertThat(orders.count()).isZero();
        }

        @Test
        @DisplayName("A wrong address: the address message, no order, stock and cart unchanged")
        void wrongDetails() {
            add(koshari, 2);

            CheckoutErrors errors = refused(new CheckoutForm("x", "CASH"));

            assertThat(errors.fields()).containsOnly(Map.entry("address", UserMessages.ADDRESS_INVALID));
            assertNothingChanged(Map.of(koshari.getId(), 2));
            assertThat(stockOf(koshari)).isEqualTo(30);
        }

        @Test
        @DisplayName("Every wrong line is reported at once, in cart order")
        void allLinesReported() {
            add(omAli, 5);
            add(fatta, 1);
            setStock(omAli, 3);
            setStock(fatta, 0);

            CheckoutErrors errors = refused(CASH_FORM);

            assertThat(errors.lines()).containsExactly(
                    Map.entry(omAli.getId(), "Sorry, only 3 left."),
                    Map.entry(fatta.getId(), "Fatta is no longer available."));
        }
    }

    @Nested
    @DisplayName("All or nothing")
    class AllOrNothing {

        @Test
        @DisplayName("A failure after the stock change rolls everything back: no order, stock and cart unchanged")
        void forcedFailureRollsBack() {
            add(koshari, 2);
            add(basbousa, 1);
            doThrow(new IllegalStateException("forced test failure")).when(orders).saveAndFlush(any());

            assertThatThrownBy(() -> orderService.placeOrder(cart, CASH_FORM, null, buyer))
                    .isInstanceOf(IllegalStateException.class);

            assertNothingChanged(Map.of(koshari.getId(), 2, basbousa.getId(), 1));
            assertThat(stockOf(koshari)).isEqualTo(30);
            assertThat(stockOf(basbousa)).isEqualTo(20);
        }
    }

    @Nested
    @DisplayName("Order numbers and private links")
    class NumbersAndLinks {

        @Test
        @DisplayName("Order numbers are FB- and the id with 4 digits: FB-0001, FB-0002, and FB-10000 for id 10000")
        void numberFormat() {
            assertThat(numberFor(1)).isEqualTo("FB-0001");
            assertThat(numberFor(2)).isEqualTo("FB-0002");
            assertThat(numberFor(10000)).isEqualTo("FB-10000");
        }

        @Test
        @DisplayName("Two orders in a row get the next numbers, each matching its own id")
        void consecutiveNumbers() {
            add(koshari, 1);
            PlaceOrderResult.Placed first = place(CASH_FORM);
            add(koshari, 1);
            PlaceOrderResult.Placed second = place(CASH_FORM);

            long firstId = orders.findByPublicId(first.publicId()).orElseThrow().getId();
            long secondId = orders.findByPublicId(second.publicId()).orElseThrow().getId();
            assertThat(secondId).isEqualTo(firstId + 1);
            assertThat(first.orderNumber()).isEqualTo(String.format("FB-%04d", firstId));
            assertThat(second.orderNumber()).isEqualTo(String.format("FB-%04d", secondId));
            assertThat(orders.findByPublicId(second.publicId()).orElseThrow().getOrderNumber())
                    .isEqualTo(second.orderNumber());
        }

        @Test
        @DisplayName("The private link id is a lower-case version 4 UUID, unique over 1,000 orders")
        void uuidVersion4AndUnique() {
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < 1000; i++) {
                String id = OrderService.newPublicId();
                assertThat(id).matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
                assertThat(UUID.fromString(id).version()).isEqualTo(4);
                seen.add(id);
            }
            assertThat(seen).hasSize(1000);
        }

        @Test
        @DisplayName("A placed order gets such a link, never its plain id")
        void placedOrderLink() {
            add(koshari, 1);

            PlaceOrderResult.Placed placed = place(CASH_FORM);

            assertThat(UUID.fromString(placed.publicId()).version()).isEqualTo(4);
            assertThat(placed.redirect()).matches("/orders/[0-9a-f-]{36}");
        }
    }

    @Nested
    @DisplayName("Only for a customer account (US4, C-4)")
    class LoginRequired {

        @Test
        @DisplayName("Without an account the answer is LoginRequired: nothing is locked or written and the cart keeps its lines")
        void noAccount() {
            add(koshari, 2);
            clearInvocations(dishes, orders);

            PlaceOrderResult result = orderService.placeOrder(cart, CASH_FORM, null, null);

            assertThat(result).isInstanceOf(PlaceOrderResult.LoginRequired.class);
            verify(dishes, never()).findAllByIdInForUpdate(any());
            verify(orders, never()).saveAndFlush(any());
            assertNothingChanged(Map.of(koshari.getId(), 2));
            assertThat(stockOf(koshari)).isEqualTo(30);
        }

        @Test
        @DisplayName("An account that no longer exists gets LoginRequired too, and nothing changes")
        void deletedAccount() {
            add(koshari, 1);
            Long gone = buyer;
            accounts.deleteById(gone);
            clearInvocations(dishes, orders);

            PlaceOrderResult result = orderService.placeOrder(cart, CASH_FORM, null, gone);

            assertThat(result).isInstanceOf(PlaceOrderResult.LoginRequired.class);
            verify(dishes, never()).findAllByIdInForUpdate(any());
            assertNothingChanged(Map.of(koshari.getId(), 1));
        }

        @Test
        @DisplayName("Even wrong form fields and an empty cart get LoginRequired first: the account is checked before anything else")
        void accountCheckedFirst() {
            PlaceOrderResult result = orderService.placeOrder(cart,
                    new CheckoutForm("", "BITCOIN"), null, null);

            assertThat(result).isInstanceOf(PlaceOrderResult.LoginRequired.class);
        }

        @Test
        @DisplayName("Every placed order is linked to the account that placed it")
        void linked() {
            add(koshari, 1);

            PlaceOrderResult.Placed placed = place(CASH_FORM);

            inOrder(placed.publicId(), order -> assertThat(order.getCustomerId()).isEqualTo(buyer));
        }
    }

    @Nested
    @DisplayName("Name, mobile and the default address from the account (US5, C-5)")
    class FromTheAccount {

        private static final String TYPED = "Office 5, Bay Square, Business Bay, Dubai";

        private CustomerAccount freshAccount(String defaultAddress) {
            return AccountFixtures.quickAccount(accounts, "omar-" + UUID.randomUUID() + "@example.com", "Omar Said",
                    defaultAddress);
        }

        private String defaultAddressOf(CustomerAccount account) {
            return accounts.findById(account.getId()).orElseThrow().getDefaultAddress();
        }

        private PlaceOrderResult placeFor(CustomerAccount account, CheckoutForm form) {
            return orderService.placeOrder(cart, form, null, account.getId());
        }

        @Test
        @DisplayName("The order stores the account's current name and mobile, read when the order is placed")
        void currentNameAndMobile() {
            CustomerAccount omar = freshAccount(null);
            CustomerAccount changed = accounts.findById(omar.getId()).orElseThrow();
            changed.updateDetails("Omar S. Said", "+971551234567", null);
            accounts.saveAndFlush(changed);
            add(koshari, 1);

            PlaceOrderResult result = placeFor(omar, new CheckoutForm(TYPED, "CASH"));

            inOrder(((PlaceOrderResult.Placed) result).publicId(), order -> {
                assertThat(order.getCustomerName()).isEqualTo("Omar S. Said");
                assertThat(order.getMobile()).isEqualTo("+971551234567");
                assertThat(order.getCustomerId()).isEqualTo(omar.getId());
            });
        }

        @Test
        @DisplayName("No default address and \"Save as my default address\" ticked: the order's address becomes the default")
        void savedWhenMissing() {
            CustomerAccount omar = freshAccount(null);
            add(koshari, 1);

            assertThat(placeFor(omar, new CheckoutForm("  " + TYPED + "  ", "CASH", true)))
                    .isInstanceOf(PlaceOrderResult.Placed.class);

            assertThat(defaultAddressOf(omar)).isEqualTo(TYPED);
        }

        @Test
        @DisplayName("No default address and the box not ticked: nothing is saved")
        void notTicked() {
            CustomerAccount omar = freshAccount(null);
            add(koshari, 1);

            assertThat(placeFor(omar, new CheckoutForm(TYPED, "CASH", false)))
                    .isInstanceOf(PlaceOrderResult.Placed.class);

            assertThat(defaultAddressOf(omar)).isNull();
        }

        @Test
        @DisplayName("A default address already set is never changed, even when the box is sent ticked")
        void neverOverwritten() {
            CustomerAccount omar = freshAccount("Villa 7, Al Barsha 2, Dubai");
            add(koshari, 1);

            PlaceOrderResult result = placeFor(omar, new CheckoutForm(TYPED, "CASH", true));

            assertThat(defaultAddressOf(omar)).isEqualTo("Villa 7, Al Barsha 2, Dubai");
            inOrder(((PlaceOrderResult.Placed) result).publicId(),
                    order -> assertThat(order.getAddress()).isEqualTo(TYPED));
        }

        @Test
        @DisplayName("A refused order saves nothing: a wrong address, or a dish that sold out")
        void refusedSavesNothing() {
            CustomerAccount omar = freshAccount(null);
            add(koshari, 1);

            assertThat(placeFor(omar, new CheckoutForm("Vill", "CASH", true)))
                    .isInstanceOf(PlaceOrderResult.Refused.class);
            setStock(koshari, 0);
            assertThat(placeFor(omar, new CheckoutForm(TYPED, "CASH", true)))
                    .isInstanceOf(PlaceOrderResult.Refused.class);

            assertThat(defaultAddressOf(omar)).isNull();
            assertThat(orders.count()).isZero();
        }

        @Test
        @DisplayName("An order that fails after it was saved rolls back the saved address too (all or nothing)")
        void rollbackSavesNothing() {
            CustomerAccount omar = freshAccount(null);
            add(koshari, 1);
            doThrow(new IllegalStateException("forced test failure")).when(orders).saveAndFlush(any());

            assertThatThrownBy(() -> placeFor(omar, new CheckoutForm(TYPED, "CASH", true)))
                    .isInstanceOf(IllegalStateException.class);

            assertThat(defaultAddressOf(omar)).isNull();
        }

        @Test
        @DisplayName("Two orders at the same time with no default address: the first one placed sets it, the second leaves it")
        void raceFirstWins() throws Exception {
            CustomerAccount omar = freshAccount(null);
            Cart first = new Cart();
            Cart second = new Cart();
            assertThat(cartService.addOne(first, koshari.getId()).ok()).isTrue();
            assertThat(cartService.addOne(second, basbousa.getId()).ok()).isTrue();
            String addressA = "Flat 1, Marina Walk, Dubai";
            String addressB = "Flat 2, JBR Walk, Dubai";

            CountDownLatch go = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<PlaceOrderResult> a = pool.submit(() -> {
                    go.await();
                    return orderService.placeOrder(first, new CheckoutForm(addressA, "CASH", true), null, omar.getId());
                });
                Future<PlaceOrderResult> b = pool.submit(() -> {
                    go.await();
                    return orderService.placeOrder(second, new CheckoutForm(addressB, "CASH", true), null, omar.getId());
                });
                go.countDown();
                assertThat(a.get(30, TimeUnit.SECONDS)).isInstanceOf(PlaceOrderResult.Placed.class);
                assertThat(b.get(30, TimeUnit.SECONDS)).isInstanceOf(PlaceOrderResult.Placed.class);
            } finally {
                pool.shutdownNow();
            }

            CustomerOrder firstPlaced = orders.findAll().stream()
                    .min(java.util.Comparator.comparing(CustomerOrder::getId)).orElseThrow();
            assertThat(orders.count()).isEqualTo(2);
            assertThat(defaultAddressOf(omar)).isEqualTo(firstPlaced.getAddress()).isIn(addressA, addressB);
        }
    }

    // ---- helpers ----

    private PlaceOrderResult.Placed place(CheckoutForm form) {
        PlaceOrderResult result = orderService.placeOrder(cart, form, null, buyer);
        assertThat(result).isInstanceOf(PlaceOrderResult.Placed.class);
        return (PlaceOrderResult.Placed) result;
    }

    private CheckoutErrors refused(CheckoutForm form) {
        PlaceOrderResult result = orderService.placeOrder(cart, form, null, buyer);
        assertThat(result).isInstanceOf(PlaceOrderResult.Refused.class);
        return ((PlaceOrderResult.Refused) result).errors();
    }

    private void assertNothingChanged(Map<Long, Integer> expectedCart) {
        assertThat(orders.count()).as("orders").isZero();
        assertThat(cart.lines()).as("cart").isEqualTo(expectedCart);
    }

    private void inOrder(String publicId, Consumer<CustomerOrder> check) {
        transaction.executeWithoutResult(status -> check.accept(orders.findByPublicId(publicId).orElseThrow()));
    }

    private static String numberFor(long id) {
        CustomerOrder order = new CustomerOrder(OrderService.newPublicId(), "Mona", "+971501234567",
                "Villa 12, Dubai", PaymentMethod.CASH, OrderStatus.NEW, java.time.Instant.now());
        ReflectionTestUtils.setField(order, "id", id);
        order.assignOrderNumber();
        return order.getOrderNumber();
    }

    private void add(MenuItem dish, int times) {
        for (int i = 0; i < times; i++) {
            assertThat(cartService.addOne(cart, dish.getId()).ok()).isTrue();
        }
    }

    private int stockOf(MenuItem dish) {
        return dishes.findById(dish.getId()).orElseThrow().getStock();
    }

    private void setStock(MenuItem dish, int stock) {
        MenuItem fresh = dishes.findById(dish.getId()).orElseThrow();
        fresh.setStock(stock);
        dishes.save(fresh);
    }

    private void setPrice(MenuItem dish, String price) {
        MenuItem fresh = dishes.findById(dish.getId()).orElseThrow();
        fresh.setPrice(new BigDecimal(price));
        dishes.save(fresh);
    }

    private MenuItem save(String name, Category category, String price, int stock, boolean active) {
        return dishes.save(new MenuItem(name, "Fake description of " + name, category, new BigDecimal(price), stock,
                active));
    }
}
