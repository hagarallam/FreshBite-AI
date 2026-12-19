package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import com.freshbite.common.OrderNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderLine;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/** The staff order list and status changes (F5 FR-010 to FR-021; data-model.md "Enum: OrderStatus"). */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Staff orders: the list, one step at a time, and cancel with stock returned (F5)")
class AdminOrderServiceTest {

    @Autowired
    private AdminOrderService service;

    @Autowired
    private OrderService orderService;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private TransactionTemplate transaction;

    private StaffFixtures fx;
    private MenuItem koshari;

    @BeforeEach
    void setUp() {
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
        koshari = fx.dish("Koshari", "65.00", 5);
    }

    // ---------- the list (US2) ----------

    @Test
    @DisplayName("45 listed orders come in pages of 20, 20 and 5, newest first")
    void pagesNewestFirst() {
        List<String> numbers = new ArrayList<>();
        for (int i = 0; i < 45; i++) {
            numbers.add(fx.cash(OrderStatus.NEW, StaffFixtures.T0.plus(Duration.ofMinutes(i)), koshari, 1)
                    .getOrderNumber());
        }

        StaffPage first = service.list("1");
        StaffPage second = service.list("2");
        StaffPage third = service.list("3");

        assertThat(first.rows()).hasSize(20);
        assertThat(second.rows()).hasSize(20);
        assertThat(third.rows()).hasSize(5);
        assertThat(first.totalPages()).isEqualTo(3);
        assertThat(first.rows().get(0).orderNumber()).isEqualTo(numbers.get(44));
        assertThat(third.rows().get(4).orderNumber()).isEqualTo(numbers.get(0));
        assertThat(first.hasPrevious()).isFalse();
        assertThat(first.hasNext()).isTrue();
        assertThat(third.hasNext()).isFalse();
    }

    @Test
    @DisplayName("Two orders placed at the same moment: the higher order number comes first")
    void sameTimeHigherNumberFirst() {
        CustomerOrder older = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        CustomerOrder newer = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);

