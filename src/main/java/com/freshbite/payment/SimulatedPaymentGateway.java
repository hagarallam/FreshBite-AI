package com.freshbite.payment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.freshbite.order.CustomerOrder;

/**
 * The practice payment page, used when no Stripe key is set (FR-032, research.md R11). It takes no
 * money and has no card field of any kind. Sessions live in memory; a restart forgets them, and
 * their orders are then cancelled by the 30-minute job.
 */
public class SimulatedPaymentGateway implements PaymentGateway {

    static final Duration LIFETIME = Duration.ofMinutes(30);

    /** One practice payment. */
    public record PracticeSession(String sessionId, String publicId, String orderNumber, BigDecimal amount,
            Instant expiresAt, State state) {

        PracticeSession with(State next) {
            return new PracticeSession(sessionId, publicId, orderNumber, amount, expiresAt, next);
        }
    }

    public enum State { OPEN, PAID, EXPIRED }

    private final Map<String, PracticeSession> sessions = new ConcurrentHashMap<>();
    private final Clock clock;

    public SimulatedPaymentGateway(Clock clock) {
        this.clock = clock;
    }

    @Override
    public CheckoutSession createCheckout(CustomerOrder order, String baseUrl) {
        String id = "sim_" + UUID.randomUUID();
        sessions.put(id, new PracticeSession(id, order.getPublicId(), order.getOrderNumber(), order.getTotal(),
                order.getCreatedAt().plus(LIFETIME), State.OPEN));
        return new CheckoutSession(id, "/payment/simulated/" + id);
    }

    @Override
    public ProviderStatus status(String sessionId) {
        PracticeSession session = current(sessionId).orElse(null);
        if (session == null) {
            return ProviderStatus.CLOSED;
        }
        return switch (session.state()) {
            case PAID -> ProviderStatus.PAID;
            case OPEN -> ProviderStatus.OPEN;
            case EXPIRED -> ProviderStatus.CLOSED;
        };
    }

    @Override
    public ProviderStatus expire(String sessionId) {
        PracticeSession after = sessions.computeIfPresent(sessionId,
                (id, s) -> s.state() == State.PAID ? s : s.with(State.EXPIRED));
        return after != null && after.state() == State.PAID ? ProviderStatus.PAID : ProviderStatus.CLOSED;
    }

    @Override
    public boolean practice() {
        return true;
    }

    /** The session as it is now; an open session past its time counts as expired. */
    public Optional<PracticeSession> current(String sessionId) {
        if (sessionId == null) {
            return Optional.empty();
        }
        PracticeSession session = sessions.computeIfPresent(sessionId,
                (id, s) -> s.state() == State.OPEN && !clock.instant().isBefore(s.expiresAt()) ? s.with(State.EXPIRED) : s);
        return Optional.ofNullable(session);
    }

    /** The visitor pressed "Pay" on the practice page: only an open, unexpired session becomes paid. */
    public boolean markPaidByVisitor(String sessionId) {
        Optional<PracticeSession> open = current(sessionId).filter(s -> s.state() == State.OPEN);
        if (open.isEmpty()) {
            return false;
        }
        PracticeSession after = sessions.computeIfPresent(sessionId,
                (id, s) -> s.state() == State.OPEN ? s.with(State.PAID) : s);
        return after != null && after.state() == State.PAID;
    }
}
