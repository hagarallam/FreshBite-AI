package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** The "Choose a new password" page (F6 US7; contracts/account-routes.md "/account/new-password"). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Choose a new password page: one field, the F6 rule, then back to where the customer was going")
class NewPasswordPageTest {

    private static final Instant TEN = Instant.parse("2026-12-18T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private CustomerLoginService login;

    @Autowired
    private MutableClock clock;

    private CustomerAccount sara;
    private CustomerPrincipal afterReset;

    @AfterEach
    void resetClock() {
        clock.set(MutableClockConfig.START); // the clock is shared with other test classes
    }

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        accounts.deleteAll();
        clock.set(TEN);
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
        CustomerAccount account = accounts.findById(sara.getId()).orElseThrow();
        account.resetPassword(hasher.hash(NewPasswordServiceTest.TEMPORARY), TEN.plus(Duration.ofHours(24)));
        sara = accounts.saveAndFlush(account);
        afterReset = CustomerPrincipal.of(sara); // logged in with the temporary password
    }

    private CustomerAccount reload() {
        return accounts.findById(sara.getId()).orElseThrow();
    }

    @Test
    @DisplayName("The page has the title, one labelled new-password field and a Save password button, and is never cached")
    void page() throws Exception {
        String html = mockMvc.perform(get("/account/new-password").with(customer(afterReset)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("<title>Choose a new password - FreshBite</title>", ">Choose a new password</h1>")
                .containsPattern("<label[^>]*for=\"new-password\"[^>]*>New password</label>")
                .contains("id=\"new-password\"", "name=\"password\"", "type=\"password\"",
                        "autocomplete=\"new-password\"", ">Save password</button>", "name=\"_csrf\"");
    }

    @Test
    @DisplayName("When no new password is needed, the page sends the customer to My account")
    void notNeeded() throws Exception {
        CustomerAccount normal = new AccountFixtures(accounts, hasher).account("omar@example.com");

        mockMvc.perform(get("/account/new-password").with(customer(normal)))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/account"));
        mockMvc.perform(post("/account/new-password").with(customer(normal)).with(csrf())
                        .param("password", "Brand2026new"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/account"));
    }

    @Test
    @DisplayName("A weak password shows the F6 message under the field; the field is emptied and nothing changes")
    void weak() throws Exception {
        String html = mockMvc.perform(post("/account/new-password").with(customer(afterReset)).with(csrf())
                        .param("password", "short1"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains(UserMessages.PASSWORD_WEAK, "aria-invalid=\"true\"", "autofocus=\"autofocus\"")
                .doesNotContain("value=\"short1\"");
        assertThat(reload().isMustChooseNewPassword()).isTrue();
    }

    @Test
    @DisplayName("The temporary password is refused with \"Choose a password different from the temporary one.\"")
    void sameAsTemporary() throws Exception {
        String html = mockMvc.perform(post("/account/new-password").with(customer(afterReset)).with(csrf())
                        .param("password", NewPasswordServiceTest.TEMPORARY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains(UserMessages.PASSWORD_SAME_AS_TEMPORARY)
                .doesNotContain(NewPasswordServiceTest.TEMPORARY);
    }

    @Test
    @DisplayName("Saved: 303 to the checkout she was going to, the cart is kept, and this session goes on with a new id")
    void savedGoesOnWithCart() throws Exception {
        MenuItem koshari = dishes.save(new MenuItem("Koshari", "Fake description", Category.MAINS,
                new BigDecimal("65.00"), 5, true));
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", koshari.getId().toString()));
        mockMvc.perform(get("/checkout").session(session).with(customer(afterReset)))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/account/new-password"));
        String idBefore = session.getId();

        mockMvc.perform(post("/account/new-password").session(session).with(customer(afterReset)).with(csrf())
                        .param("password", "Brand2026new"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/checkout"));

        assertThat(session.getId()).isNotEqualTo(idBefore);
        SecurityContext saved = (SecurityContext) session
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        CustomerPrincipal principal = (CustomerPrincipal) saved.getAuthentication().getPrincipal();
        assertThat(principal.stamp()).isEqualTo(CustomerPrincipal.stampOf(reload().getPasswordHash()));
        // The same session, with no test login added, still opens her account and still has the dish.
        mockMvc.perform(get("/account").session(session)).andExpect(status().isOk());
        String cart = mockMvc.perform(get("/cart").session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(cart).contains("Koshari");
        assertThat(login.check("sara@example.com", NewPasswordServiceTest.TEMPORARY))
                .isEqualTo(CustomerLoginService.Result.WRONG);
    }

    @Test
    @DisplayName("Saved with nothing remembered: 303 to the menu")
    void savedGoesToMenu() throws Exception {
        mockMvc.perform(post("/account/new-password").with(customer(afterReset)).with(csrf())
                        .param("password", "Brand2026new"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));
    }

    @Test
    @DisplayName("If the temporary password runs out while the page is open, saving ends the session and goes to the login")
    void expiredWhileOnThePage() throws Exception {
        MockHttpSession session = new MockHttpSession();
        clock.set(TEN.plus(Duration.ofHours(24)));

        mockMvc.perform(post("/account/new-password").session(session).with(customer(afterReset)).with(csrf())
                        .param("password", "Brand2026new"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/login"));

        assertThat(session.isInvalid()).isTrue();
        assertThat(reload().isMustChooseNewPassword()).isTrue();
    }

    @Test
    @DisplayName("Without the CSRF token the new password is refused with 403")
    void csrfNeeded() throws Exception {
        mockMvc.perform(post("/account/new-password").with(customer(afterReset)).param("password", "Brand2026new"))
                .andExpect(status().isForbidden());
        assertThat(reload().isMustChooseNewPassword()).isTrue();
    }
}
