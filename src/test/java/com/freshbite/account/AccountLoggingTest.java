package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/**
 * Account logs name the account id only: never the email typed, a password, the temporary password,
 * the mobile, the name or an address (F6, PRI-3; plan.md test plan "Logs"; research.md R13).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Account logs hold the account id only, never emails, passwords, mobiles, names or addresses (F6)")
class AccountLoggingTest {

    private static final Pattern TOKEN = Pattern.compile("name=\"checkoutToken\" value=\"([^\"]+)\"");
    private static final Pattern TEMPORARY = Pattern.compile("[A-Za-z0-9]{12}");

    private static final String EMAIL = "layla.logcheck@example.com";
    private static final String TYPED_EMAIL = "  Layla.LogCheck@Example.com ";
    private static final String NAME = "Layla Fakename";
    private static final String NEW_NAME = "Layla Othername";
    private static final String MOBILE = "0559876543";
    private static final String NEW_MOBILE = "0521112233";
    private static final String ADDRESS = "Villa 77, Fake Street 9, Jumeirah, Dubai";
    private static final String NEW_ADDRESS = "Flat 404, Pretend Tower, Marina, Dubai";
    private static final String ORDER_ADDRESS = "Office 31, Made-up Square, Business Bay, Dubai";
    private static final String PASSWORD = "Logs2026check";
    private static final String WRONG_PASSWORD = "Wrong2026logs";
    private static final String CHOSEN_PASSWORD = "Chosen2026logs";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private MutableClock clock;

    private MenuItem koshari;

    @BeforeEach
    void setUp() {
        clock.set(MutableClockConfig.START);
        orders.deleteAll();
        dishes.deleteAll();
        accounts.deleteAll();
        koshari = dishes.save(new MenuItem("Koshari", "Fake description of Koshari", Category.MAINS,
                new BigDecimal("65.00"), 30, true));
    }

    @AfterEach
    void resetClock() {
        clock.set(MutableClockConfig.START);
    }

    private CustomerAccount account() {
        return accounts.findByEmail(EMAIL).orElseThrow();
    }

    private void signUp() throws Exception {
        mockMvc.perform(post("/signup").with(csrf()).session(new MockHttpSession())
                        .param("name", NAME).param("email", TYPED_EMAIL).param("mobile", MOBILE)
                        .param("password", PASSWORD).param("defaultAddress", ADDRESS))
                .andExpect(status().is3xxRedirection());
    }

    private void logIn(String password) throws Exception {
        mockMvc.perform(post("/login").with(csrf()).session(new MockHttpSession())
                        .param("email", TYPED_EMAIL).param("password", password))
                .andExpect(status().is3xxRedirection());
    }

    private void saveDetails() throws Exception {
        mockMvc.perform(post("/account").with(csrf()).with(customer(account()))
                        .param("name", NEW_NAME).param("mobile", NEW_MOBILE).param("defaultAddress", NEW_ADDRESS))
                .andExpect(status().isSeeOther());
    }

    private String placeOrder() throws Exception {
        MockHttpSession session = new MockHttpSession();
        CustomerAccount layla = account();
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).with(customer(layla))
                        .param("dishId", koshari.getId().toString()))
                .andExpect(status().isSeeOther());
        String html = mockMvc.perform(get("/checkout").session(session).with(customer(layla)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Matcher token = TOKEN.matcher(html);
        assertThat(token.find()).as("checkout token").isTrue();
        mockMvc.perform(post("/checkout").session(session).with(csrf()).with(customer(layla))
                        .param("checkoutToken", token.group(1)).param("name", NEW_NAME)
                        .param("mobile", NEW_MOBILE).param("address", ORDER_ADDRESS).param("paymentMethod", "CASH"))
                .andExpect(status().is3xxRedirection());
        assertThat(orders.count()).isEqualTo(1);
        CustomerOrder order = orders.findAll().getFirst();
        assertThat(order.getCustomerId()).isEqualTo(layla.getId());
        return order.getOrderNumber();
    }

    private String resetByStaff() throws Exception {
        MvcResult result = mockMvc.perform(post("/admin/customers/reset").with(csrf())
                        .with(user("admin").roles("ADMIN")).param("email", TYPED_EMAIL))
                .andExpect(status().isSeeOther()).andReturn();
        Object text = result.getFlashMap().get("temporaryPasswordText");
        assertThat(text).as("temporary password text").isNotNull();
        Matcher temporary = TEMPORARY.matcher(text.toString().substring(text.toString().lastIndexOf(':') + 1));
        assertThat(temporary.find()).as("temporary password in the one-time text").isTrue();
        return temporary.group();
    }

    private void chooseNewPassword() throws Exception {
        mockMvc.perform(post("/account/new-password").with(csrf()).with(customer(account()))
                        .session(new MockHttpSession()).param("password", CHOSEN_PASSWORD))
                .andExpect(status().isSeeOther());
        assertThat(account().isMustChooseNewPassword()).isFalse();
    }

    @Test
    @DisplayName("Sign-up, logins (right, wrong, locked), saved details, an order, a staff reset and a new password log the account id and nothing personal")
    void wholeAccountJourney(CapturedOutput output) throws Exception {
        signUp();
        Long id = account().getId();
        logIn(PASSWORD);
        saveDetails();
        String orderNumber = placeOrder();
        for (int i = 0; i < 5; i++) {
            logIn(WRONG_PASSWORD);
        }
        logIn(PASSWORD); // refused: locked
        String temporary = resetByStaff();
        chooseNewPassword();

        String prefix = "Customer account " + id;
        assertThat(output.getAll())
                .contains(prefix + " signed up")
                .contains(prefix + ": login ok")
                .contains(prefix + ": details saved")
                .contains("Order " + orderNumber + " placed")
                .contains(prefix + ": login wrong")
                .contains(prefix + ": locked for 15 minutes after 5 wrong passwords")
                .contains(prefix + ": login refused, account locked")
                .contains(prefix + ": password reset by staff")
                .contains(prefix + ": new password chosen");

        String all = output.getAll().toLowerCase();
        assertThat(all).as("no email, in any case or spacing").doesNotContain(EMAIL)
                .doesNotContain("layla.logcheck").doesNotContain("logcheck@");
        assertThat(output.getAll()).as("no password of any kind")
                .doesNotContain(PASSWORD).doesNotContain(WRONG_PASSWORD).doesNotContain(CHOSEN_PASSWORD)
                .doesNotContain(temporary);
        assertThat(output.getAll()).as("no mobile, in either form")
                .doesNotContain(MOBILE).doesNotContain("559876543")
                .doesNotContain(NEW_MOBILE).doesNotContain("521112233");
        assertThat(output.getAll()).as("no name or address")
                .doesNotContain(NAME).doesNotContain(NEW_NAME).doesNotContain("Fakename").doesNotContain("Othername")
                .doesNotContain("Fake Street").doesNotContain("Pretend Tower").doesNotContain("Made-up Square");
    }

    @Test
    @DisplayName("A login with an unknown email logs no line with the typed email or password")
    void unknownEmail(CapturedOutput output) throws Exception {
        mockMvc.perform(post("/login").with(csrf()).session(new MockHttpSession())
                        .param("email", "nobody.logcheck@example.com").param("password", WRONG_PASSWORD))
                .andExpect(status().is3xxRedirection());

        assertThat(output.getAll().toLowerCase()).doesNotContain("nobody.logcheck");
        assertThat(output.getAll()).doesNotContain(WRONG_PASSWORD);
    }

    @Test
    @DisplayName("A staff lookup or reset for an email with no account logs neither the email nor a password")
    void resetUnknownEmail(CapturedOutput output) throws Exception {
        mockMvc.perform(post("/admin/customers/reset/lookup").with(csrf()).with(user("admin").roles("ADMIN"))
                .param("email", "ghost.logcheck@example.com"));
        mockMvc.perform(post("/admin/customers/reset").with(csrf()).with(user("admin").roles("ADMIN"))
                .param("email", "ghost.logcheck@example.com"));

        assertThat(output.getAll().toLowerCase()).doesNotContain("ghost.logcheck");
        assertThat(output.getAll()).doesNotContain("password reset by staff");
    }
}
