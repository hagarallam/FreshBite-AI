package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;

/** A made-up test-mode key: the context starts, but no request here ever reaches Stripe. */
@SpringBootTest(properties = "freshbite.stripe.secret-key=sk_test_madeUpForTestsOnly")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("With a Stripe key set (F4, research.md R2, R11)")
class StripeKeySetTest {

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @Test
    @DisplayName("Stripe Checkout is used, and the practice page routes are not served")
    void practicePageGone() throws Exception {
        assertThat(context.getBean(PaymentGateway.class)).isInstanceOf(StripePaymentGateway.class);
        assertThat(context.getBeanNamesForType(SimulatedPaymentGateway.class)).isEmpty();
        assertThat(context.getBeanNamesForType(SimulatedPaymentController.class)).isEmpty();

        String body = mockMvc.perform(get("/payment/simulated/sim_x"))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        mockMvc.perform(post("/payment/simulated/sim_x/pay").with(csrf())).andExpect(status().isNotFound());

        assertThat(body).doesNotContain("Practice payment");
    }

    @Test
    @DisplayName("The card choice says \"Pay securely on Stripe's page.\"")
    void stripeHint() throws Exception {
        orders.deleteAll();
        dishes.deleteAll();
        MenuItem koshari = dishes.save(new MenuItem("Koshari", "Fake description", Category.MAINS,
                new BigDecimal("65.00"), 30, true));
        MockHttpSession session = AccountFixtures.buyerSession(accounts); // checkout needs a login (C-4)
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", koshari.getId().toString()));

        String html = mockMvc.perform(get("/checkout").session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("value=\"CARD\"", "Pay securely on Stripe&#39;s page.")
                .doesNotContain("Practice payment page");
    }
}
