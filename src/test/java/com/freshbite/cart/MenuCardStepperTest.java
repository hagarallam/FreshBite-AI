package com.freshbite.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

/**
 * The dish card's quantity control after Add (007): the card shows "+ Add" or "− [n] +", always
 * drawn from the server's cart (contracts/ui-routes.md "GET /").
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Quantity buttons on the dish card after Add (007)")
class MenuCardStepperTest {

    private static final Pattern HIDDEN = Pattern.compile("\\shidden(=|\\s|>)");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository repository;

    private MockHttpSession session;
    private MenuItem koshari;
    private MenuItem basbousa;
    private MenuItem hawawshi;
    private MenuItem fatta;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        koshari = save("Koshari", Category.MAINS, "65.00", 30, true);
        basbousa = save("Basbousa", Category.DESSERTS, "30.00", 20, true);
        hawawshi = save("Hawawshi", Category.SANDWICHES, "35.00", 0, true);
        fatta = save("Fatta", Category.MAINS, "70.00", 8, false);
        session = new MockHttpSession();
    }

    @Nested
    @DisplayName("Add turns into the quantity control (User Story 1)")
    class AddTurnsIntoQuantity {

        @Test
        @DisplayName("With an empty cart the card shows \"+ Add\", and its quantity control is in the page but hidden")
        void emptyCartShowsAdd() throws Exception {
            String card = card(page("/"), koshari);

            assertThat(isHidden(openingTag(card, "data-cart-form=\"add\""))).isFalse();
            assertThat(isHidden(openingTag(card, "data-card-stepper"))).isTrue();
        }

        @Test
        @DisplayName("After adding Koshari once the card shows \"− 1 +\" (up to 20) and Add is hidden; other cards do not change")
        void afterAddShowsOne() throws Exception {
            add(koshari);

            String html = page("/");
            String stepper = openingTag(card(html, koshari), "data-card-stepper");
            assertThat(isHidden(stepper)).isFalse();
            assertThat(stepper).contains("data-quantity=\"1\"", "data-max=\"20\"",
                    "data-dish-id=\"" + koshari.getId() + "\"", "data-dish-name=\"Koshari\"");
            assertThat(isHidden(openingTag(card(html, koshari), "data-cart-form=\"add\""))).isTrue();

            String other = card(html, basbousa);
            assertThat(isHidden(openingTag(other, "data-cart-form=\"add\""))).isFalse();
            assertThat(isHidden(openingTag(other, "data-card-stepper"))).isTrue();
            assertThat(openingTag(other, "data-card-stepper")).contains("data-quantity=\"0\"");
        }

        @Test
        @DisplayName("The card shows the same \"− 1 +\" after a search (?q=kosh) and after choosing a category (?category=mains)")
        void sameAfterSearchAndCategory() throws Exception {
            add(koshari);

            for (String path : new String[] {"/?q=kosh", "/?category=mains"}) {
                String card = card(page(path), koshari);
                assertThat(isHidden(openingTag(card, "data-card-stepper"))).as(path).isFalse();
                assertThat(openingTag(card, "data-card-stepper")).as(path).contains("data-quantity=\"1\"");
                assertThat(isHidden(openingTag(card, "data-cart-form=\"add\""))).as(path).isTrue();
            }
        }

        @Test
        @DisplayName("At 1, − removes the dish; + asks for 2; both forms go back to the same menu (dishId, q, category, returnTo=menu)")
        void formsAtOne() throws Exception {
            add(koshari);

            String card = card(page("/?q=kosh"), koshari);
            String minus = form(card, "data-step=\"-1\"");
            assertThat(minus).contains("action=\"/cart/remove\"", "data-cart-form=\"card-step\"")
                    .doesNotContain("name=\"quantity\"");
            String plus = form(card, "data-step=\"1\"");
            assertThat(plus).contains("action=\"/cart/update\"", "data-cart-form=\"card-step\"")
                    .containsPattern("name=\"quantity\"\\s+value=\"2\"");
            for (String form : new String[] {minus, plus}) {
                assertThat(form).contains("name=\"dishId\" value=\"" + koshari.getId() + "\"",
                        "name=\"q\" value=\"kosh\"", "name=\"category\"", "name=\"returnTo\" value=\"menu\"",
                        "name=\"_csrf\"");
            }
        }

        @Test
        @DisplayName("At 2, − asks for 1 and + asks for 3")
        void formsAtTwo() throws Exception {
            add(koshari);
            add(koshari);

            String card = card(page("/"), koshari);
            assertThat(form(card, "data-step=\"-1\"")).contains("action=\"/cart/update\"")
                    .containsPattern("name=\"quantity\"\\s+value=\"1\"");
            assertThat(form(card, "data-step=\"1\"")).containsPattern("name=\"quantity\"\\s+value=\"3\"");
        }

        @Test
        @DisplayName("A sold-out dish still in the cart shows \"Sold out\" with no Add and no quantity control (FR-013)")
        void soldOutInCart() throws Exception {
            CartController.cartOf(session).put(hawawshi.getId(), 2);

            String card = card(page("/"), hawawshi);
            assertThat(card).contains(UserMessages.SOLD_OUT)
                    .doesNotContain("/cart/add").doesNotContain("data-card-stepper");
        }

        @Test
        @DisplayName("A hidden dish still in the cart has no card on the menu")
        void hiddenDishInCart() throws Exception {
            CartController.cartOf(session).put(fatta.getId(), 1);

            assertThat(page("/")).doesNotContain("id=\"dish-" + fatta.getId() + "\"");
        }

        @Test
        @DisplayName("The background add answers quantity 1 and \"Koshari added to your cart.\" for the toast")
        void backgroundAddAnswer() throws Exception {
            String json = mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .header("X-Requested-With", "fetch").accept("application/json")
                            .param("dishId", koshari.getId().toString()))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(json).contains("\"quantity\":1", "\"confirmation\":\"Koshari added to your cart.\"");
        }

        @Test
        @DisplayName("The card has no inline style and no form goes to an #anchor")
        void noStyleNoAnchor() throws Exception {
            add(koshari);

            for (String card : new String[] {card(page("/"), koshari), card(page("/"), basbousa)}) {
                assertThat(card).doesNotContain("style=\"").doesNotContainPattern("action=\"[^\"]*#");
            }
        }
    }

    @Nested
    @DisplayName("Changing the quantity from the card (User Story 2)")
    class ChangeFromCard {

        @Test
        @DisplayName("The card's + sends quantity 2 in the background: 200, quantity 2, header \"2 items · 130.00 AED\" and no toast text")
        void updateToTwo() throws Exception {
            add(koshari);

            String json = body(background("/cart/update", koshari, "2").andExpect(status().isOk()));
            assertThat(json).contains("\"ok\":true", "\"quantity\":2", "\"confirmation\":null",
                    "\"label\":\"Cart: 2 items · 130.00 AED\"");
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 2));
        }

        @Test
        @DisplayName("The card's − at 1 removes the dish in the background: the answer has no line")
        void removeAtOne() throws Exception {
            add(koshari);

            String json = body(background("/cart/remove", koshari, null).andExpect(status().isOk()));
            assertThat(json).contains("\"line\":null", "\"itemCount\":0");
            assertThat(cartLines()).isEmpty();
        }

        @Test
        @DisplayName("Quantity 21, 'abc' or -1 from the card is refused with \"Choose 1 to 20.\" and the cart is unchanged")
        void wrongQuantities() throws Exception {
            add(koshari);

            for (String quantity : new String[] {"21", "abc", "-1"}) {
                String json = body(background("/cart/update", koshari, quantity)
                        .andExpect(status().isUnprocessableContent()));
                assertThat(json).as("quantity %s", quantity).contains("\"message\":\"Choose 1 to 20.\"");
            }
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("6 when only 5 are left is refused with \"Sorry, only 5 left.\" and the cart is unchanged")
        void notEnoughStock() throws Exception {
            MenuItem omAli = save("Om Ali", Category.DESSERTS, "35.00", 5, true);
            CartController.cartOf(session).put(omAli.getId(), 5);

            String json = body(background("/cart/update", omAli, "6").andExpect(status().isUnprocessableContent()));
            assertThat(json).contains("\"message\":\"Sorry, only 5 left.\"");
            assertThat(cartLines()).containsExactly(Map.entry(omAli.getId(), 5));
        }

        @Test
        @DisplayName("A dish hidden after it was added is refused with \"Sorry, Koshari is not available right now.\"")
        void hiddenAfterAdd() throws Exception {
            add(koshari);
            koshari.setActive(false);
            repository.save(koshari);

            String json = body(background("/cart/update", koshari, "2").andExpect(status().isUnprocessableContent()));
            assertThat(json).contains("\"message\":\"Sorry, Koshari is not available right now.\"");
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("+ is drawn disabled at 20 (stock 30) and at 3 (stock 3), and enabled below that")
        void plusDisabledAtTheLimit() throws Exception {
            MenuItem kunafa = save("Kunafa", Category.DESSERTS, "40.00", 3, true);
            CartController.cartOf(session).put(koshari.getId(), 20);
            CartController.cartOf(session).put(kunafa.getId(), 3);
            CartController.cartOf(session).put(basbousa.getId(), 2);

            String html = page("/");
            assertThat(plusButton(card(html, koshari))).contains("disabled");
            assertThat(openingTag(card(html, koshari), "data-card-stepper")).contains("data-max=\"20\"");
            assertThat(plusButton(card(html, kunafa))).contains("disabled");
            assertThat(openingTag(card(html, kunafa), "data-card-stepper")).contains("data-max=\"3\"");
            assertThat(plusButton(card(html, basbousa))).doesNotContain("disabled");
        }

        @Test
        @DisplayName("A line above the stock left (5 in the cart, 3 left) is drawn with 5 and + disabled")
        void lineAboveStock() throws Exception {
            MenuItem kunafa = save("Kunafa", Category.DESSERTS, "40.00", 3, true);
            CartController.cartOf(session).put(kunafa.getId(), 5);

            String card = card(page("/"), kunafa);
            assertThat(openingTag(card, "data-card-stepper")).contains("data-quantity=\"5\"", "data-max=\"3\"");
            assertThat(plusButton(card)).contains("disabled");
        }

        @Test
        @DisplayName("Stock dropped to 4 after the page was shown: 5 is refused with \"Sorry, only 4 left.\" and the answer still has quantity 4 and max 4")
        void refusalCarriesTheLine() throws Exception {
            koshari.setStock(10);
            repository.save(koshari);
            CartController.cartOf(session).put(koshari.getId(), 4);
            koshari.setStock(4);
            repository.save(koshari);

            String json = body(background("/cart/update", koshari, "5").andExpect(status().isUnprocessableContent()));
            assertThat(json).contains("\"message\":\"Sorry, only 4 left.\"", "\"quantity\":4", "\"maxQuantity\":4");
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 4));
        }

        @Test
        @DisplayName("+ on a dish that is no longer in the cart (removed in another tab) changes nothing and answers no line")
        void notInTheCart() throws Exception {
            add(basbousa);

            String json = body(background("/cart/update", koshari, "2").andExpect(status().isOk()));
            assertThat(json).contains("\"line\":null");
            assertThat(cartLines()).containsExactly(Map.entry(basbousa.getId(), 1));
        }

        private String plusButton(String card) {
            String plus = form(card, "data-step=\"1\"");
            return plus.substring(plus.indexOf("<button"), plus.indexOf(">", plus.indexOf("<button")) + 1);
        }
    }

    @Nested
    @DisplayName("Without JavaScript the card's forms go back to the same menu (User Story 3)")
    class WithoutJavaScript {

        @Test
        @DisplayName("+ with a search goes back to /?q=kosh with 303 and no #anchor, and the card shows 2")
        void updateKeepsSearch() throws Exception {
            add(koshari);

            mockMvc.perform(plain("/cart/update", koshari).param("quantity", "2").param("returnTo", "menu")
                            .param("q", "kosh"))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/?q=kosh"));
            assertThat(openingTag(card(page("/?q=kosh"), koshari), "data-card-stepper"))
                    .contains("data-quantity=\"2\"");
        }

        @Test
        @DisplayName("+ with a category goes back to /?category=mains")
        void updateKeepsCategory() throws Exception {
            add(koshari);

            mockMvc.perform(plain("/cart/update", koshari).param("quantity", "2").param("returnTo", "menu")
                            .param("category", "mains"))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/?category=mains"));
        }

        @Test
        @DisplayName("− at 1 removes the dish and goes back to / where the card shows \"+ Add\" again")
        void removeGoesBackToMenu() throws Exception {
            add(koshari);

            mockMvc.perform(plain("/cart/remove", koshari).param("returnTo", "menu"))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/"));
            assertThat(cartLines()).isEmpty();
            assertThat(isHidden(openingTag(card(page("/"), koshari), "data-cart-form=\"add\""))).isFalse();
        }

        @Test
        @DisplayName("A refusal (quantity 21) goes back to the menu and shows \"Choose 1 to 20.\" under that card with role=alert")
        void refusalShownUnderTheCard() throws Exception {
            add(koshari);

            MvcResult result = mockMvc.perform(plain("/cart/update", koshari).param("quantity", "21")
                            .param("returnTo", "menu"))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/"))
                    .andReturn();
            String html = mockMvc.perform(get("/").session(session).flashAttrs(result.getFlashMap()))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(card(html, koshari)).contains("role=\"alert\"", "Choose 1 to 20.");
            assertThat(card(html, basbousa)).doesNotContain("role=\"alert\"");
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("Without returnTo, or with any other value (https://evil.example), update and remove go to /cart as before")
        void otherValuesGoToCart() throws Exception {
            add(koshari);

            mockMvc.perform(plain("/cart/update", koshari).param("quantity", "2"))
                    .andExpect(redirectedUrl("/cart"));
            mockMvc.perform(plain("/cart/update", koshari).param("quantity", "3")
                            .param("returnTo", "https://evil.example"))
                    .andExpect(redirectedUrl("/cart"));
            mockMvc.perform(plain("/cart/remove", koshari).param("returnTo", "MENU"))
                    .andExpect(redirectedUrl("/cart"));
            assertThat(cartLines()).isEmpty();
        }

        @Test
        @DisplayName("A card form sent without the anti-forgery token is refused with 403 and changes nothing")
        void noCsrf() throws Exception {
            add(koshari);

            mockMvc.perform(post("/cart/update").session(session).param("dishId", koshari.getId().toString())
                            .param("quantity", "2").param("returnTo", "menu"))
                    .andExpect(status().isForbidden());
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("+ for a dish that is no longer in the cart goes back to the menu, which shows \"+ Add\"")
        void notInTheCart() throws Exception {
            mockMvc.perform(plain("/cart/update", koshari).param("quantity", "2").param("returnTo", "menu"))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/"));
            assertThat(cartLines()).isEmpty();
            assertThat(isHidden(openingTag(card(page("/"), koshari), "data-cart-form=\"add\""))).isFalse();
        }

        private MockHttpServletRequestBuilder plain(String path, MenuItem dish) {
            return post(path).session(session).with(csrf()).param("dishId", dish.getId().toString());
        }
    }

    private ResultActions background(String path, MenuItem dish, String quantity) throws Exception {
        var request = post(path).session(session).with(csrf())
                .header("X-Requested-With", "fetch").accept("application/json")
                .param("dishId", dish.getId().toString());
        if (quantity != null) {
            request = request.param("quantity", quantity);
        }
        return mockMvc.perform(request);
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private Map<Long, Integer> cartLines() {
        Cart cart = (Cart) session.getAttribute(CartController.SESSION_CART);
        return cart == null ? Map.of() : cart.lines();
    }

    private void add(MenuItem dish) throws Exception {
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", dish.getId().toString()))
                .andExpect(status().isSeeOther());
    }

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** From the dish card's id up to the end of its list item. */
    private static String card(String html, MenuItem dish) {
        int start = html.indexOf("id=\"dish-" + dish.getId() + "\"");
        assertThat(start).as("%s has a card", dish.getName()).isNotNegative();
        return html.substring(start, html.indexOf("</li>", start));
    }

    /** The opening tag that holds this marker. */
    private static String openingTag(String html, String marker) {
        int at = html.indexOf(marker);
        assertThat(at).as("%s is there", marker).isNotNegative();
        return html.substring(html.lastIndexOf('<', at), html.indexOf('>', at) + 1);
    }

    /** The whole form whose opening tag holds this marker. */
    private static String form(String html, String marker) {
        int at = html.indexOf(marker);
        assertThat(at).as("%s is there", marker).isNotNegative();
        return html.substring(html.lastIndexOf("<form", at), html.indexOf("</form>", at));
    }

    private static boolean isHidden(String tag) {
        return HIDDEN.matcher(tag).find();
    }

    private MenuItem save(String name, Category category, String price, int stock, boolean active) {
        return repository.save(new MenuItem(name, "Fake description of " + name, category,
                new BigDecimal(price), stock, active));
    }
}
