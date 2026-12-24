package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("Saving and reading orders (customer_order, order_line)")
class CustomerOrderRepositoryTest {

    private static final Instant PLACED = Instant.parse("2026-12-18T10:05:00.123456Z");

    @Autowired
    private CustomerOrderRepository repository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    @DisplayName("An order with two lines is saved and read back by its private link id, lines in order")
    void saveAndReadByPublicId() {
        CustomerOrder order = order(UUID.randomUUID().toString());
        repository.saveAndFlush(order);
        entityManager.clear();

        CustomerOrder read = repository.findByPublicId(order.getPublicId()).orElseThrow();

        assertThat(read.getCustomerName()).isEqualTo("Mona Ahmed");
        assertThat(read.getMobile()).isEqualTo("+971501234567");
        assertThat(read.getLines()).extracting(OrderLine::getItemName).containsExactly("Koshari", "Basbousa");
        assertThat(read.getLines()).extracting(OrderLine::getQuantity).containsExactly(2, 1);
    }

    @Test
    @DisplayName("Totals and unit prices keep 2 decimals: 160.00 and 65.00")
    void moneyKeepsTwoDecimals() {
        CustomerOrder order = repository.saveAndFlush(order(UUID.randomUUID().toString()));
        entityManager.clear();

        CustomerOrder read = repository.findById(order.getId()).orElseThrow();

        assertThat(read.getTotal().toPlainString()).isEqualTo("160.00");
        assertThat(read.getLines().get(0).getUnitPrice().toPlainString()).isEqualTo("65.00");
        assertThat(read.getLines().get(0).lineTotal().toPlainString()).isEqualTo("130.00");
    }

    @Test
    @DisplayName("The time placed is read back as exactly the same moment")
    void createdAtRoundTrip() {
        CustomerOrder order = repository.saveAndFlush(order(UUID.randomUUID().toString()));
        entityManager.clear();

        assertThat(repository.findById(order.getId()).orElseThrow().getCreatedAt()).isEqualTo(PLACED);
    }

