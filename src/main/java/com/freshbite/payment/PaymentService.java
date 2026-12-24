package com.freshbite.payment;

import java.io.Serial;
import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.freshbite.common.OrderNotFoundException;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;

/**
 * Every card payment rule (F4; research.md R9, R10). The return address is never trusted: an
 * order becomes paid only when the provider itself says so (R-6), through the return page or the
 * signed webhook.
 *
 * <p>Settling an order always asks the provider first, outside any transaction and without locks,
 * and only then locks the order row in a short transaction of its own. Two confirmations at once
 * (return page and webhook) therefore change the order once (FR-027).
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    /** An unpaid card order is cancelled after this long (FR-040). */
    public static final Duration PAYMENT_WINDOW = Duration.ofMinutes(30);

    private final CustomerOrderRepository orders;
    private final OrderService orderService;
    private final PaymentGateway gateway;
    private final TransactionTemplate transaction;

    public PaymentService(CustomerOrderRepository orders, OrderService orderService, PaymentGateway gateway,
            PlatformTransactionManager transactionManager) {
        this.orders = orders;
        this.orderService = orderService;
        this.gateway = gateway;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    // ---------- results ----------

    public enum ReturnOutcome { UNKNOWN, PAID, NOT_PAID }

    /** What the return page found. {@code publicId} is null for an unknown session. */
    public record ReturnResult(ReturnOutcome outcome, String publicId) {
    }

    public enum CancelOutcome {
        /** Cancelled now: stock returned, the payment page closed. */
        CANCELLED,
        /** The provider says it was paid: marked paid instead of cancelled. */
        PAID,
        /** Already paid or cancelled before: nothing changed. */
        NOT_PENDING,
        /** The provider could not be asked: nothing changed; the 30-minute job settles it later. */
        UNAVAILABLE
    }

    /**
     * @param lines   dish id → quantity of a cancelled order, for the cart refill (FR-030); empty otherwise
     * @param prefill the cancelled order's details for the checkout form; null otherwise
     */
    public record CancelResult(CancelOutcome outcome, String publicId, Map<Long, Integer> lines, Prefill prefill) {
    }

    /**
     * The address to fill in again after a failed payment (contracts "GET /checkout"). Name and
     * mobile are shown from the account, so only the address is carried (US5, data-model.md
     * {@code PaymentService.Prefill}).
     */
    public record Prefill(String address) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    // ---------- return page and webhook ----------

    /** {@code GET /payment/return}: asks the provider; only PAID marks the order paid (FR-024, FR-025). */
    public ReturnResult confirmReturn(String sessionId) {
        Optional<CustomerOrder> found = sessionId == null || sessionId.isBlank() ? Optional.empty()
                : orders.findByStripeSessionId(sessionId);
        if (found.isEmpty()) {
            log.info("Payment return for an unknown payment session: nothing changed");
            return new ReturnResult(ReturnOutcome.UNKNOWN, null);
        }
        CustomerOrder order = found.get();
        ProviderStatus status;
        try {
            status = gateway.status(sessionId);
        } catch (PaymentUnavailableException e) {
            log.info("Order {}: payment provider unreachable on return; left as it is", order.getOrderNumber());
            status = ProviderStatus.OPEN;
        }
        if (status == ProviderStatus.PAID) {
            markPaid(sessionId);
            return new ReturnResult(ReturnOutcome.PAID, order.getPublicId());
        }
        log.info("Order {}: payment not confirmed on return", order.getOrderNumber());
        return new ReturnResult(ReturnOutcome.NOT_PAID, order.getPublicId());
    }

    /**
     * The provider confirmed the payment (return page with PAID, or the signed webhook). Waiting →
     * NEW and paid. Already paid: no change (FR-027). Cancelled: paid is recorded, the order stays
     * cancelled and no stock is taken again, so staff can refund it (FR-031).
     *
     * @return the order's public id, or empty for an unknown session
     */
    public Optional<String> markPaid(String sessionId) {
        Optional<CustomerOrder> found = orders.findByStripeSessionId(sessionId);
        if (found.isEmpty()) {
            log.info("Payment confirmation for an unknown payment session: nothing changed");
            return Optional.empty();
        }
        Long id = found.get().getId();
        return Optional.ofNullable(transaction.execute(status -> {
            CustomerOrder order = orders.findByIdForUpdate(id).orElseThrow();
            if (order.getStatus() == OrderStatus.AWAITING_PAYMENT) {
                order.markPaid();
                order.moveTo(OrderStatus.NEW);
                log.info("Order {} paid", order.getOrderNumber());
            } else if (order.getStatus() == OrderStatus.CANCELLED && !order.isPaid()) {
                order.markPaid();
                log.warn("Order {} was paid after it was cancelled: refund it in the Stripe dashboard",
                        order.getOrderNumber());
            }
            return order.getPublicId();
        }));
    }

    // ---------- cancel, Back and the 30-minute job ----------

    /**
     * The customer gave up the payment: Cancel on the payment page, or browser Back to the checkout
     * (FR-028, research.md R9). Anyone with the private link may cancel its unpaid payment.
     *
     * @throws OrderNotFoundException for an unknown or malformed public id
     */
    public CancelResult cancelByCustomer(String publicId) {
        if (!OrderService.isPublicId(publicId)) {
            throw new OrderNotFoundException();
        }
        CustomerOrder order = orders.findByPublicId(publicId).orElseThrow(OrderNotFoundException::new);
        if (order.getStatus() != OrderStatus.AWAITING_PAYMENT) {
            return new CancelResult(CancelOutcome.NOT_PENDING, publicId, Map.of(), null);
        }
        try {
            return settle(order);
        } catch (PaymentUnavailableException e) {
            log.info("Order {}: payment provider unreachable on cancel; left waiting", order.getOrderNumber());
            return new CancelResult(CancelOutcome.UNAVAILABLE, publicId, Map.of(), null);
        }
    }

    /**
     * Cancels the card orders placed at or before {@code now − 30 min} that are still unpaid
     * (FR-040). Each order is settled on its own: an unreachable provider or an error skips that
     * order until the next run, and never stops the others. The cart is not refilled.
     *
     * @return how many orders were cancelled or found paid
     */
    public int cancelExpiredUnpaid(Instant now) {
        List<CustomerOrder> due = orders.findAwaitingPaymentCreatedBefore(now.minus(PAYMENT_WINDOW));
        int settled = 0;
        for (CustomerOrder order : due) {
            try {
                CancelOutcome outcome = settle(order).outcome();
                if (outcome == CancelOutcome.CANCELLED || outcome == CancelOutcome.PAID) {
                    settled++;
                }
            } catch (PaymentUnavailableException e) {
                log.info("Order {}: payment provider unreachable; tried again next run", order.getOrderNumber());
            } catch (RuntimeException e) {
                log.error("Order {}: could not settle the unpaid payment ({}); tried again next run",
                        order.getOrderNumber(), e.getClass().getSimpleName());
            }
        }
        return settled;
    }

    /**
     * Research.md R10, in this order: (1) ask the provider, without locks; (2) if not paid, close
     * the payment page, and take the answer (a payment that just completed wins); (3) lock the
     * order alone and, if it is still waiting, mark it paid or cancel it with the stock returned.
     */
    private CancelResult settle(CustomerOrder snapshot) {
        String sessionId = snapshot.getStripeSessionId();
        ProviderStatus status = sessionId == null ? ProviderStatus.CLOSED : gateway.status(sessionId);
        if (status != ProviderStatus.PAID && sessionId != null) {
            status = gateway.expire(sessionId);
        }
        ProviderStatus finalStatus = status;
        return transaction.execute(tx -> {
            CustomerOrder order = orders.findByIdForUpdate(snapshot.getId()).orElseThrow();
            if (order.getStatus() != OrderStatus.AWAITING_PAYMENT) {
                return new CancelResult(CancelOutcome.NOT_PENDING, order.getPublicId(), Map.of(), null);
            }
            if (finalStatus == ProviderStatus.PAID) {
                order.markPaid();
                order.moveTo(OrderStatus.NEW);
                log.info("Order {} paid", order.getOrderNumber());
                return new CancelResult(CancelOutcome.PAID, order.getPublicId(), Map.of(), null);
            }
            Map<Long, Integer> lines = orderService.cancel(order);
            return new CancelResult(CancelOutcome.CANCELLED, order.getPublicId(), lines,
                    new Prefill(order.getAddress()));
        });
    }
}
