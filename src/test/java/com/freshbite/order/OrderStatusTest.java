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

    // ---------- the full table (F5, data-model.md "Enum: OrderStatus") ----------

    @ParameterizedTest(name = "{0} -> {1}: {2}")
    @CsvSource({
            "AWAITING_PAYMENT, AWAITING_PAYMENT, false", "AWAITING_PAYMENT, NEW, true",
            "AWAITING_PAYMENT, PREPARING, false", "AWAITING_PAYMENT, OUT_FOR_DELIVERY, false",
            "AWAITING_PAYMENT, DELIVERED, false", "AWAITING_PAYMENT, CANCELLED, true",
            "NEW, AWAITING_PAYMENT, false", "NEW, NEW, false", "NEW, PREPARING, true",
            "NEW, OUT_FOR_DELIVERY, false", "NEW, DELIVERED, false", "NEW, CANCELLED, true",
            "PREPARING, AWAITING_PAYMENT, false", "PREPARING, NEW, false", "PREPARING, PREPARING, false",
            "PREPARING, OUT_FOR_DELIVERY, true", "PREPARING, DELIVERED, false", "PREPARING, CANCELLED, true",
            "OUT_FOR_DELIVERY, AWAITING_PAYMENT, false", "OUT_FOR_DELIVERY, NEW, false",
            "OUT_FOR_DELIVERY, PREPARING, false", "OUT_FOR_DELIVERY, OUT_FOR_DELIVERY, false",
            "OUT_FOR_DELIVERY, DELIVERED, true", "OUT_FOR_DELIVERY, CANCELLED, true",
            "DELIVERED, AWAITING_PAYMENT, false", "DELIVERED, NEW, false", "DELIVERED, PREPARING, false",
            "DELIVERED, OUT_FOR_DELIVERY, false", "DELIVERED, DELIVERED, false", "DELIVERED, CANCELLED, false",
            "CANCELLED, AWAITING_PAYMENT, false", "CANCELLED, NEW, false", "CANCELLED, PREPARING, false",
            "CANCELLED, OUT_FOR_DELIVERY, false", "CANCELLED, DELIVERED, false", "CANCELLED, CANCELLED, false"})
    @DisplayName("All 36 status pairs follow the table: one step forward, or cancel before delivery")
    void fullTable(OrderStatus from, OrderStatus to, boolean allowed) {
        assertThat(from.canMoveTo(to)).isEqualTo(allowed);
    }

    @Test
    @DisplayName("Staff have one next step: NEW -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED, then none")
    void staffNext() {
        assertThat(OrderStatus.NEW.staffNext()).contains(OrderStatus.PREPARING);
        assertThat(OrderStatus.PREPARING.staffNext()).contains(OrderStatus.OUT_FOR_DELIVERY);
        assertThat(OrderStatus.OUT_FOR_DELIVERY.staffNext()).contains(OrderStatus.DELIVERED);
        assertThat(OrderStatus.AWAITING_PAYMENT.staffNext()).isEmpty();
        assertThat(OrderStatus.DELIVERED.staffNext()).isEmpty();
        assertThat(OrderStatus.CANCELLED.staffNext()).isEmpty();
    }

    @ParameterizedTest(name = "{0}: staff can cancel = {1}")
    @CsvSource({"AWAITING_PAYMENT, false", "NEW, true", "PREPARING, true", "OUT_FOR_DELIVERY, true",
            "DELIVERED, false", "CANCELLED, false"})
    @DisplayName("Staff can cancel only NEW, PREPARING and OUT_FOR_DELIVERY orders")
    void staffCanCancel(OrderStatus status, boolean canCancel) {
        assertThat(status.staffCanCancel()).isEqualTo(canCancel);
    }

    @Test
    @DisplayName("The staff buttons read \"Preparing\", \"Out for delivery\" and \"Delivered\"")
    void staffLabels() {
        assertThat(OrderStatus.PREPARING.staffActionLabel()).isEqualTo("Preparing");
        assertThat(OrderStatus.OUT_FOR_DELIVERY.staffActionLabel()).isEqualTo("Out for delivery");
        assertThat(OrderStatus.DELIVERED.staffActionLabel()).isEqualTo("Delivered");
    }
}
