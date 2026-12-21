package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.support.MutableClockConfig;

/** Who may open the customer pages (F6 FR-019; R1). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Account pages are for logged-in customers only (F6)")
class AccountAccessTest {

    private static final List<String> ACCOUNT_PAGES = List.of("/account");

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

    @Test
    @DisplayName("A visitor who opens an account page is sent to the login page and lands on that page after logging in")
    void visitorGoesToLoginAndBack() throws Exception {
        for (String path : ACCOUNT_PAGES) {
            MockHttpSession session = new MockHttpSession();
            mockMvc.perform(get(path).session(session))
                    .andExpect(status().isFound())
                    .andExpect(redirectedUrl("/login"));

            mockMvc.perform(post("/login").session(session).with(csrf())
                            .param("email", "sara@example.com").param("password", AccountFixtures.PASSWORD))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", path));
        }
    }

    @Test
    @DisplayName("A visitor's background request to an account address gets 401, never a page")
    void visitorFetchGets401() throws Exception {
        mockMvc.perform(post("/account").with(csrf()).header("X-Requested-With", "fetch")
                        .header("Accept", "application/json").param("name", "Sara Hassan"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Location"));
    }

    @Test
    @DisplayName("A refused background request is never the page the customer lands on after logging in")
    void fetchNeverSaved() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(get("/account").session(session).header("X-Requested-With", "fetch"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/login").session(session).with(csrf())
                        .param("email", "sara@example.com").param("password", AccountFixtures.PASSWORD))
                .andExpect(header().string("Location", "/"));
    }

    @Test
    @DisplayName("An unknown account address gives a customer the 'not found' page (404)")
    void unknownAccountAddress() throws Exception {
        mockMvc.perform(get("/account/secret").with(customer(sara))).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("The menu and the cart stay open to visitors and customers")
    void publicPagesStayPublic() throws Exception {
        mockMvc.perform(get("/").with(customer(sara))).andExpect(status().isOk());
        mockMvc.perform(get("/cart").with(customer(sara))).andExpect(status().isOk());
        mockMvc.perform(get("/")).andExpect(status().isOk());
        mockMvc.perform(get("/cart")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Account, sign-up and login pages are never kept in the browser's cache (no-store)")
    void noStore() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")));
        mockMvc.perform(get("/signup"))
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")));
        mockMvc.perform(get("/account/secret").with(customer(sara)))
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")));
    }
}
