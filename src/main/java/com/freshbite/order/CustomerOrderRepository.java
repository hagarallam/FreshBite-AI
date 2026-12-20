package com.freshbite.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Long> {

    /** The order behind a private link (R-8). */
    Optional<CustomerOrder> findByPublicId(String publicId);

    /** The card order paid through this provider session. */
    Optional<CustomerOrder> findByStripeSessionId(String stripeSessionId);

    /** Locks the order row, so two payment confirmations never change it at once (research.md R9). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> findByIdForUpdate(@Param("id") Long id);

    /**
     * The staff list (F5, research.md R6): every cash order, and every card order once it is paid,
     * newest first; the same time puts the higher id (order number) first. A listed order never
     * leaves the list, so a count tells whether new orders came in (research.md R5).
     */
    @Query(value = "select o from CustomerOrder o where o.paymentMethod = com.freshbite.order.PaymentMethod.CASH"
            + " or o.paid = true order by o.createdAt desc, o.id desc",
            countQuery = "select count(o) from CustomerOrder o where o.paymentMethod = com.freshbite.order.PaymentMethod.CASH"
            + " or o.paid = true")
    Page<CustomerOrder> findStaffList(Pageable pageable);

    @Query("select count(o) from CustomerOrder o where o.paymentMethod = com.freshbite.order.PaymentMethod.CASH"
            + " or o.paid = true")
    long countStaffList();

    /** An order by its number, as staff URLs name it (never the plain id). */
    Optional<CustomerOrder> findByOrderNumber(String orderNumber);

    /** Locks the order row before staff change it, so two tabs or a double click act once (research.md R7). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.orderNumber = :orderNumber")
    Optional<CustomerOrder> findByOrderNumberForUpdate(@Param("orderNumber") String orderNumber);

    /**
     * "My orders" (F7, research.md R10): the orders linked to this account, newest first; the same
     * time puts the higher id (order number) first. Served by index {@code ix_order_customer}.
     */
    @Query("select o from CustomerOrder o where o.customerId = :customerId order by o.createdAt desc, o.id desc")
    List<CustomerOrder> findByCustomerId(@Param("customerId") Long customerId, Pageable pageable);

    /**
     * One order of this account (F7, research.md R11): the ownership check is part of the query, so
     * another customer's order or a guest order is simply not found.
     */
    Optional<CustomerOrder> findByOrderNumberAndCustomerId(String orderNumber, Long customerId);

    /** How many orders are linked to this account (F7). */
    long countByCustomerId(Long customerId);

    /** The number of items (sum of quantities) of each given order, in one grouped query (research.md R10). */
    @Query("select l.order.id as orderId, sum(l.quantity) as items from OrderLine l"
            + " where l.order.id in :orderIds group by l.order.id")
    List<ItemCount> itemCounts(@Param("orderIds") Collection<Long> orderIds);

    /** One row of {@link #itemCounts}. */
    interface ItemCount {
        Long getOrderId();

        Long getItems();
    }

    /**
     * The lines of every counted order placed in {@code [start, end)} (F8 FR-010, FR-011;
     * specs/005-sales-reports research.md R2): status NEW, PREPARING, OUT_FOR_DELIVERY or DELIVERED,
     * and a cash order or a paid card order. Only the fields a report needs: no customer column is
     * read. Served by index {@code ix_order_created}.
     */
    @Query("select o.id as orderId, o.createdAt as createdAt, o.paymentMethod as paymentMethod,"
            + " l.menuItemId as menuItemId, l.itemName as itemName, l.unitPrice as unitPrice,"
            + " l.quantity as quantity"
            + " from OrderLine l join l.order o"
            + " where o.createdAt >= :start and o.createdAt < :end"
            + " and o.status in (com.freshbite.order.OrderStatus.NEW, com.freshbite.order.OrderStatus.PREPARING,"
            + " com.freshbite.order.OrderStatus.OUT_FOR_DELIVERY, com.freshbite.order.OrderStatus.DELIVERED)"
            + " and (o.paymentMethod = com.freshbite.order.PaymentMethod.CASH or o.paid = true)"
            + " order by o.createdAt, o.id, l.id")
    List<ReportLine> reportLines(@Param("start") Instant start, @Param("end") Instant end);

    /** One row of {@link #reportLines}: an order line with the order fields a report needs. */
    interface ReportLine {
        Long getOrderId();

        Instant getCreatedAt();

        PaymentMethod getPaymentMethod();

        Long getMenuItemId();

        String getItemName();

        BigDecimal getUnitPrice();

        Integer getQuantity();
    }

    List<CustomerOrder> findByStatusAndCreatedAtLessThanEqualOrderByCreatedAtAsc(OrderStatus status, Instant before);

    /** Card orders still waiting for payment that were placed at or before the given time (FR-040). */
    default List<CustomerOrder> findAwaitingPaymentCreatedBefore(Instant before) {
        return findByStatusAndCreatedAtLessThanEqualOrderByCreatedAtAsc(OrderStatus.AWAITING_PAYMENT, before);
    }
}
