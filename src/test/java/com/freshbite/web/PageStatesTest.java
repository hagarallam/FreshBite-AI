package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.FlashMap;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

/**
 * Every state of the menu and cart is styled (empty, error, sold out, success, loading), and the
 * control the visitor used never moves under their finger (UI-7 to UI-10). The rules and messages
 * themselves are tested in CartPageTest and MenuPageTest; this class checks where and how they show.
 * The browser check at 375 px and 1280 px (UI-12) measures the same things on screen.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Page states and nothing moving by itself (UI-7 to UI-10)")
class PageStatesTest {

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository repository;

    private final MockHttpSession session = new MockHttpSession();
    private MenuItem koshari;
    private MenuItem hawawshi;
    private MenuItem omAli;

    @BeforeEach
    void dishes() {
        repository.deleteAll();
        koshari = repository.save(new MenuItem("Koshari", "Fake description", Category.MAINS,
                new BigDecimal("65.00"), 30, true));
        hawawshi = repository.save(new MenuItem("Hawawshi", "Fake description", Category.SANDWICHES,
                new BigDecimal("35.00"), 0, true));
        omAli = repository.save(new MenuItem("Om Ali", "Fake description", Category.DESSERTS,
                new BigDecimal("35.00"), 5, true));
    }

    @Test
    @DisplayName("Without JavaScript, a refused Add shows its message under the Add button, so the button does not move")
    void refusedAddMessageIsUnderTheButton() throws Exception {
        add(omAli, 5);
        MvcResult refused = mockMvc.perform(post("/cart/add").session(session).with(csrf())
                        .param("dishId", omAli.getId().toString()))
                .andReturn();

        String card = element(pageWithFlash("/", refused.getFlashMap()), "dish-" + omAli.getId());

        assertThat(card).contains("role=\"alert\"", "Sorry, only 5 left.");
        assertThat(card.indexOf("role=\"alert\"")).as("message comes after the Add button")
                .isGreaterThan(card.indexOf("aria-label=\"Add Om Ali\""));
    }

    @Test
    @DisplayName("Without JavaScript, a refused quantity gets a red-bordered box with focus and its message under the box (UI-10)")
    void refusedQuantityMarksTheField() throws Exception {
        add(koshari, 1);
        add(omAli, 1);
        MvcResult refused = mockMvc.perform(post("/cart/update").session(session).with(csrf())
                        .param("dishId", omAli.getId().toString()).param("quantity", "6"))
                .andReturn();

        String html = pageWithFlash("/cart", refused.getFlashMap());
        String line = element(html, "line-" + omAli.getId());
        String errorId = "quantity-error-" + omAli.getId();

        assertThat(line).contains("aria-invalid=\"true\"", "aria-describedby=\"" + errorId + "\"", "autofocus");
        assertThat(line).contains("id=\"" + errorId + "\" role=\"alert\" class=\"alert\">Sorry, only 5 left.<");
        assertThat(line.indexOf("id=\"" + errorId + "\"")).as("message comes after the box")
                .isGreaterThan(line.indexOf("class=\"stepper\""))
                .isLessThan(line.indexOf("</form>"));
        assertThat(element(html, "line-" + koshari.getId())).doesNotContain("aria-invalid", "autofocus", "role=\"alert\"");
    }

    @Test
    @DisplayName("Without an error, no quantity box is marked wrong and none takes the focus")
    void normalCartHasNoFieldMarks() throws Exception {
        add(koshari, 2);

        String html = page("/cart");

        assertThat(html).doesNotContain("aria-invalid", "autofocus", "role=\"alert\"");
        assertThat(html).contains("<label for=\"quantity-" + koshari.getId() + "\">Quantity</label>");
    }

    @Test
    @DisplayName("A sold-out card has a quiet 'Sold out' bar instead of a button, so it lines up with the other cards (UI-6)")
    void soldOutCardKeepsItsShape() throws Exception {
        String html = page("/");
        String soldOut = element(html, "dish-" + hawawshi.getId());

        assertThat(soldOut).contains("<p class=\"sold-out-note\" aria-hidden=\"true\">Sold out</p>")
                .doesNotContain("<form", "<button");
        assertThat(element(html, "dish-" + koshari.getId())).doesNotContain("sold-out-note");
    }

    @Test
    @DisplayName("An empty menu shows its message in a friendly card with a picture")
    void emptyMenuIsStyled() throws Exception {
        repository.deleteAll();

        String html = page("/");

        assertThat(html).containsPattern(Pattern.compile(
                "<div class=\"empty-state\">\\s*<img class=\"empty-state__art\" src=\"/images/placeholders/cloche.svg\" alt=\"\""
                        + "[^>]*>\\s*<p class=\"notice empty-state__text\">Our menu is being updated. Please check back soon.</p>"));
        mockMvc.perform(get("/images/placeholders/cloche.svg")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("The stylesheet styles every state: readable 'Adding…', danger colour, red border, saving line, pressed and disabled links")
    void stylesheetHasEveryState() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(rule(css, ".btn--add.is-busy")).contains("color: var(--fb-surface);");
        assertThat(rule(css, ".alert")).contains("color: var(--fb-danger);");
        assertThat(rule(css, ".stepper__input[aria-invalid=\"true\"]")).contains("border: 2px solid var(--fb-danger);");
        assertThat(rule(css, ".cart-line[aria-busy=\"true\"] .cart-line__total")).contains("opacity: var(--fb-busy-opacity);");
        assertThat(rule(css, "a:active")).contains("color: var(--fb-primary-dark);");
        assertThat(rule(css, "a[aria-disabled=\"true\"]")).contains("pointer-events: none;");
        assertThat(css).contains(".btn[aria-disabled=\"true\"] {");
    }

    @Test
    @DisplayName("Cards and cart lines are laid out so a new message never moves the card or box beside it (UI-9)")
    void layoutKeepsControlsInPlace() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(rule(css, ".dish-grid")).contains("align-items: start;");
        assertThat(rule(css, ".dish-card__description")).contains("min-height: 2lh;");
        assertThat(rule(css, ".quantity-form")).contains("align-self: start;", "flex-direction: column;");
    }

    @Test
    @DisplayName("The cart script puts messages after the control, marks the wrong box and shows a saving line, without scrolling")
    void scriptKeepsControlsInPlace() throws IOException {
        String js = resource("static/js/cart.js");

        assertThat(js).contains("after.parentNode.insertBefore(alert, after.nextSibling);");
        assertThat(js).contains("input.setAttribute('aria-invalid', 'true');", "input.focus({ preventScroll: true });");
        assertThat(js).contains("lineElement.setAttribute('aria-busy', 'true');");
        assertThat(js).doesNotContain("scrollIntoView", "location.hash", "scrollTo(");
    }

    @Test
    @DisplayName("Checkout states have their markup: empty cart, field errors, a refused line, the busy Place order button")
    void checkoutStates() throws Exception {
        CheckoutPages pages = CheckoutPages.load(mockMvc, koshari, accounts);

        assertThat(pages.emptyCheckout()).contains("data-empty-state", "Your cart is empty.", "Browse the menu");
        assertThat(pages.checkout()).contains("data-checkout-form", "data-form-alert", "data-place-order",
                "<span class=\"btn__label\">Place order</span>", "data-checkout-line")
                .doesNotContain("aria-invalid", "field__error");
        assertThat(pages.checkoutWithErrors()).contains("class=\"field field--invalid\"", "aria-invalid=\"true\"",
                "class=\"field__error\" role=\"alert\"", "autofocus");

        String css = resource("static/css/site.css");
        assertThat(rule(css, ".btn--place.is-busy,\n.btn--place[aria-busy=\"true\"]")).contains("cursor: progress;");
        assertThat(rule(css, ".field input[aria-invalid=\"true\"],\n.field textarea[aria-invalid=\"true\"]"))
                .contains("border: 2px solid var(--fb-danger);");
        assertThat(rule(css, ".order-line.is-marked")).contains("var(--fb-danger)");
        assertThat(resource("static/js/checkout.js")).contains("button.setAttribute('aria-busy', 'true');",
                "button.setAttribute('aria-disabled', 'true');", "if (busy) {");
    }

    @Test
    @DisplayName("Without JavaScript, a dish sold out before Place order marks its line with the message, and the form keeps its values")
    void checkoutRefusedLine() throws Exception {
        AccountFixtures.logIn(session, AccountFixtures.buyerAccount(accounts)); // checkout needs a login (C-4)
        add(omAli, 2);
        String html = mockMvc.perform(get("/checkout").session(session)).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String token = html.replaceAll("(?s).*name=\"checkoutToken\" value=\"([^\"]+)\".*", "$1");
        omAli.setStock(0);
        repository.save(omAli);

        String refused = mockMvc.perform(post("/checkout").session(session).with(csrf())
                        .param("checkoutToken", token)
                        .param("address", "Villa 12, Dubai").param("paymentMethod", "CASH"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);

        assertThat(refused).containsPattern("class=\"order-line is-marked\"[^>]*>")
                .contains("<p class=\"alert line-status\" data-line-status>Om Ali is no longer available.</p>")
                .contains(">Villa 12, Dubai</textarea>", ">Delivering to</h2>");
    }

    private void add(MenuItem dish, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", dish.getId().toString()))
                    .andExpect(status().isSeeOther());
        }
    }

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String pageWithFlash(String path, FlashMap flashMap) throws Exception {
        return mockMvc.perform(get(path).session(session).flashAttrs(flashMap))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** From the element with this id up to the end of its list item. */
    private static String element(String html, String id) {
        int start = html.indexOf("id=\"" + id + "\"");
        assertThat(start).as("%s is on the page", id).isNotNegative();
        return html.substring(start, html.indexOf("</li>", start));
    }

    /** The body of the first rule whose selector is exactly this one. */
    private static String rule(String css, String selector) {
        css = css.replace("\r\n", "\n"); // same result on Windows (CRLF) and macOS/Linux (LF) checkouts
        int start = css.indexOf("\n" + selector + " {");
        assertThat(start).as("rule %s", selector).isNotNegative();
        return css.substring(start, css.indexOf('}', start));
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
