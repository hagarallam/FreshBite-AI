package com.freshbite.payment;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.freshbite.order.CustomerOrder;

/**
 * A payment provider for tests (research.md R14). Each session can be scripted to answer PAID, OPEN
 * or CLOSED; the whole provider can be made unreachable; one session can be made to throw an
 * unexpected error. {@code createCheckout} and {@code expire} calls are recorded.
 */
public class FakePaymentGateway implements PaymentGateway {

    public static final String REDIRECT_PREFIX = "https://checkout.stripe.test/pay/";

    private final Map<String, ProviderStatus> statuses = new ConcurrentHashMap<>();
    private final Set<String> broken = ConcurrentHashMap.newKeySet();
    private final List<String> createdFor = new CopyOnWriteArrayList<>();
    private final List<String> expired = new CopyOnWriteArrayList<>();
    private final AtomicInteger counter = new AtomicInteger();
    private volatile boolean unavailable;
    private volatile boolean paidDuringExpire;

    @Override
    public CheckoutSession createCheckout(CustomerOrder order, String baseUrl) {
        if (unavailable) {
            throw new PaymentUnavailableException("fake provider unreachable");
        }
        String id = "cs_test_fake_" + counter.incrementAndGet();
        statuses.put(id, ProviderStatus.OPEN);
        createdFor.add(order.getPublicId());
        return new CheckoutSession(id, REDIRECT_PREFIX + id);
    }

    @Override
    public ProviderStatus status(String sessionId) {
        if (unavailable) {
            throw new PaymentUnavailableException("fake provider unreachable");
        }
        if (broken.contains(sessionId)) {
            throw new IllegalStateException("forced test failure");
        }
        return statuses.getOrDefault(sessionId, ProviderStatus.CLOSED);
    }

    @Override
    public ProviderStatus expire(String sessionId) {
        if (unavailable) {
            throw new PaymentUnavailableException("fake provider unreachable");
        }
        expired.add(sessionId);
        if (paidDuringExpire || statuses.get(sessionId) == ProviderStatus.PAID) {
            statuses.put(sessionId, ProviderStatus.PAID);   // "session already complete"
            return ProviderStatus.PAID;
        }
        statuses.put(sessionId, ProviderStatus.CLOSED);
        return ProviderStatus.CLOSED;
    }

    // ---------- scripting ----------

    public void answer(String sessionId, ProviderStatus status) {
        statuses.put(sessionId, status);
    }

    public void unavailable(boolean value) {
        unavailable = value;
    }

    /** The payment completes while it is being closed: {@code expire} answers PAID. */
    public void paidDuringExpire(boolean value) {
        paidDuringExpire = value;
    }

    /** {@code status} throws an unexpected error for this session. */
    public void broken(String sessionId) {
        broken.add(sessionId);
    }

    public List<String> createdFor() {
        return List.copyOf(createdFor);
    }

    public List<String> expired() {
        return List.copyOf(expired);
    }

    public void reset() {
        statuses.clear();
        broken.clear();
        createdFor.clear();
        expired.clear();
        unavailable = false;
        paidDuringExpire = false;
    }
}
