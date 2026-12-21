package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import com.freshbite.cart.Cart;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.OrderStatus;

@DisplayName("The 30-minute job for unpaid card orders (F4, FR-040)")
class UnpaidOrderJobTest extends CardOrderTestBase {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("At 29:59 the order is left waiting and its payment page stays open")
    void before30Minutes() {
        CustomerOrder order = placeCardOrder();

        int settled = runAt(order.getCreatedAt().plus(Duration.ofMinutes(30)).minusSeconds(1));

        assertThat(settled).isZero();
        assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        assertThat(gateway.expired()).isEmpty();
    }

    @Test
    @DisplayName("At 30:00 the order is CANCELLED, the stock returned, the payment page closed and no cart refilled")
    void at30Minutes() {
        Cart cart = new Cart();
        CustomerOrder order = place(CARD_FORM, cart);

        int settled = runAt(order.getCreatedAt().plus(Duration.ofMinutes(30)));

        assertThat(settled).isEqualTo(1);
        CustomerOrder after = order(order.getPublicId());
        assertThat(after.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(after.isPaid()).isFalse();
        assertThat(stockOf(koshari)).isEqualTo(30);
        assertThat(stockOf(basbousa)).isEqualTo(20);
        assertThat(gateway.expired()).containsExactly(order.getStripeSessionId());
        assertThat(cart.lines()).isEmpty();
    }

    @Test
    @DisplayName("The provider says PAID: the order is marked paid instead of cancelled")
    void paidInstead() {
        CustomerOrder order = placeCardOrder();
        gateway.answer(order.getStripeSessionId(), ProviderStatus.PAID);

        runAt(order.getCreatedAt().plus(Duration.ofMinutes(31)));

        CustomerOrder after = order(order.getPublicId());
        assertThat(after.getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(after.isPaid()).isTrue();
        assertThat(stockOf(koshari)).isEqualTo(28);
    }

    @Test
    @DisplayName("Provider unreachable: the order is skipped, then settled on the next run")
    void unreachableThenNextRun() {
        CustomerOrder order = placeCardOrder();
        Instant later = order.getCreatedAt().plus(Duration.ofMinutes(31));
        gateway.unavailable(true);

        assertThat(runAt(later)).isZero();
        assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);

        gateway.unavailable(false);
        assertThat(runAt(later.plusSeconds(60))).isEqualTo(1);
        assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("An error on order A does not stop order B")
    void errorOnOneOrder() {
        CustomerOrder a = placeCardOrder();
        CustomerOrder b = placeCardOrder();
        gateway.broken(a.getStripeSessionId());

        int settled = runAt(b.getCreatedAt().plus(Duration.ofMinutes(31)));

        assertThat(settled).isEqualTo(1);
        assertThat(order(a.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        assertThat(order(b.getPublicId()).getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("Closing the payment page answers \"session already complete\": the order is marked paid, never cancelled")
    void alreadyComplete() {
        CustomerOrder order = placeCardOrder();
        gateway.paidDuringExpire(true);

        runAt(order.getCreatedAt().plus(Duration.ofMinutes(31)));

        CustomerOrder after = order(order.getPublicId());
        assertThat(after.getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(after.isPaid()).isTrue();
        assertThat(stockOf(koshari)).isEqualTo(28);
    }

    @Test
    @DisplayName("Cash orders are never touched, however old")
    void cashUntouched() {
        CustomerOrder order = place(CASH_FORM, new Cart());

        runAt(order.getCreatedAt().plus(Duration.ofHours(5)));

        assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(stockOf(koshari)).isEqualTo(28);
    }

    @Test
    @DisplayName("The job runs the rule with the time from its clock; in tests the every-minute schedule is off")
    void jobUsesItsClock() {
        CustomerOrder order = placeCardOrder();
        Clock fixed = Clock.fixed(order.getCreatedAt().plus(Duration.ofMinutes(30)), ZoneOffset.UTC);

        new UnpaidOrderJob(paymentService, fixed).run();

        assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(context.getBeanNamesForType(UnpaidOrderJob.class)).isEmpty();
    }

    private int runAt(Instant now) {
        return paymentService.cancelExpiredUnpaid(now);
    }
}
