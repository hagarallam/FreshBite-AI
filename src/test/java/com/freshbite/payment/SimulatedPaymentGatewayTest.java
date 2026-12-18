package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.freshbite.order.CustomerOrder;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

@DisplayName("Practice payment sessions (F4, research.md R11)")
class SimulatedPaymentGatewayTest {

    private static final Instant PLACED = Instant.parse("2026-12-18T10:00:00Z");

    /** A clock the test can move forward. */
    private static final class MovingClock extends Clock {
        private Instant now = PLACED;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MovingClock clock = new MovingClock();
    private final SimulatedPaymentGateway gateway = new SimulatedPaymentGateway(clock);

    @Test
    @DisplayName("A new session is open, goes to its practice page, and can be paid once")
    void openThenPaid() {
        CheckoutSession session = gateway.createCheckout(order(), null);

        assertThat(session.sessionId()).startsWith("sim_");
        assertThat(session.redirectUrl()).isEqualTo("/payment/simulated/" + session.sessionId());
        assertThat(gateway.status(session.sessionId())).isEqualTo(ProviderStatus.OPEN);
        assertThat(gateway.markPaidByVisitor(session.sessionId())).isTrue();
        assertThat(gateway.status(session.sessionId())).isEqualTo(ProviderStatus.PAID);
        assertThat(gateway.markPaidByVisitor(session.sessionId())).isFalse();
        assertThat(gateway.practice()).isTrue();
    }

    @Test
    @DisplayName("After 30 minutes the session is closed and cannot be paid")
    void expiresAfter30Minutes() {
        CheckoutSession session = gateway.createCheckout(order(), null);

        clock.now = PLACED.plus(Duration.ofMinutes(30)).plusSeconds(1);

        assertThat(gateway.status(session.sessionId())).isEqualTo(ProviderStatus.CLOSED);
        assertThat(gateway.markPaidByVisitor(session.sessionId())).isFalse();
    }

    @Test
    @DisplayName("Closing an open session makes it CLOSED; closing a paid one keeps it PAID")
    void expire() {
        CheckoutSession open = gateway.createCheckout(order(), null);
        CheckoutSession paid = gateway.createCheckout(order(), null);
        gateway.markPaidByVisitor(paid.sessionId());

        assertThat(gateway.expire(open.sessionId())).isEqualTo(ProviderStatus.CLOSED);
        assertThat(gateway.markPaidByVisitor(open.sessionId())).isFalse();
        assertThat(gateway.expire(paid.sessionId())).isEqualTo(ProviderStatus.PAID);
    }

    @Test
    @DisplayName("An unknown session is CLOSED")
    void unknown() {
        assertThat(gateway.status("sim_unknown")).isEqualTo(ProviderStatus.CLOSED);
        assertThat(gateway.current("sim_unknown")).isEmpty();
    }

    private static CustomerOrder order() {
        CustomerOrder order = new CustomerOrder(OrderService.newPublicId(), "Mona", "+971501234567",
                "Villa 12, Dubai", PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, PLACED);
        order.addLine(1L, "Koshari", new BigDecimal("65.00"), 2);
        order.addLine(2L, "Basbousa", new BigDecimal("30.00"), 1);
        return order;
    }
}
