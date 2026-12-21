package com.freshbite.payment;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.freshbite.order.CustomerOrder;
import com.freshbite.order.OrderLine;
import com.stripe.StripeClient;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;

/**
 * Stripe Checkout (F4; research.md R1, R5). The customer pays only on Stripe's hosted page; this
 * site never sees a card number (SEC-5). Amounts are sent in fils, currency {@code aed}.
 *
 * <p>Short limits (connect 1 s, read 2 s, no retries) keep the stock locks of "Place order" short
 * when Stripe is slow or down. Any Stripe or network error becomes
 * {@link PaymentUnavailableException}. The key and Stripe objects are never logged.
 */
public class StripePaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentGateway.class);

    static final int CONNECT_TIMEOUT_MS = 1_000;
    static final int READ_TIMEOUT_MS = 2_000;

    /**
     * Stripe accepts {@code expires_at} 30 minutes to 24 hours after it creates the session, counted
     * by its own clock. Exactly "placed + 30 min" would be a moment too early by the time Stripe
     * sees it, so one minute is added. The 30-minute rule itself is enforced by the unpaid-order
     * job, which expires the session at 30 minutes (FR-040).
     */
    static final Duration EXPIRES_AFTER = Duration.ofMinutes(30).plusSeconds(60);

    private final StripeClient client;

    public StripePaymentGateway(String secretKey) {
        this(secretKey, null);
    }

    /** @param apiBase another API address, for tests against a local stub; null = Stripe */
    StripePaymentGateway(String secretKey, String apiBase) {
        StripeClient.StripeClientBuilder builder = StripeClient.builder()
                .setApiKey(secretKey)
                .setConnectTimeout(CONNECT_TIMEOUT_MS)
                .setReadTimeout(READ_TIMEOUT_MS)
                .setMaxNetworkRetries(0);
        if (apiBase != null) {
            builder.setApiBase(apiBase);
        }
        this.client = builder.build();
    }

    @Override
    public CheckoutSession createCheckout(CustomerOrder order, String baseUrl) {
        if (baseUrl == null) {
            throw new IllegalArgumentException("baseUrl is needed for the return and cancel links");
        }
        SessionCreateParams.Builder params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
                .setClientReferenceId(order.getPublicId())
                .putMetadata("order_number", order.getOrderNumber())
                .setExpiresAt(order.getCreatedAt().plus(EXPIRES_AFTER).getEpochSecond())
                .setSuccessUrl(baseUrl + "/payment/return?session_id={CHECKOUT_SESSION_ID}")
                .setCancelUrl(baseUrl + "/payment/cancel?order=" + order.getPublicId());
        for (OrderLine line : order.getLines()) {
            params.addLineItem(SessionCreateParams.LineItem.builder()
                    .setQuantity((long) line.getQuantity())
                    .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                            .setCurrency("aed")
                            .setUnitAmount((long) line.getUnitPrice().movePointRight(2).intValueExact())
                            .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                    .setName(line.getItemName())
                                    .build())
                            .build())
                    .build());
        }
        try {
            Session session = client.v1().checkout().sessions().create(params.build());
            return new CheckoutSession(session.getId(), session.getUrl());
        } catch (StripeException | RuntimeException e) {
            log.warn("Stripe could not open a payment for order {}: {}", order.getOrderNumber(), reason(e));
            throw new PaymentUnavailableException("Stripe could not open a payment", e);
        }
    }

    @Override
    public ProviderStatus status(String sessionId) {
        try {
            Session session = client.v1().checkout().sessions().retrieve(sessionId);
            return statusOf(session);
        } catch (InvalidRequestException e) {
            return ProviderStatus.CLOSED;                 // no such session: it can never be paid
        } catch (StripeException | RuntimeException e) {
            throw new PaymentUnavailableException("Stripe could not be asked about a payment", e);
        }
    }

    @Override
    public ProviderStatus expire(String sessionId) {
        try {
            client.v1().checkout().sessions().expire(sessionId);
            return ProviderStatus.CLOSED;
        } catch (InvalidRequestException e) {
            // Already expired, or already complete: ask what it is now.
            ProviderStatus now = status(sessionId);
            return now == ProviderStatus.PAID ? ProviderStatus.PAID : ProviderStatus.CLOSED;
        } catch (StripeException | RuntimeException e) {
            throw new PaymentUnavailableException("Stripe could not close a payment", e);
        }
    }

    static ProviderStatus statusOf(Session session) {
        if ("paid".equals(session.getPaymentStatus()) || "no_payment_required".equals(session.getPaymentStatus())) {
            return ProviderStatus.PAID;
        }
        if ("expired".equals(session.getStatus())) {
            return ProviderStatus.CLOSED;
        }
        return ProviderStatus.OPEN;
    }

    /** The error kind and HTTP status only: never the message body, which may echo request data. */
    private static String reason(Exception e) {
        if (e instanceof StripeException stripe) {
            return e.getClass().getSimpleName() + (stripe.getStatusCode() == null ? "" : " " + stripe.getStatusCode());
        }
        return e.getClass().getSimpleName();
    }
}
