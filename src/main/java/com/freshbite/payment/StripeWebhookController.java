package com.freshbite.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;

/**
 * Stripe's signed "the customer paid" message (contracts/ui-routes.md "POST /payment/webhook").
 *
 * <p>The only route without CSRF protection: Stripe cannot send our token, so the
 * {@code Stripe-Signature} header, checked against {@code FRESHBITE_STRIPE_WEBHOOK_SECRET}, takes
 * its place. Without that secret the route answers 404. The body is never logged (PRI-3).
 */
@RestController
public class StripeWebhookController {

    private static final Logger log = LoggerFactory.getLogger(StripeWebhookController.class);

    static final String COMPLETED = "checkout.session.completed";

    private final PaymentService paymentService;
    private final String secret;

    public StripeWebhookController(PaymentService paymentService,
            @Value("${" + PaymentGatewayConfig.WEBHOOK_SECRET + ":}") String secret) {
        this.paymentService = paymentService;
        this.secret = secret;
    }

    @PostMapping("/payment/webhook")
    public ResponseEntity<Void> webhook(@RequestBody(required = false) String payload,
            @RequestHeader(name = "Stripe-Signature", required = false) String signature) {
        if (!StringUtils.hasText(secret)) {
            return ResponseEntity.notFound().build();
        }
        if (payload == null || !StringUtils.hasText(signature)) {
            log.warn("Webhook refused: no signature");
            return ResponseEntity.badRequest().build();
        }
        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, secret);
        } catch (SignatureVerificationException | RuntimeException e) {
            log.warn("Webhook refused: the signature does not match ({})", e.getClass().getSimpleName());
            return ResponseEntity.badRequest().build();
        }
        if (!COMPLETED.equals(event.getType())) {
            return ResponseEntity.ok().build();   // other events are not used
        }
        Session session = sessionOf(event);
        if (session == null || !"paid".equals(session.getPaymentStatus())) {
            return ResponseEntity.ok().build();   // completed but not paid yet: nothing to do
        }
        if (paymentService.markPaid(session.getId()).isEmpty()) {
            log.info("Webhook: no order for this payment session");
        }
        return ResponseEntity.ok().build();
    }

    private static Session sessionOf(Event event) {
        StripeObject object = event.getDataObjectDeserializer().getObject().orElse(null);
        if (object == null) {
            try {
                // The event was made with another API version; the fields used here are the same.
                object = event.getDataObjectDeserializer().deserializeUnsafe();
            } catch (EventDataObjectDeserializationException e) {
                log.warn("Webhook: the checkout session could not be read");
                return null;
            }
        }
        return object instanceof Session session ? session : null;
    }
}
