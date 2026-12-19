package com.freshbite.account;

import static com.freshbite.account.AccountOrderFixtures.PLACED;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.common.UserMessages;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;
import com.freshbite.support.MutableClockConfig;

/** "My orders" (F7 US5; plan.md test plan "My orders"; research.md R10, R12). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("My orders: only the customer's own orders, newest first, 10 per page, with plain labels (F7)")
class AccountOrderServiceTest {

    @Autowired
    private AccountOrderService service;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerPasswordHasher hasher;

    private AccountOrderFixtures fixtures;
    private CustomerAccount sara;
    private CustomerAccount omar;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        accounts.deleteAll();
        AccountFixtures people = new AccountFixtures(accounts, hasher);
        sara = people.account("sara@example.com");
        omar = people.account("omar@example.com");
        fixtures = new AccountOrderFixtures(orders);
    }

    private List<String> numbers(AccountOrdersPage page) {
        return page.rows().stream().map(AccountOrderRow::orderNumber).toList();
    }

    private void saraHas(int count) {
        for (int i = 0; i < count; i++) {
            fixtures.owned(sara, PLACED.plusSeconds(i * 60L));
        }
    }

    private AccountOrderRow onlyRow() {
        AccountOrdersPage page = service.list(sara.getId(), "1");
        assertThat(page.rows()).hasSize(1);
        return page.rows().get(0);
    }

    @Test
    @DisplayName("F7 example: Sara has 3 orders and sees them newest first")
    void exampleNewestFirst() {
        CustomerOrder oldest = fixtures.owned(sara, PLACED);
        CustomerOrder middle = fixtures.owned(sara, PLACED.plusSeconds(3600));
        CustomerOrder newest = fixtures.owned(sara, PLACED.plusSeconds(7200));

        AccountOrdersPage page = service.list(sara.getId(), null);

        assertThat(numbers(page)).containsExactly(newest.getOrderNumber(), middle.getOrderNumber(),
                oldest.getOrderNumber());
        assertThat(page.pageNumber()).isEqualTo(1);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.empty()).isFalse();
    }

    @Test
    @DisplayName("Another customer's orders are never listed, even when there are many of them")
    void onlyOwnOrders() {
        CustomerOrder own = fixtures.owned(sara, PLACED);
        for (int i = 0; i < 25; i++) {
            fixtures.owned(omar, PLACED.plusSeconds(i));
        }

        assertThat(numbers(service.list(sara.getId(), "1"))).containsExactly(own.getOrderNumber());
        assertThat(service.list(omar.getId(), "1").rows()).hasSize(10)
                .noneMatch(row -> row.orderNumber().equals(own.getOrderNumber()));
    }

    @Test
    @DisplayName("Guest orders with Sara's mobile, placed before or after she signed up, are never attached")
    void guestOrdersNeverAttached() {
        fixtures.guest(sara, AccountFixtures.CREATED.minusSeconds(3600));
        CustomerOrder own = fixtures.owned(sara, PLACED);
        fixtures.guest(sara, PLACED.plusSeconds(60));

        assertThat(numbers(service.list(sara.getId(), "1"))).containsExactly(own.getOrderNumber());
    }

    @Test
    @DisplayName("25 orders make 3 pages of 10, 10 and 5")
    void pagesOfTen() {
        saraHas(25);

        AccountOrdersPage first = service.list(sara.getId(), "1");
        AccountOrdersPage second = service.list(sara.getId(), "2");
        AccountOrdersPage third = service.list(sara.getId(), "3");

        assertThat(first.rows()).hasSize(10);
        assertThat(second.rows()).hasSize(10);
        assertThat(third.rows()).hasSize(5);
        assertThat(third.totalPages()).isEqualTo(3);
        assertThat(first.hasPrevious()).isFalse();
        assertThat(first.hasNext()).isTrue();
        assertThat(second.hasPrevious()).isTrue();
        assertThat(second.hasNext()).isTrue();
        assertThat(third.hasNext()).isFalse();
        assertThat(second.pageText()).isEqualTo("Page 2 of 3");
        assertThat(numbers(first)).doesNotContainAnyElementsOf(numbers(second));
        assertThat(numbers(second)).doesNotContainAnyElementsOf(numbers(third));
    }

    @ParameterizedTest(name = "page \"{0}\" shows page 1")
    @NullAndEmptySource
    @ValueSource(strings = {"abc", "0", "-1", "1.5", " ", "99999999999"})
    @DisplayName("A page that is not a whole number, 0 or negative shows page 1")
    void wrongPageIsFirst(String pageText) {
        saraHas(25);

        assertThat(service.list(sara.getId(), pageText).pageNumber()).isEqualTo(1);
    }

    @Test
    @DisplayName("A page after the last shows the last page")
    void pastTheEndIsLast() {
        saraHas(25);

        AccountOrdersPage page = service.list(sara.getId(), "99");

        assertThat(page.pageNumber()).isEqualTo(3);
        assertThat(page.rows()).hasSize(5);
    }

    @Test
    @DisplayName("Orders placed in the same second show the higher order number first")
    void sameSecondHigherNumberFirst() {
        CustomerOrder low = fixtures.owned(sara, PLACED);
        CustomerOrder high = fixtures.owned(sara, PLACED);

        assertThat(numbers(service.list(sara.getId(), "1")))
                .containsExactly(high.getOrderNumber(), low.getOrderNumber());
    }

    @Test
    @DisplayName("A row shows the number, the time in Dubai, \"3 items\", the total in AED, the label and Not paid")
    void rowTexts() {
        CustomerOrder order = fixtures.owned(sara, PLACED);

        AccountOrderRow row = onlyRow();

        assertThat(row.orderNumber()).isEqualTo(order.getOrderNumber());
        assertThat(row.placedText()).isEqualTo("18 Dec 2026, 13:30 Dubai time");
        assertThat(row.itemsText()).isEqualTo("3 items");
        assertThat(row.totalText()).isEqualTo("160.00 AED");
        assertThat(row.statusLabel()).isEqualTo("Received");
        assertThat(row.statusKey()).isEqualTo("new");
        assertThat(row.paidText()).isEqualTo("Not paid");
    }

    @Test
    @DisplayName("One dish once reads \"1 item\"")
    void oneItem() {
        fixtures.order(sara.getId(), PaymentMethod.CASH, OrderStatus.NEW, false, PLACED, "Koshari", "65.00", 1);

        assertThat(onlyRow().itemsText()).isEqualTo("1 item");
    }

    @ParameterizedTest(name = "{0} reads \"{1}\"")
    @CsvSource({
        "AWAITING_PAYMENT, Waiting for payment",
        "NEW, Received",
        "PREPARING, Being prepared",
        "OUT_FOR_DELIVERY, On the way",
        "DELIVERED, Delivered",
        "CANCELLED, Cancelled"
    })
    @DisplayName("Every status shows its plain label, never the code")
    void labels(OrderStatus status, String label) {
        fixtures.order(sara.getId(), PaymentMethod.CASH, status, false, PLACED, "Koshari", "65.00", 1);

        AccountOrderRow row = onlyRow();

        assertThat(row.statusLabel()).isEqualTo(label);
        assertThat(row.statusKey()).isEqualTo(status.cssClass());
    }

    @Test
    @DisplayName("A paid card order reads \"Paid\"")
    void paidCard() {
        fixtures.order(sara.getId(), PaymentMethod.CARD, OrderStatus.NEW, true, PLACED, "Koshari", "65.00", 1);

        assertThat(onlyRow().paidText()).isEqualTo("Paid");
    }

    @Test
    @DisplayName("A card order cancelled without payment reads \"Payment failed\" (F7)")
    void unpaidCancelledCardIsPaymentFailed() {
        fixtures.order(sara.getId(), PaymentMethod.CARD, OrderStatus.CANCELLED, false, PLACED, "Koshari", "65.00", 1);

        AccountOrderRow row = onlyRow();

        assertThat(row.statusLabel()).isEqualTo(UserMessages.PAYMENT_FAILED_LABEL).isEqualTo("Payment failed");
        assertThat(row.statusKey()).isEqualTo("cancelled");
        assertThat(row.paidText()).isEqualTo("Not paid");
    }

    @Test
    @DisplayName("A paid card order that staff cancelled reads \"Cancelled\" and \"Paid\"")
    void paidCancelledCardIsCancelled() {
        fixtures.order(sara.getId(), PaymentMethod.CARD, OrderStatus.CANCELLED, true, PLACED, "Koshari", "65.00", 1);

        AccountOrderRow row = onlyRow();

        assertThat(row.statusLabel()).isEqualTo("Cancelled");
        assertThat(row.paidText()).isEqualTo("Paid");
    }

    @Test
    @DisplayName("A cancelled cash order reads \"Cancelled\", not \"Payment failed\"")
    void cancelledCashIsCancelled() {
        fixtures.order(sara.getId(), PaymentMethod.CASH, OrderStatus.CANCELLED, false, PLACED, "Koshari", "65.00", 1);

        assertThat(onlyRow().statusLabel()).isEqualTo("Cancelled");
    }

    @Test
    @DisplayName("With no orders the page is empty: page 1 of 1, no rows")
    void noOrders() {
        fixtures.guest(sara, PLACED);

        AccountOrdersPage page = service.list(sara.getId(), "3");

        assertThat(page.empty()).isTrue();
        assertThat(page.rows()).isEmpty();
        assertThat(page.pageNumber()).isEqualTo(1);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.hasPrevious()).isFalse();
        assertThat(page.hasNext()).isFalse();
    }
}
