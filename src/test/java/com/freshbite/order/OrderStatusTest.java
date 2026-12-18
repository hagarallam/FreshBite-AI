package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Order statuses and their customer labels (R-3, FR-019a)")
class OrderStatusTest {

    @ParameterizedTest(name = "{0} is shown to customers as \"{1}\"")
    @CsvSource({
            "AWAITING_PAYMENT, Waiting for payment",
            "NEW, Received",
            "PREPARING, Being prepared",
            "OUT_FOR_DELIVERY, On the way",
            "DELIVERED, Delivered",
            "CANCELLED, Cancelled"})
    @DisplayName("Each status has exactly the plain label from FR-019a")
    void customerLabels(OrderStatus status, String label) {
        assertThat(status.customerLabel()).isEqualTo(label);
    }

    @Test
    @DisplayName("There are exactly six statuses")
    void sixStatuses() {
        assertThat(OrderStatus.values()).hasSize(6);
    }

    @Test
    @DisplayName("A card order waiting for payment may become NEW (paid) or CANCELLED")
    void awaitingPaymentMoves() {
        assertThat(OrderStatus.AWAITING_PAYMENT.canMoveTo(OrderStatus.NEW)).isTrue();
        assertThat(OrderStatus.AWAITING_PAYMENT.canMoveTo(OrderStatus.CANCELLED)).isTrue();
    }

    @Test
    @DisplayName("NEW can never go back to waiting for payment, and CANCELLED is never reopened")
    void refusedMoves() {
        assertThat(OrderStatus.NEW.canMoveTo(OrderStatus.AWAITING_PAYMENT)).isFalse();
        assertThat(OrderStatus.CANCELLED.canMoveTo(OrderStatus.NEW)).isFalse();
        assertThat(OrderStatus.CANCELLED.canMoveTo(OrderStatus.AWAITING_PAYMENT)).isFalse();
        assertThat(OrderStatus.AWAITING_PAYMENT.canMoveTo(OrderStatus.DELIVERED)).isFalse();
    }
}
