package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.freshbite.cart.Cart;
import com.freshbite.cart.CartController;
import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClockConfig;

/** The sign-up page, plain form posts (F6 US1; contracts/account-routes.md "POST /signup"). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Sign-up page without JavaScript: account created, logged in straight away, cart kept (F6)")
class SignUpPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        accounts.deleteAll();
        session = new MockHttpSession();
    }

    private static MockHttpServletRequestBuilder signUp() {
        return post("/signup").with(csrf())
                .param("name", "Sara Hassan")
                .param("email", "Sara@Example.com")
                .param("mobile", " 0501234567 ")
                .param("password", "Fresh2026bite")
                .param("defaultAddress", "Villa 12, Al Wasl Road, Dubai");
    }

    private static String html(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static Authentication loginIn(MockHttpSession session) {
        Object context = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        return context instanceof SecurityContext security ? security.getAuthentication() : null;
    }

    @Test
    @DisplayName("The page has a label for every field, the right autocomplete hints, the password hint and a link to log in")
    void markup() throws Exception {
        MvcResult result = mockMvc.perform(get("/signup").param("from", "/cart"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn();
        String html = html(result);

        assertThat(html).contains("<h1", "Create your account")
                .contains("<label class=\"field__label\" for=\"name\">Name</label>",
                        "<label class=\"field__label\" for=\"email\">Email</label>",
                        "<label class=\"field__label\" for=\"mobile\">UAE mobile</label>",
                        "<label class=\"field__label\" for=\"password\">Password</label>",
                        "<label class=\"field__label\" for=\"defaultAddress\">Default delivery address (optional)</label>",
                        "10 to 64 characters, with at least one letter and one number")
                .containsPattern("<input[^>]*id=\"name\"[^>]*autocomplete=\"name\"")
                .containsPattern("<input[^>]*id=\"email\"[^>]*type=\"email\"[^>]*autocomplete=\"email\"")
                .containsPattern("<input[^>]*id=\"mobile\"[^>]*type=\"tel\"[^>]*autocomplete=\"tel\"")
                .containsPattern("<input[^>]*id=\"password\"[^>]*type=\"password\"[^>]*autocomplete=\"new-password\"")
                .containsPattern("<textarea[^>]*id=\"defaultAddress\"[^>]*autocomplete=\"street-address\"")
                .containsPattern("<input type=\"hidden\" name=\"from\" value=\"/cart\">")
                .containsPattern("name=\"_csrf\"")
                .containsPattern("<button[^>]*type=\"submit\"[^>]*>Create account</button>")
                .contains("Already have an account?")
                .containsPattern("<a[^>]*href=\"/login\\?from=/cart\"[^>]*>Log in</a>");
    }

    @Test
    @DisplayName("A valid sign-up creates the account, logs the visitor in and goes with 303 to the page they came from")
    void createdAndLoggedIn() throws Exception {
        mockMvc.perform(signUp().param("from", "/cart").session(session))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/cart"));

        CustomerAccount account = accounts.findByEmail("sara@example.com").orElseThrow();
        Authentication login = loginIn(session);
        assertThat(login).isNotNull();
        assertThat(login.getPrincipal()).isEqualTo(CustomerPrincipal.of(account));
        assertThat(login.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly(CustomerPrincipal.ROLE);
    }

    @Test
    @DisplayName("Without a 'from' page the new customer goes to the menu")
    void noFromGoesToMenu() throws Exception {
        mockMvc.perform(signUp().session(session))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));
    }

    @Test
    @DisplayName("The session gets a new id at sign-up and the cart stays in it")
    void newSessionIdCartKept() throws Exception {
        Cart cart = new Cart();
        session.setAttribute(CartController.SESSION_CART, cart);
        String before = session.getId();

        mockMvc.perform(signUp().param("from", "/checkout").session(session))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/checkout"));

        assertThat(session.getId()).isNotEqualTo(before);
        assertThat(session.getAttribute(CartController.SESSION_CART)).isSameAs(cart);
    }

    @ParameterizedTest(name = "from \"{0}\" goes to the menu")
    @ValueSource(strings = {"https://evil.example", "//evil.example", "/\\evil.example", "/account?x=1#top",
            "/cart#reviews"})
    @DisplayName("A 'from' page that is not on the list (menu, cart, checkout) goes to the menu instead")
    void unsafeFromGoesToMenu(String from) throws Exception {
        mockMvc.perform(signUp().param("from", from).session(session))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));
    }

    @Test
    @DisplayName("A private order link as 'from' is never used: the customer goes to the menu")
    void privateOrderLinkNeverUsed() throws Exception {
        mockMvc.perform(signUp().param("from", "/orders/" + UUID.randomUUID()).session(session))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));
    }

    @Test
    @DisplayName("Wrong fields: 200 with each message under its field, the first wrong field focused, values kept and the password emptied")
    void errorsUnderFields() throws Exception {
        MvcResult result = mockMvc.perform(post("/signup").with(csrf()).session(session)
                        .param("name", "Sara Hassan")
                        .param("email", "sara@")
                        .param("mobile", "123")
                        .param("password", "secret-without-digits")
                        .param("defaultAddress", "Villa 12, Al Wasl Road, Dubai")
                        .param("from", "/cart"))
                .andExpect(status().isOk())
                .andReturn();
        String html = html(result);

        assertThat(html).contains(UserMessages.EMAIL_INVALID, UserMessages.MOBILE_INVALID, UserMessages.PASSWORD_WEAK)
                .doesNotContain(UserMessages.NAME_INVALID)
                .containsPattern("<input[^>]*id=\"email\"[^>]*aria-invalid=\"true\"[^>]*aria-describedby=\"email-error\"[^>]*autofocus")
                .containsPattern("<input[^>]*id=\"mobile\"[^>]*aria-invalid=\"true\"")
                .containsPattern("<p id=\"email-error\" class=\"field__error\"[^>]*>Enter a valid email address.</p>")
                .containsPattern("<input[^>]*id=\"name\"[^>]*value=\"Sara Hassan\"")
                .containsPattern("<input[^>]*id=\"email\"[^>]*value=\"sara@\"")
                .contains("Villa 12, Al Wasl Road, Dubai")
                .containsPattern("<input type=\"hidden\" name=\"from\" value=\"/cart\">")
                .doesNotContain("secret-without-digits");
        assertThat(html).doesNotContainPattern("<input[^>]*id=\"password\"[^>]*value=");
        assertThat(html.split("autofocus=\"autofocus\"", -1)).as("only one field has the focus").hasSize(2);
        assertThat(accounts.count()).isZero();
        assertThat(loginIn(session)).isNull();
    }

    @Test
    @DisplayName("An email already used gets \"An account with this email already exists. Log in instead.\" and a link to log in")
    void emailAlreadyUsed() throws Exception {
        new AccountFixtures(accounts, hasher).account("sara@example.com");

        String html = html(mockMvc.perform(signUp().session(session)).andExpect(status().isOk()).andReturn());

        assertThat(html).contains(UserMessages.EMAIL_TAKEN).containsPattern("<a[^>]*href=\"/login\\?from=/\"");
        assertThat(accounts.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Extra fields such as role or id are ignored: the new account is an ordinary customer")
    void extraFieldsIgnored() throws Exception {
        mockMvc.perform(signUp().param("role", "ADMIN").param("id", "99").param("stamp", "x")
                        .param("failedAttempts", "4").session(session))
                .andExpect(status().isSeeOther());

        CustomerAccount account = accounts.findByEmail("sara@example.com").orElseThrow();
        assertThat(account.getFailedAttempts()).isZero();
        assertThat(loginIn(session).getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly(CustomerPrincipal.ROLE);
    }

    @Test
    @DisplayName("A logged-in customer opening or posting the sign-up page goes to My account; nothing is created")
    void loggedInGoesToAccount() throws Exception {
        CustomerAccount account = new AccountFixtures(accounts, hasher).account("omar@example.com");

        mockMvc.perform(get("/signup").with(customer(account)))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/account"));
        mockMvc.perform(signUp().with(customer(account)))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/account"));

        assertThat(accounts.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Staff get the friendly 403 page on the sign-up page and cannot sign up")
    void staffRefused() throws Exception {
        mockMvc.perform(get("/signup").with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        mockMvc.perform(signUp().with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());

        assertThat(accounts.count()).isZero();
    }

    @Test
    @DisplayName("Without the CSRF token the sign-up is refused with 403 and nothing is created")
    void noCsrf() throws Exception {
        mockMvc.perform(post("/signup").session(session)
                        .param("name", "Sara Hassan")
                        .param("email", "sara@example.com")
                        .param("mobile", "0501234567")
                        .param("password", "Fresh2026bite"))
                .andExpect(status().isForbidden());

        assertThat(accounts.count()).isZero();
        assertThat(loginIn(session)).isNull();
    }
}
