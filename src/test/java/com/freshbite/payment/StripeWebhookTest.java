package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.freshbite.order.CustomerOrder;
import com.freshbite.order.OrderStatus;
import com.stripe.Stripe;

@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Stripe's signed payment message: POST /payment/webhook (F4)")
class StripeWebhookTest extends CardOrderTestBase {

    /** The made-up value in src/test/resources/application-test.properties. */
    static final String SECRET = "test-webhook-secret-not-real";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Signed and paid: 200 and the order becomes Received (NEW) and paid")
    void signedAndPaid() throws Exception {
        CustomerOrder order = placeCardOrder();

        send(completed(order.getStripeSessionId(), "paid"), signature(completed(order.getStripeSessionId(), "paid")))
                .andExpect(status().isOk());

        CustomerOrder after = order(order.getPublicId());
        assertThat(after.getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(after.isPaid()).isTrue();
    }

    @Test
    @DisplayName("A wrong signature: 400 and no change")
    void wrongSignature() throws Exception {
        CustomerOrder order = placeCardOrder();
        String body = completed(order.getStripeSessionId(), "paid");

        send(body, signatureWith("another-secret", body, Instant.now())).andExpect(status().isBadRequest());

        assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
    }

    @Test
    @DisplayName("No signature header: 400 and no change")
    void missingSignature() throws Exception {
        CustomerOrder order = placeCardOrder();

        mockMvc.perform(post("/payment/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content(completed(order.getStripeSessionId(), "paid")))
                .andExpect(status().isBadRequest());

        assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
    }

    @Test
    @DisplayName("A stale timestamp (10 minutes old): 400 and no change")
    void staleTimestamp() throws Exception {
        CustomerOrder order = placeCardOrder();
        String body = completed(order.getStripeSessionId(), "paid");

        send(body, signatureWith(SECRET, body, Instant.now().minusSeconds(600))).andExpect(status().isBadRequest());

        assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
    }

    @Test
    @DisplayName("A changed body with the old signature: 400 and no change")
    void tamperedBody() throws Exception {
        CustomerOrder order = placeCardOrder();
        String signed = completed(order.getStripeSessionId(), "unpaid");

        send(completed(order.getStripeSessionId(), "paid"), signature(signed)).andExpect(status().isBadRequest());

        assertThat(order(order.getPublicId()).isPaid()).isFalse();
    }

    @Test
    @DisplayName("The same event twice: paid once, both answered 200")
    void twice() throws Exception {
        CustomerOrder order = placeCardOrder();
        String body = completed(order.getStripeSessionId(), "paid");

        send(body, signature(body)).andExpect(status().isOk());
        send(body, signature(body)).andExpect(status().isOk());

        CustomerOrder after = order(order.getPublicId());
        assertThat(after.getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(after.isPaid()).isTrue();
        assertThat(stockOf(koshari)).isEqualTo(28);
    }

    @Test
    @DisplayName("Other event types, and a completed session not paid yet: 200 and ignored")
    void ignored() throws Exception {
        CustomerOrder order = placeCardOrder();
        String other = event("checkout.session.expired", order.getStripeSessionId(), "unpaid");
        String unpaid = completed(order.getStripeSessionId(), "unpaid");

        send(other, signature(other)).andExpect(status().isOk());
        send(unpaid, signature(unpaid)).andExpect(status().isOk());

        assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
    }

    @Test
    @DisplayName("A paid session we do not know: 200, nothing changed")
    void unknownSession() throws Exception {
        String body = completed("cs_test_unknown", "paid");

        send(body, signature(body)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("No CSRF token is needed for the webhook, while POST /checkout without one is still 403")
    void csrfOnlyOffForWebhook() throws Exception {
        String body = completed("cs_test_unknown", "paid");

        send(body, signature(body)).andExpect(status().isOk());
        mockMvc.perform(post("/checkout").param("name", NAME)).andExpect(status().isForbidden());
        mockMvc.perform(post("/payment/simulated/sim_x/pay")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("The body is never logged, not even when it is refused")
    void bodyNotLogged(CapturedOutput output) throws Exception {
        CustomerOrder order = placeCardOrder();
        String body = completed(order.getStripeSessionId(), "paid");

        send(body, signatureWith("another-secret", body, Instant.now())).andExpect(status().isBadRequest());
        send(body, signature(body)).andExpect(status().isOk());

        assertThat(output.getAll()).doesNotContain("evt_test_", "\"payment_status\"", SECRET);
    }

    // ---- helpers ----

    private ResultActions send(String body, String signature) throws Exception {
        return mockMvc.perform(post("/payment/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Stripe-Signature", signature)
                .content(body));
    }

    static String completed(String sessionId, String paymentStatus) {
        return event("checkout.session.completed", sessionId, paymentStatus);
    }

    static String event(String type, String sessionId, String paymentStatus) {
        return """
                {"id":"evt_test_1","object":"event","api_version":"%s","type":"%s","created":%d,
                 "data":{"object":{"id":"%s","object":"checkout.session","payment_status":"%s","status":"complete"}}}"""
                .formatted(Stripe.API_VERSION, type, Instant.now().getEpochSecond(), sessionId, paymentStatus);
    }

    static String signature(String body) throws Exception {
        return signatureWith(SECRET, body, Instant.now());
    }

    /** Stripe's scheme: {@code t=<seconds>,v1=<hex HMAC-SHA256 of "t.body">}. */
    static String signatureWith(String secret, String body, Instant time) throws Exception {
        long t = time.getEpochSecond();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String v1 = HexFormat.of().formatHex(mac.doFinal((t + "." + body).getBytes(StandardCharsets.UTF_8)));
        return "t=" + t + ",v1=" + v1;
    }
}
