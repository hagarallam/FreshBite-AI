package com.freshbite.web;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.AccountOrderFixtures;
import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPrincipal;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/**
 * The F6 and F7 pages follow the same look, phone and keyboard rules as the other customer pages (UI-1 to
 * UI-12, USE-1, USE-3). Like StaffPagesMarkupTest for F5, the new pages have their own class
 * instead of being added one by one to the older per-page tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Account pages follow the same look, phone and keyboard rules as the other customer pages (F6, F7)")
class AccountPagesMarkupTest {

    private static final Pattern CONTROL = Pattern.compile("<(input|select|textarea)\\b[^>]*>");
    private static final Pattern ID = Pattern.compile("\\bid=\"([^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MutableClock clock;

    private final Map<String, String> pages = new LinkedHashMap<>();

    @BeforeEach
    void loadPages() throws Exception {
        orders.deleteAll();
        dishes.deleteAll();
        accounts.deleteAll();
        CustomerAccount sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
        MenuItem koshari = dishes.save(new MenuItem("Koshari", "Fake description", Category.MAINS,
                new BigDecimal("65.00"), 5, true));

        pages.put("sign-up", html(get("/signup")));
        pages.put("sign-up with errors", html(post("/signup").with(csrf()).param("name", "S")
                .param("email", "x").param("mobile", "1").param("password", "short").param("defaultAddress", "Vi")));
        pages.put("login", html(get("/login")));
        MockHttpSession refused = new MockHttpSession();
        mockMvc.perform(post("/login").session(refused).with(csrf()).param("email", "sara@example.com")
                .param("password", "Wrong2026pass"));
        pages.put("login after a wrong password", html(get("/login").session(refused)));
        pages.put("my account", html(get("/account").with(customer(sara))));
        pages.put("my account with errors", html(post("/account").with(customer(sara)).with(csrf())
                .param("name", "S").param("mobile", "1").param("defaultAddress", "Vi")));

        MockHttpSession visitor = new MockHttpSession();
        mockMvc.perform(post("/cart/add").session(visitor).with(csrf()).param("dishId", koshari.getId().toString()));
        pages.put("checkout for a visitor", html(get("/checkout").session(visitor)));
        pages.put("checkout for a customer", html(get("/checkout").session(visitor).with(customer(sara))));

        AccountOrderFixtures saved = new AccountOrderFixtures(orders);
        CustomerOrder first = null;
        for (int i = 0; i < 12; i++) {
            CustomerOrder order = saved.owned(sara, AccountOrderFixtures.PLACED.plusSeconds(i * 60L));
            first = first == null ? order : first;
        }
        CustomerAccount omar = new AccountFixtures(accounts, hasher).account("omar@example.com");
        pages.put("my orders", html(get("/account/orders").with(customer(sara))));
        pages.put("my orders, page 2", html(get("/account/orders?page=2").with(customer(sara))));
        pages.put("my orders, none yet", html(get("/account/orders").with(customer(omar))));
        pages.put("account order", html(get("/account/orders/" + first.getOrderNumber()).with(customer(sara))));

        CustomerAccount lina = new AccountFixtures(accounts, hasher).account("lina@example.com");
        lina.resetPassword(hasher.hash("Tmp7Kd3Np9Qa"), clock.instant().plus(Duration.ofDays(1)));
        CustomerPrincipal afterReset = CustomerPrincipal.of(accounts.saveAndFlush(lina));
        pages.put("choose a new password", html(get("/account/new-password").with(customer(afterReset))));
        pages.put("choose a new password with errors", html(post("/account/new-password").with(customer(afterReset))
                .with(csrf()).param("password", "short1")));
    }

    private String html(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Every account page fits the phone width, is in English and has one main area")
    void viewportAndLanguage() {
        pages.forEach((name, html) -> assertThat(html).as(name)
                .contains("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .contains("<html lang=\"en\">")
                .contains("<main id=\"main\""));
    }

    @Test
    @DisplayName("Every visible input on an account page has a label")
    void everyControlHasALabel() {
        pages.forEach((name, html) -> {
            Matcher control = CONTROL.matcher(html);
            while (control.find()) {
                if (control.group().contains("type=\"hidden\"") || control.group().contains("type=\"radio\"")) {
                    continue;
                }
                Matcher id = ID.matcher(control.group());
                assertThat(id.find()).as("%s: control has an id: %s", name, control.group()).isTrue();
                assertThat(html).as("%s: label for %s", name, id.group(1))
                        .containsPattern("<label[^>]*for=\"" + Pattern.quote(id.group(1)) + "\"");
            }
        });
    }

    @Test
    @DisplayName("Account pages use only native controls, no inline styles, no onclick and no tab order changes")
    void keyboardAndNoInlineStyles() {
        pages.forEach((name, html) -> assertThat(html).as(name)
                .doesNotContainPattern("tabindex=\"[1-9]")
                .doesNotContain("onclick=")
                .doesNotContain("role=\"button\"")
                .doesNotContain("style=\"")
                .doesNotContainPattern("<a(?![^>]*href=)[^>]*>"));
    }

    @Test
    @DisplayName("Every form posts with its CSRF token, and an error page focuses exactly one field")
    void formsHaveCsrfAndOneFocus() {
        pages.forEach((name, html) -> {
            assertThat(html).as(name).contains("name=\"_csrf\"");
            if (name.endsWith("with errors")) {
                assertThat(html.split("autofocus=\"autofocus\"", -1)).as(name).hasSize(2);
                assertThat(html).as(name).contains("aria-invalid=\"true\"", "class=\"field__error\" role=\"alert\"");
            }
        });
    }

    @Test
    @DisplayName("Account pages keep the header cart button and cart script; only My account loads account.js")
    void scripts() {
        pages.forEach((name, html) -> {
            assertThat(html).as(name).contains("data-cart-button", "<script src=\"/js/cart.js\" defer></script>");
            if (name.startsWith("my account")) {
                assertThat(html).as(name).contains("<script src=\"/js/account.js\" defer></script>");
            } else {
                assertThat(html).as(name).doesNotContain("/js/account.js");
            }
        });
    }

    @Test
    @DisplayName("My orders has a real table with column headings, and every order number is a link to its page")
    void ordersTable() {
        String list = pages.get("my orders");

        assertThat(list).contains("<table class=\"order-history\" aria-labelledby=\"orders-title\">")
                .contains("<th scope=\"col\">Order</th>", "<th scope=\"col\">Payment</th>")
                .containsPattern("<td data-label=\"Order\">\\s*<a class=\"order-history__number\" href=\"/account/orders/FB-[0-9]{4,9}\">")
                .contains("<nav class=\"order-history__pager\" aria-label=\"Pages\">");
        assertThat(pages.get("my orders, none yet")).contains("class=\"empty-state\"").doesNotContain("<table");
        assertThat(pages.get("account order")).contains("<h1 id=\"order-heading\">", "data-order-status",
                "class=\"order-lines\"", "class=\"order-facts\"", "<meta name=\"robots\" content=\"noindex\">");
    }

    @Test
    @DisplayName("account.js sends the form in the background with the form's CSRF token, and never scrolls or changes the #anchor")
    void scriptStaysInPlace() throws IOException {
        String js = resource("static/js/account.js");

        assertThat(js).contains("new FormData(form)", "'X-Requested-With': 'fetch'", "event.preventDefault()",
                        "credentials: 'same-origin'", "preventScroll: true", "form.submit()")
                .doesNotContain("scrollTo").doesNotContain("scrollIntoView").doesNotContain("location.hash")
                .doesNotContain("innerHTML");
    }

    @Test
    @DisplayName("The stylesheet styles the account parts with tokens: header menu, account cards, saved line, checkout line, My orders")
    void stylesheetHasAccountParts() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(css).contains(".account-menu", ".account-menu__toggle", ".account-nav__inline", ".auth-card",
                ".auth-form", ".account-saved", ".checkout-login", "--fb-menu-w:", "@media (prefers-reduced-motion: reduce)",
                ".order-history", ".order-history__row", ".order-history__pager", ".order-history__pill");
        assertThat(css).containsPattern(
                "(?s)@media \\(min-width: 768px\\) \\{\\s*\\.order-history \\{[^@]*\\.order-history thead \\{\\s*display: table-header-group;");
        assertThat(css).containsPattern(
                "(?s)@media \\(min-width: 640px\\) \\{[^@]*\\.account-nav__inline \\{[^}]*display: flex;[^@]*"
                        + "\\.account-menu \\{\\s*display: none;");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