        assertThat(service.list("1").rows()).extracting(StaffOrderRow::orderNumber)
                .containsExactly(newer.getOrderNumber(), older.getOrderNumber());
    }

    @Test
    @DisplayName("Card orders waiting for payment, and card orders cancelled unpaid, are not listed")
    void leftOut() {
        fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, StaffFixtures.T0, "A", koshari, 1);
        fx.order(PaymentMethod.CARD, OrderStatus.CANCELLED, false, StaffFixtures.T0, "B", koshari, 1);

        assertThat(service.list("1").rows()).isEmpty();
        assertThat(service.countListed()).isZero();
    }

    @Test
    @DisplayName("A paid card order cancelled later, and a cancelled cash order, stay listed")
    void cancelledButListed() {
        CustomerOrder paidCard = fx.order(PaymentMethod.CARD, OrderStatus.CANCELLED, true, StaffFixtures.T0, "A",
                koshari, 1);
        CustomerOrder cash = fx.cash(OrderStatus.CANCELLED, StaffFixtures.T0.plusSeconds(1), koshari, 1);

        assertThat(service.list("1").rows()).extracting(StaffOrderRow::orderNumber)
                .containsExactly(cash.getOrderNumber(), paidCard.getOrderNumber());
    }

    @ParameterizedTest(name = "page \"{0}\" is page 1")
    @ValueSource(strings = {"abc", "0", "-1", "", " ", "1.5", "99999999999"})
    @DisplayName("A page that is not a number, or is 0 or less, shows page 1")
    void badPageIsFirst(String page) {
        for (int i = 0; i < 25; i++) {
            fx.cash(OrderStatus.NEW, StaffFixtures.T0.plusSeconds(i), koshari, 1);
        }
        assertThat(service.list(page).pageNumber()).isEqualTo(1);
    }

    @Test
    @DisplayName("A page after the last one shows the last page")
    void pageAfterLastIsLast() {
        for (int i = 0; i < 25; i++) {
            fx.cash(OrderStatus.NEW, StaffFixtures.T0.plusSeconds(i), koshari, 1);
        }
        StaffPage page = service.list("999");
        assertThat(page.pageNumber()).isEqualTo(2);
        assertThat(page.rows()).hasSize(5);
    }

    @Test
    @DisplayName("No listed orders: an empty page 1 of 1")
    void emptyList() {
        StaffPage page = service.list(null);
        assertThat(page.empty()).isTrue();
        assertThat(page.pageNumber()).isEqualTo(1);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.seenCount()).isZero();
    }

    @Test
    @DisplayName("The count used by the new-orders check equals the number of listed orders")
    void countEqualsListed() {
        fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        fx.order(PaymentMethod.CARD, OrderStatus.NEW, true, StaffFixtures.T0, "A", koshari, 1);
        fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, StaffFixtures.T0, "B", koshari, 1);

        assertThat(service.countListed()).isEqualTo(2);
        assertThat(service.list("1").seenCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("A row shows Dubai time, the AED total, the payment, paid or not, and the status code")
    void rowContent() {
        MenuItem basbousa = fx.dish("Basbousa", "30.00", 5);
        CustomerOrder order = fx.cash(OrderStatus.OUT_FOR_DELIVERY, StaffFixtures.T0, koshari, 2, basbousa, 1);

        StaffOrderRow row = service.list("1").rows().get(0);

        assertThat(row.orderNumber()).isEqualTo(order.getOrderNumber());
        assertThat(row.placedText()).isEqualTo("18 Dec 2026, 13:30 Dubai time");
        assertThat(row.totalText()).isEqualTo("160.00 AED");
        assertThat(row.paymentText()).isEqualTo("Cash on delivery");
        assertThat(row.paid()).isFalse();
        assertThat(row.status()).isEqualTo("OUT_FOR_DELIVERY");
        assertThat(row.statusClass()).isEqualTo("out-for-delivery");
        assertThat(row.nextLabel()).isEqualTo("Delivered");
        assertThat(row.canCancel()).isTrue();
    }

    @Test
    @DisplayName("The details show the copied names and prices, the address and the total")
    void details() {
        MenuItem basbousa = fx.dish("Basbousa", "30.00", 5);
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2, basbousa, 1);
        // A later price change never changes a placed order (R-5).
        MenuItem changed = fx.reload(koshari);
        changed.setPrice(new BigDecimal("99.00"));
        dishes.save(changed);

        StaffOrderDetails details = service.details(order.getOrderNumber());

        assertThat(details.address()).isEqualTo(StaffFixtures.ADDRESS);
        assertThat(details.totalText()).isEqualTo("160.00 AED");
        assertThat(details.lines()).extracting(l -> l.name() + " " + l.quantity() + " " + l.unitPriceText()
                + " " + l.lineTotalText())
                .containsExactly("Koshari 2 65.00 AED 130.00 AED", "Basbousa 1 30.00 AED 30.00 AED");
        assertThat(details.row().customerName()).isEqualTo(StaffFixtures.NAME);
        assertThat(details.row().mobile()).isEqualTo(StaffFixtures.MOBILE);
    }

    @ParameterizedTest(name = "\"{0}\" is not found")
    @ValueSource(strings = {"FB-12", "12", "FB-0007x", "fb-0007", "FB-9999", "FB-0000000000", " FB-0007"})
    @DisplayName("Malformed or unknown order numbers are \"Order not found.\"")
    void unknownNumbers(String number) {
        assertThatThrownBy(() -> service.details(number)).isInstanceOf(OrderNotFoundException.class);
        assertThatThrownBy(() -> service.advance(number, "PREPARING")).isInstanceOf(OrderNotFoundException.class);
        assertThatThrownBy(() -> service.cancel(number)).isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    @DisplayName("A card order waiting for payment cannot be opened or changed by staff")
    void awaitingPaymentNotFound() {
        CustomerOrder order = fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, StaffFixtures.T0,
                "A", koshari, 1);

        assertThatThrownBy(() -> service.details(order.getOrderNumber())).isInstanceOf(OrderNotFoundException.class);
        assertThatThrownBy(() -> service.cancel(order.getOrderNumber())).isInstanceOf(OrderNotFoundException.class);
        assertThat(fx.status(order)).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        assertThat(fx.stock(koshari)).isEqualTo(5);
    }

    // ---------- status changes (US3) ----------

    @Test
    @DisplayName("Staff move an order NEW -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED, one step at a time")
    void stepsInOrder() {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        String number = order.getOrderNumber();

        assertThat(service.advance(number, "PREPARING")).isInstanceOf(StatusChangeResult.Changed.class);
        assertThat(service.advance(number, "OUT_FOR_DELIVERY")).isInstanceOf(StatusChangeResult.Changed.class);
        StatusChangeResult last = service.advance(number, "DELIVERED");

        assertThat(last).isInstanceOf(StatusChangeResult.Changed.class);
        assertThat(last.row().status()).isEqualTo("DELIVERED");
        assertThat(last.row().nextTarget()).isNull();
        assertThat(last.row().canCancel()).isFalse();
        assertThat(fx.status(order)).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    @DisplayName("NEW -> DELIVERED is refused with \"This status change is not allowed.\" and the order stays NEW")
    void skipRefused() {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);

        StatusChangeResult result = service.advance(order.getOrderNumber(), "DELIVERED");

        assertThat(result).isInstanceOf(StatusChangeResult.Refused.class);
        assertThat(((StatusChangeResult.Refused) result).message()).isEqualTo(UserMessages.STATUS_CHANGE_NOT_ALLOWED);
        assertThat(result.row().status()).isEqualTo("NEW");
        assertThat(fx.status(order)).isEqualTo(OrderStatus.NEW);
    }

    static Stream<Arguments> refusedPairs() {
        // Every staff pair that is not the one next step; cancelling is its own action (tested below).
        List<Arguments> pairs = new ArrayList<>();
        for (OrderStatus from : OrderStatus.values()) {
            if (from == OrderStatus.AWAITING_PAYMENT) {
                continue; // not in the staff list at all (tested above)
            }
            for (OrderStatus to : OrderStatus.values()) {
                if (from.staffNext().filter(to::equals).isEmpty()) {
                    pairs.add(Arguments.of(from, to.name()));
                }
            }
        }
        return pairs.stream();
    }

    @ParameterizedTest(name = "{0} -> {1} is refused")
    @MethodSource("refusedPairs")
    @DisplayName("Every other change is refused, and neither the status nor any stock changes")
    void otherChangesRefused(OrderStatus from, String target) {
        CustomerOrder order = fx.cash(from, StaffFixtures.T0, koshari, 2);

        StatusChangeResult result = service.advance(order.getOrderNumber(), target);

        assertThat(result).isInstanceOf(StatusChangeResult.Refused.class);
        assertThat(((StatusChangeResult.Refused) result).message()).isEqualTo(UserMessages.STATUS_CHANGE_NOT_ALLOWED);
        assertThat(fx.status(order)).isEqualTo(from);
        assertThat(fx.stock(koshari)).isEqualTo(5);
    }

    @ParameterizedTest(name = "target \"{0}\" is refused")
    @ValueSource(strings = {"BANANA", "AWAITING_PAYMENT", "NEW", "preparing", ""})
    @DisplayName("An unknown target, AWAITING_PAYMENT or the same status is refused")
    void strangeTargets(String target) {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);

        assertThat(service.advance(order.getOrderNumber(), target)).isInstanceOf(StatusChangeResult.Refused.class);
        assertThat(service.advance(order.getOrderNumber(), null)).isInstanceOf(StatusChangeResult.Refused.class);
        assertThat(fx.status(order)).isEqualTo(OrderStatus.NEW);
    }

    @Test
    @DisplayName("Cancelling a NEW order of 2 Koshari (5 left) and 1 Basbousa (0 left) returns the stock: 7 and 1")
    void cancelReturnsStock() {
        MenuItem basbousa = fx.dish("Basbousa", "30.00", 0);
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2, basbousa, 1);

        StatusChangeResult result = service.cancel(order.getOrderNumber());

        assertThat(result).isInstanceOf(StatusChangeResult.Changed.class);
        assertThat(result.row().status()).isEqualTo("CANCELLED");
        assertThat(fx.status(order)).isEqualTo(OrderStatus.CANCELLED);
        assertThat(fx.stock(koshari)).isEqualTo(7);
        assertThat(fx.stock(basbousa)).isEqualTo(1);
    }

    @ParameterizedTest(name = "{0} can be cancelled")
    @ValueSource(strings = {"PREPARING", "OUT_FOR_DELIVERY"})
    @DisplayName("PREPARING and OUT_FOR_DELIVERY orders can be cancelled too")
    void cancelLaterSteps(OrderStatus status) {
        CustomerOrder order = fx.cash(status, StaffFixtures.T0, koshari, 2);

        assertThat(service.cancel(order.getOrderNumber())).isInstanceOf(StatusChangeResult.Changed.class);
        assertThat(fx.stock(koshari)).isEqualTo(7);
    }

    @ParameterizedTest(name = "a {0} order cannot be cancelled")
    @ValueSource(strings = {"DELIVERED", "CANCELLED"})
    @DisplayName("DELIVERED and CANCELLED orders cannot be cancelled, and no stock is added")
    void cancelRefused(OrderStatus status) {
        CustomerOrder order = fx.cash(status, StaffFixtures.T0, koshari, 2);

        StatusChangeResult result = service.cancel(order.getOrderNumber());

        assertThat(result).isInstanceOf(StatusChangeResult.Refused.class);
        assertThat(((StatusChangeResult.Refused) result).message()).isEqualTo(UserMessages.STATUS_CHANGE_NOT_ALLOWED);
        assertThat(fx.status(order)).isEqualTo(status);
        assertThat(fx.stock(koshari)).isEqualTo(5);
    }

    @Test
    @DisplayName("A hidden dish gets its stock back and stays hidden")
    void hiddenDishStaysHidden() {
        MenuItem fatta = fx.dish("Fatta", "70.00", 0, false, Category.MAINS);
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, fatta, 3);

        service.cancel(order.getOrderNumber());

        MenuItem after = fx.reload(fatta);
        assertThat(after.getStock()).isEqualTo(3);
        assertThat(after.isActive()).isFalse();
    }

    @Test
    @DisplayName("Returned stock never goes over 10,000: 9,999 + 2 = 10,000")
    void stockCapped() {
        MenuItem full = fx.dish("Tea", "10.00", 9_999);
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, full, 2);

        service.cancel(order.getOrderNumber());

        assertThat(fx.stock(full)).isEqualTo(10_000);
    }

    @Test
    @DisplayName("A paid card order stays paid when staff cancel it, and its lines, prices and total are kept")
    void paidCardStaysPaid() {
        CustomerOrder order = fx.order(PaymentMethod.CARD, OrderStatus.PREPARING, true, StaffFixtures.T0, "A",
                koshari, 2);

        service.cancel(order.getOrderNumber());

        CustomerOrder after = transaction.execute(status -> {
            CustomerOrder fresh = fx.reload(order);
            fresh.getLines().size();
            return fresh;
        });
        assertThat(after.isPaid()).isTrue();
        assertThat(after.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(after.getTotal()).isEqualByComparingTo("130.00");
        assertThat(after.getLines()).extracting(OrderLine::getItemName, OrderLine::getQuantity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Koshari", 2));
        assertThat(after.getLines().get(0).getUnitPrice()).isEqualByComparingTo("65.00");
    }

    @Test
    @DisplayName("The F4 cancel of a card order waiting for payment still returns its stock as before")
    void f4CancelUnchanged() {
        CustomerOrder order = fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, StaffFixtures.T0,
                "A", koshari, 2);

        transaction.executeWithoutResult(status ->
                orderService.cancel(orders.findById(order.getId()).orElseThrow()));

        assertThat(fx.status(order)).isEqualTo(OrderStatus.CANCELLED);
        assertThat(fx.stock(koshari)).isEqualTo(7);
    }
}
