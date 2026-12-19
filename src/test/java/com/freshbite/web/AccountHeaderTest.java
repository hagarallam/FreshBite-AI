package com.freshbite.web;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.support.MutableClockConfig;

/** The account links in the header (F6, research.md R7 and R14). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("The header shows account links: Log in and Sign up for visitors, My orders, My account and Log out for customers (F6)")
class AccountHeaderTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @AfterEach
    void clear() {
        accounts.deleteAll();
    }

    private String html(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String menu(String html) {
        int from = html.indexOf("<details class=\"account-menu\">");
        assertThat(from).as("the Account disclosure").isNotNegative();
        return html.substring(from, html.indexOf("</details>", from));
    }

    @Test
    @DisplayName("A visitor sees Log in and Sign up, both inside an 'Account' disclosure that works without JavaScript")
    void visitorLinks() throws Exception {
        String html = html(get("/"));

        String menu = menu(html);
        assertThat(menu).containsPattern("<summary[^>]*>Account</summary>")
                .containsPattern("<a[^>]*href=\"/login\\?from=/\"[^>]*>Log in</a>")
                .containsPattern("<a[^>]*href=\"/signup\\?from=/\"[^>]*>Sign up</a>")
                .doesNotContain("My orders", "My account", "Log out");
        assertThat(html).containsPattern("<a[^>]*href=\"/login\\?from=/\"[^>]*>Log in</a>")
                .doesNotContain("action=\"/logout\"");
    }

    @Test
    @DisplayName("On the cart page the Log in and Sign up links bring the visitor back to the cart")
    void linksComeBackToTheCart() throws Exception {
        String html = html(get("/cart"));

        assertThat(menu(html)).contains("href=\"/login?from=/cart\"").contains("href=\"/signup?from=/cart\"");
    }

    @Test
    @DisplayName("A private order link never goes into the Log in link: it falls back to the menu")
    void privateOrderLinkNeverInTheQuery() throws Exception {
        String privateLink = "/orders/" + UUID.randomUUID();

        String html = html(get(privateLink));

        assertThat(html).doesNotContain("from=" + privateLink).doesNotContain("from=/orders");
        assertThat(menu(html)).contains("href=\"/login?from=/\"");
    }

    @Test
    @DisplayName("A logged-in customer sees My orders, My account and a Log out button that posts with its CSRF token")
    void customerLinks() throws Exception {
        CustomerAccount account = new AccountFixtures(accounts, hasher).account("header@example.com");

        String html = html(get("/").with(customer(account)));

        String menu = menu(html);
        assertThat(menu).containsPattern("<a[^>]*href=\"/account/orders\"[^>]*>My orders</a>")
                .containsPattern("<a[^>]*href=\"/account\"[^>]*>My account</a>")
                .containsPattern("(?s)<form[^>]*action=\"/logout\"[^>]*method=\"post\"[^>]*>.*?name=\"_csrf\".*?Log out")
                .doesNotContain("Log in", "Sign up");
        assertThat(html).containsPattern(
                "(?s)<nav class=\"account-nav__inline\".*?<form[^>]*action=\"/logout\"[^>]*method=\"post\"[^>]*>.*?name=\"_csrf\".*?Log out");
    }

    @Test
    @DisplayName("On the 'Order not found.' page a logged-in customer still sees their own account links")
    void customerLinksOnNotFoundPage() throws Exception {
        CustomerAccount account = new AccountFixtures(accounts, hasher).account("notfound@example.com");

        String html = mockMvc.perform(get("/orders/" + UUID.randomUUID()).with(customer(account)))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(menu(html)).contains("My orders", "My account", "Log out").doesNotContain("Log in");
    }

    @Test
    @DisplayName("The customer header keeps the cart button and shows no staff links")
    void customerHeaderKeepsCart() throws Exception {
        CustomerAccount account = new AccountFixtures(accounts, hasher).account("cart@example.com");

        String html = html(get("/").with(customer(account)));

        assertThat(html).contains("data-cart-button").doesNotContain("FreshBite staff", "/admin/logout");
    }

    @Test
    @DisplayName("Staff pages keep the staff header with no account links")
    void staffPagesHaveNoAccountLinks() throws Exception {
        String html = mockMvc.perform(get("/admin/orders").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("FreshBite staff")
                .doesNotContain("account-menu", "account-nav", "My orders", "Sign up", "action=\"/logout\"");
    }
}
