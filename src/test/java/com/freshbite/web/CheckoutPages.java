package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.menu.MenuItem;

/**
 * The F3 pages as a logged-in customer sees them (checkout needs a login since C-4), for the markup
 * tests: checkout, checkout with errors, the order page.
 */
record CheckoutPages(String emptyCheckout, String checkout, String checkoutWithErrors, String order) {

    private static final Pattern TOKEN = Pattern.compile("name=\"checkoutToken\" value=\"([^\"]+)\"");

    static CheckoutPages load(MockMvc mockMvc, MenuItem dish, CustomerAccountRepository accounts) throws Exception {
        MockHttpSession session = AccountFixtures.buyerSession(accounts);
        String empty = page(mockMvc, "/checkout", session);
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", dish.getId().toString()))
                .andExpect(status().isSeeOther());
        String checkout = page(mockMvc, "/checkout", session);
        Matcher token = TOKEN.matcher(checkout);
        assertThat(token.find()).isTrue();
        String withErrors = mockMvc.perform(post("/checkout").session(session).with(csrf())
                        .param("checkoutToken", token.group(1))
                        .param("address", "1").param("paymentMethod", "CASH"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String location = mockMvc.perform(post("/checkout").session(session).with(csrf())
                        .param("checkoutToken", token.group(1))
                        .param("address", "Villa 12, Dubai")
                        .param("paymentMethod", "CASH"))
                .andExpect(status().isSeeOther())
                .andReturn().getResponse().getRedirectedUrl();
        return new CheckoutPages(empty, checkout, withErrors, page(mockMvc, location, session));
    }

    private static String page(MockMvc mockMvc, String path, MockHttpSession session) throws Exception {
        return mockMvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
