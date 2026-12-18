package com.freshbite.payment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "freshbite.stripe.webhook-secret=")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Webhook without FRESHBITE_STRIPE_WEBHOOK_SECRET (F4)")
class StripeWebhookNoSecretTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("No webhook secret set: POST /payment/webhook answers 404, even with a signature")
    void notFound() throws Exception {
        String body = StripeWebhookTest.completed("cs_test_unknown", "paid");

        mockMvc.perform(post("/payment/webhook").contentType(MediaType.APPLICATION_JSON)
                        .header("Stripe-Signature", StripeWebhookTest.signature(body))
                        .content(body))
                .andExpect(status().isNotFound());
    }
}
