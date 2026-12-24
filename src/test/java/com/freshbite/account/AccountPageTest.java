package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.FlashMap;

import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClockConfig;

/** "My account" without JavaScript: plain form posts (F6 US4; contracts/account-routes.md). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("My account page without JavaScript: saved with 303 and a one-time message, errors under the fields (F6)")
class AccountPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        accounts.deleteAll();
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    private MockHttpServletRequestBuilder save(String name, String mobile, String address) {
        return post("/account").with(customer(sara)).with(csrf())
                .param("name", name).param("mobile", mobile).param("defaultAddress", address);
    }

    private String page(FlashMap flash) throws Exception {
        MockHttpServletRequestBuilder request = get("/account").with(customer(sara));
        if (flash != null) {
            request = request.flashAttrs(flash);
        }
        return mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private CustomerAccount reload() {
        return accounts.findById(sara.getId()).orElseThrow();
    }

    @Test
    @DisplayName("The page shows the email as text and a labelled form filled with the current details")
    void markup() throws Exception {
        String html = mockMvc.perform(get("/account").with(customer(sara)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains(">My account</h1>", "sara@example.com")
                .doesNotContainPattern("<input[^>]*name=\"email\"")
                .contains("<label class=\"field__label\" for=\"name\">Name</label>",
                        "<label class=\"field__label\" for=\"mobile\">UAE mobile</label>",
                        "<label class=\"field__label\" for=\"defaultAddress\">Default delivery address (optional)</label>")
                .containsPattern("<input id=\"name\"[^>]*autocomplete=\"name\"[^>]*value=\"Sara Hassan\"")
                .containsPattern("<input id=\"mobile\"[^>]*autocomplete=\"tel\"[^>]*value=\"\\+971501234567\"")
                .containsPattern("(?s)<textarea id=\"defaultAddress\"[^>]*autocomplete=\"street-address\"[^>]*>Villa 12, Al Wasl Road, Dubai</textarea>")
                .containsPattern("<button[^>]*type=\"submit\"[^>]*>Save details</button>")
                .containsPattern("role=\"status\"[^>]*aria-live=\"polite\"")
                .containsPattern("<a[^>]*href=\"/account/orders\"[^>]*>My orders</a>")
                .containsPattern("<script src=\"/js/account.js\" defer></script>");
    }

    @Test
    @DisplayName("Valid details are saved: 303 to My account, then \"Your details are saved.\" shown once")
    void savedWithMessageOnce() throws Exception {
        MvcResult result = mockMvc.perform(save("Sara Ali", "0507654321", "Apartment 804, Dubai Marina"))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/account"))
                .andReturn();

        assertThat(page(result.getFlashMap())).contains(UserMessages.DETAILS_SAVED)
                .containsPattern("<input id=\"name\"[^>]*value=\"Sara Ali\"");
        assertThat(page(null)).doesNotContain(UserMessages.DETAILS_SAVED);
        assertThat(reload().getMobile()).isEqualTo("+971507654321");
    }

    @Test
    @DisplayName("Wrong details: 200 with each message under its field, the typed values kept, nothing saved")
    void errorsUnderFields() throws Exception {
        String html = mockMvc.perform(save("S", "123", "Apartment 804, Dubai Marina"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains(UserMessages.NAME_INVALID, UserMessages.MOBILE_INVALID)
                .doesNotContain(UserMessages.DETAILS_SAVED)
                .containsPattern("<input id=\"name\"[^>]*value=\"S\"[^>]*aria-invalid=\"true\"[^>]*autofocus=\"autofocus\"")
                .containsPattern("<input id=\"mobile\"[^>]*value=\"123\"[^>]*aria-invalid=\"true\"")
                .contains("Apartment 804, Dubai Marina");
        assertThat(reload().getName()).isEqualTo(AccountFixtures.NAME);
    }

    @Test
    @DisplayName("An extra 'email' field is ignored: the email never changes")
    void emailIgnored() throws Exception {
        mockMvc.perform(save("Sara Ali", "0507654321", "Apartment 804, Dubai Marina")
                        .param("email", "hacker@example.com").param("id", "99"))
                .andExpect(status().isSeeOther());

        assertThat(reload().getEmail()).isEqualTo("sara@example.com");
        assertThat(accounts.findByEmail("hacker@example.com")).isEmpty();
    }

    @Test
    @DisplayName("HTML typed into the address is shown as text, never run")
    void htmlShownAsText() throws Exception {
        mockMvc.perform(save("Sara Ali", "0507654321", "<b>Villa</b> 12, Jumeirah"))
                .andExpect(status().isSeeOther());

        assertThat(page(null)).contains("&lt;b&gt;Villa&lt;/b&gt; 12, Jumeirah").doesNotContain("<b>Villa</b>");
    }

    @Test
    @DisplayName("A visitor is sent to log in; staff get 403; without the CSRF token the save is refused with 403")
    void access() throws Exception {
        mockMvc.perform(get("/account")).andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/account").with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/account").with(customer(sara))
                        .param("name", "Sara Ali").param("mobile", "0507654321").param("defaultAddress", ""))
                .andExpect(status().isForbidden());

        assertThat(reload().getName()).isEqualTo(AccountFixtures.NAME);
    }
}
