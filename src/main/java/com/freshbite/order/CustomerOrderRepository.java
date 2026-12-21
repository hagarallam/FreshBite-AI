package com.freshbite.order;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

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

    List<CustomerOrder> findByStatusAndCreatedAtLessThanEqualOrderByCreatedAtAsc(OrderStatus status, Instant before);

    /** Card orders still waiting for payment that were placed at or before the given time (FR-040). */
    default List<CustomerOrder> findAwaitingPaymentCreatedBefore(Instant before) {
        return findByStatusAndCreatedAtLessThanEqualOrderByCreatedAtAsc(OrderStatus.AWAITING_PAYMENT, before);
    }
}