    @Test
    @DisplayName("Two orders can never share the same private link id")
    void publicIdIsUnique() {
        String publicId = UUID.randomUUID().toString();
        repository.saveAndFlush(order(publicId));

        assertThatThrownBy(() -> repository.saveAndFlush(order(publicId)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("A card order is found by its payment session id")
    void findByStripeSessionId() {
        CustomerOrder order = new CustomerOrder(UUID.randomUUID().toString(), "Mona Ahmed", "+971501234567",
                "12 Al Wasl Rd, Dubai", PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, PLACED);
        order.addLine(1L, "Koshari", new BigDecimal("65.00"), 1);
        order.setStripeSessionId("sim_abc");
        repository.saveAndFlush(order);

        assertThat(repository.findByStripeSessionId("sim_abc")).map(CustomerOrder::getPublicId)
                .contains(order.getPublicId());
        assertThat(repository.findByStripeSessionId("cs_test_fake")).isEmpty();
    }

    @Test
    @DisplayName("Only card orders still waiting for payment and placed before the given time are listed")
    void awaitingPaymentBefore() {
        CustomerOrder old = new CustomerOrder(UUID.randomUUID().toString(), "Mona Ahmed", "+971501234567",
                "12 Al Wasl Rd, Dubai", PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, PLACED);
        old.addLine(1L, "Koshari", new BigDecimal("65.00"), 1);
        CustomerOrder recent = new CustomerOrder(UUID.randomUUID().toString(), "Mona Ahmed", "+971501234567",
                "12 Al Wasl Rd, Dubai", PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, PLACED.plusSeconds(3600));
        recent.addLine(1L, "Koshari", new BigDecimal("65.00"), 1);
        CustomerOrder cash = order(UUID.randomUUID().toString());
        repository.saveAndFlush(old);
        repository.saveAndFlush(recent);
        repository.saveAndFlush(cash);

        List<CustomerOrder> found = repository.findAwaitingPaymentCreatedBefore(PLACED.plusSeconds(60));

        assertThat(found).extracting(CustomerOrder::getPublicId).containsExactly(old.getPublicId());
    }

    @Test
    @DisplayName("The order table has only the columns of data-model.md: no email, birthday or card data (PRI-1)")
    void onlyTheNeededColumns() {
        @SuppressWarnings("unchecked")
        List<String> columns = entityManager.getEntityManager().createNativeQuery(
                "select lower(column_name) from information_schema.columns where lower(table_name) = 'customer_order'")
                .getResultList();

        assertThat(columns).containsExactlyInAnyOrder("id", "public_id", "order_number", "customer_id",
                "customer_name", "mobile", "address", "status", "payment_method", "paid", "stripe_session_id",
                "total", "created_at");
    }

    @Test
    @DisplayName("An order placed while logged in keeps its customer account number (customer_id)")
    void customerIdStored() {
        CustomerOrder order = order(UUID.randomUUID().toString());
        order.linkToCustomer(42L);
        CustomerOrder saved = repository.saveAndFlush(order);
        entityManager.clear();

        assertThat(repository.findById(saved.getId()).orElseThrow().getCustomerId()).isEqualTo(42L);
    }

    @Test
    @DisplayName("A guest order has no customer account number")
    void guestOrderHasNoCustomer() {
        CustomerOrder saved = repository.saveAndFlush(order(UUID.randomUUID().toString()));
        entityManager.clear();

        assertThat(repository.findById(saved.getId()).orElseThrow().getCustomerId()).isNull();
    }

    @Test
    @DisplayName("The report lines hold only counted orders: cash, or card once paid, and never cancelled or awaiting payment (F8)")
    void reportLinesOnlyCountedOrders() {
        CustomerOrder cashNew = reportOrder(PaymentMethod.CASH, OrderStatus.NEW, false, PLACED, "Cash new");
        reportOrder(PaymentMethod.CASH, OrderStatus.DELIVERED, false, PLACED, "Cash delivered");
        CustomerOrder cardPaid = reportOrder(PaymentMethod.CARD, OrderStatus.PREPARING, true, PLACED, "Card paid");
        reportOrder(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, PLACED, "Card awaiting");
        reportOrder(PaymentMethod.CASH, OrderStatus.CANCELLED, false, PLACED, "Cash cancelled");
        reportOrder(PaymentMethod.CARD, OrderStatus.CANCELLED, false, PLACED, "Card cancelled unpaid");
        reportOrder(PaymentMethod.CARD, OrderStatus.CANCELLED, true, PLACED, "Card cancelled paid");
        entityManager.clear();

        List<CustomerOrderRepository.ReportLine> lines =
                repository.reportLines(PLACED.minusSeconds(60), PLACED.plusSeconds(60));

        assertThat(lines).extracting(CustomerOrderRepository.ReportLine::getItemName)
                .containsExactlyInAnyOrder("Cash new", "Cash delivered", "Card paid");
        assertThat(lines).extracting(CustomerOrderRepository.ReportLine::getOrderId)
                .contains(cashNew.getId(), cardPaid.getId());
    }

    @Test
    @DisplayName("The report range includes an order placed exactly at its start and leaves out one placed exactly at its end (F8)")
    void reportLinesHalfOpenRange() {
        Instant start = Instant.parse("2026-12-17T20:00:00Z");
        Instant end = Instant.parse("2026-12-18T20:00:00Z");
        reportOrder(PaymentMethod.CASH, OrderStatus.NEW, false, start, "At start");
        reportOrder(PaymentMethod.CASH, OrderStatus.NEW, false, end.minusNanos(1000), "Just before end");
        reportOrder(PaymentMethod.CASH, OrderStatus.NEW, false, end, "At end");
        reportOrder(PaymentMethod.CASH, OrderStatus.NEW, false, start.minusNanos(1000), "Just before start");
        entityManager.clear();

        assertThat(repository.reportLines(start, end)).extracting(CustomerOrderRepository.ReportLine::getItemName)
                .containsExactly("At start", "Just before end");
    }

    @Test
    @DisplayName("The report lines carry the name and price copied into the order, with the dish id, payment method and time (F8)")
    void reportLinesCarryCopiedValues() {
        CustomerOrder order = new CustomerOrder(UUID.randomUUID().toString(), "Mona Ahmed", "+971501234567",
                "12 Al Wasl Rd, Dubai", PaymentMethod.CASH, OrderStatus.NEW, PLACED);
        order.addLine(7L, "Koshari (old name)", new BigDecimal("60.00"), 3);
        repository.saveAndFlush(order);
        entityManager.clear();

        CustomerOrderRepository.ReportLine line =
                repository.reportLines(PLACED.minusSeconds(1), PLACED.plusSeconds(1)).get(0);

        assertThat(line.getMenuItemId()).isEqualTo(7L);
        assertThat(line.getItemName()).isEqualTo("Koshari (old name)");
        assertThat(line.getUnitPrice().toPlainString()).isEqualTo("60.00");
        assertThat(line.getQuantity()).isEqualTo(3);
        assertThat(line.getPaymentMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(line.getCreatedAt()).isEqualTo(PLACED);
    }

    /** One order with one line named {@code lineName}, reaching its status the allowed way. */
    private CustomerOrder reportOrder(PaymentMethod method, OrderStatus status, boolean paid, Instant placed,
            String lineName) {
        OrderStatus start = method == PaymentMethod.CASH ? OrderStatus.NEW : OrderStatus.AWAITING_PAYMENT;
        CustomerOrder order = new CustomerOrder(UUID.randomUUID().toString(), "Mona Ahmed", "+971501234567",
                "12 Al Wasl Rd, Dubai", method, start, placed);
        order.addLine(1L, lineName, new BigDecimal("65.00"), 1);
        if (paid) {
            order.markPaid();
        }
        if (status != start) {
            if (status != OrderStatus.CANCELLED && start == OrderStatus.AWAITING_PAYMENT) {
                order.moveTo(OrderStatus.NEW);
            }
            for (OrderStatus next : List.of(OrderStatus.PREPARING, OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED)) {
                if (order.getStatus() == status || status == OrderStatus.CANCELLED) {
                    break;
                }
                order.moveTo(next);
            }
            if (status == OrderStatus.CANCELLED) {
                order.moveTo(OrderStatus.CANCELLED);
            }
        }
        return repository.saveAndFlush(order);
    }

    private static CustomerOrder order(String publicId) {
        CustomerOrder order = new CustomerOrder(publicId, "Mona Ahmed", "+971501234567", "12 Al Wasl Rd, Dubai",
                PaymentMethod.CASH, OrderStatus.NEW, PLACED);
        order.addLine(1L, "Koshari", new BigDecimal("65.00"), 2);
        order.addLine(2L, "Basbousa", new BigDecimal("30.00"), 1);
        return order;
    }
}
