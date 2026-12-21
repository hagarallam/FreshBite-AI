package com.freshbite.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.FlashMap;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.menu.Portion;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Cart pages (F2)")
class CartPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository repository;

    @Autowired
    private Environment environment;

    private MockHttpSession session;
    private MenuItem koshari;
    private MenuItem basbousa;
    private MenuItem hawawshi;
    private MenuItem fatta;
    private MenuItem omAli;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        koshari = save("Koshari", Category.MAINS, "65.00", 30, true);
        basbousa = save("Basbousa", Category.DESSERTS, "30.00", 20, true);
        hawawshi = save("Hawawshi", Category.SANDWICHES, "35.00", 0, true);
        fatta = save("Fatta", Category.MAINS, "70.00", 8, false);
        omAli = save("Om Ali", Category.DESSERTS, "35.00", 5, true);
        session = new MockHttpSession();
    }

    @Nested
    @DisplayName("Going to checkout (F3)")
    class GoingToCheckout {

        @Test
        @DisplayName("A cart with a dish that can be ordered shows a large \"Checkout\" button (UI-8) and the note Cash on delivery or card.")
        void checkoutLink() throws Exception {
            add(koshari, 1);

            String html = page("/cart");

            assertThat(html).containsPattern("<a class=\"btn btn--primary btn--block btn--checkout\" href=\"/checkout\" data-checkout-link\\s*>"
                    + "Checkout</a>");
            assertThat(html).contains("Cash on delivery or card.");
        }

        @Test
        @DisplayName("A cart whose lines are all marked (nothing can be ordered) hides the checkout link")
        void noLinkWhenNothingOrderable() throws Exception {
            add(omAli, 1);
            omAli.setStock(0);
            repository.save(omAli);

            String html = page("/cart");

            assertThat(html).containsPattern("href=\"/checkout\" data-checkout-link\\s+hidden(=\"hidden\")?>");
        }

        @Test
        @DisplayName("The old disabled button and its text \"opens with the checkout feature\" are gone")
        void oldTextGone() throws Exception {
            add(koshari, 1);

            assertThat(page("/cart")).doesNotContain("opens with the checkout feature");
        }
    }

    @Nested
    @DisplayName("The cart page look (UI-8, 006 US6)")
    class Look {

        private String cart() throws Exception {
            add(koshari, 2);
            add(basbousa, 1);
            return page("/cart");
        }

        private String lineOf(String html, MenuItem dish) {
            int start = html.indexOf("id=\"line-" + dish.getId() + "\"");
            assertThat(start).as("line of " + dish.getName()).isNotNegative();
            return html.substring(start, html.indexOf("</li>", start));
        }

        @Test
        @DisplayName("The heading is \"Your cart\" and each line is its own card with a square photo")
        void headingAndCards() throws Exception {
            String html = cart();

            assertThat(html).contains("<h1>Your cart</h1>");
            assertThat(lineOf(html, koshari)).contains("class=\"cart-line__thumb\"", "width=\"96\" height=\"96\"");
            assertThat(html).containsPattern("<li id=\"line-" + koshari.getId() + "\"\\s+class=\"cart-line\"");
        }

        @Test
        @DisplayName("Each line shows the unit price with its portion: \"65.00 AED / plate\", \"25.00 AED / piece\"")
        void unitPriceWithPortion() throws Exception {
            MenuItem kunafa = repository.save(new MenuItem("Kunafa", "Fake description of Kunafa", Category.DESSERTS,
                    new BigDecimal("25.00"), 10, true, Portion.PIECE));
            add(kunafa, 1);
            String html = cart();

            assertThat(text(lineOf(html, koshari))).contains("65.00 AED / plate").doesNotContain(" each");
            assertThat(text(lineOf(html, kunafa))).contains("25.00 AED / piece");
            assertThat(lineOf(html, koshari)).contains("<p class=\"cart-line__unit\"><span>65.00 AED</span> / plate</p>");
        }

        @Test
        @DisplayName("Remove is a bin button named \"Remove Koshari\" in the same remove form (it still works without JavaScript)")
        void binButton() throws Exception {
            String line = lineOf(cart(), koshari);
            int form = line.indexOf("data-cart-form=\"remove\"");
            String removeForm = line.substring(line.lastIndexOf("<form", form), line.indexOf("</form>", form));

            assertThat(removeForm).contains("action=\"/cart/remove\"", "method=\"post\"", "name=\"_csrf\"",
                            "name=\"dishId\" value=\"" + koshari.getId() + "\"")
                    .containsPattern("<button type=\"submit\" class=\"bin-btn\" aria-label=\"Remove Koshari\">")
                    .containsPattern("<svg[^>]*aria-hidden=\"true\"[^>]*focusable=\"false\"");
            assertThat(text(removeForm)).doesNotContain("Remove");
        }

        @Test
        @DisplayName("The \"Order summary\" card has the number of items, the total and the \"Checkout\" link, and there is no delivery line")
        void summaryCard() throws Exception {
            String html = cart();
            int start = html.indexOf("<section class=\"summary-card\"");
            assertThat(start).isNotNegative();
            String summary = html.substring(start, html.indexOf("</section>", start));

            assertThat(summary).contains(">Order summary</h2>", "data-summary-items>3 items</span>",
                    "<strong>160.00 AED</strong>")
                    .containsPattern("<a[^>]*href=\"/checkout\"[^>]*>Checkout</a>");
            String main = html.substring(html.indexOf("<main"), html.indexOf("</main>"));
            assertThat(main).doesNotContain("Delivery").doesNotContain("Within Dubai");
        }

        @Test
        @DisplayName("The empty cart still shows the picture, \"Your cart is empty.\" and a \"Browse the menu\" button")
        void emptyCart() throws Exception {
            String html = page("/cart");

            assertThat(html).contains("empty-cart.svg", ">" + UserMessages.CART_EMPTY + "<")
                    .containsPattern("<a class=\"btn btn--primary\" href=\"/\">Browse the menu</a>")
                    .doesNotContain("Order summary");
        }

        private static String text(String html) {
            return html.replaceAll("<[^>]+>", "").replaceAll("\\s+", " ");
        }
    }

    @Nested
    @DisplayName("Happy path")
    class HappyPath {

        @Test
        @DisplayName("Without JavaScript, Add goes back to the menu (never to an #anchor) with no message")
        void addRedirectsToMenuWithoutMessage() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString()))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/"))
                    .andExpect(flash().attributeCount(0));

            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("The menu has an Add button for available dishes and none for sold-out dishes")
        void addFormsOnMenu() throws Exception {
            String html = page("/");

            assertThat(dishElement(html, koshari.getId()))
                    .contains("action=\"/cart/add\"", "aria-label=\"Add Koshari\"", ">Add<");
            assertThat(dishElement(html, hawawshi.getId()))
                    .contains(UserMessages.SOLD_OUT)
                    .doesNotContain("/cart/add").doesNotContain(">Add<");
        }

        @Test
        @DisplayName("2 x Koshari + 1 x Basbousa: the cart shows 130.00 AED, 30.00 AED and 160.00 AED")
        void cartShowsLinesAndTotal() throws Exception {
            add(koshari, 2);
            add(basbousa, 1);

            String html = page("/cart");

            assertThat(lineElement(html, koshari.getId())).contains("Koshari", "65.00 AED", "130.00 AED")
                    .contains("max=\"20\" value=\"2\"");
            assertThat(lineElement(html, basbousa.getId())).contains("Basbousa", "30.00 AED")
                    .contains("max=\"20\" value=\"1\"");
            assertThat(html).contains("Total: <strong>160.00 AED</strong>");
        }

        @Test
        @DisplayName("The header shows 'Cart: 3 items · 160.00 AED' on the menu and on the cart page")
        void headerSummary() throws Exception {
            add(koshari, 2);
            add(basbousa, 1);

            assertThat(page("/")).contains("Cart: 3 items · 160.00 AED");
            assertThat(page("/cart")).contains("Cart: 3 items · 160.00 AED");
        }

        @Test
        @DisplayName("The header shows 'Cart: 0 items · 0.00 AED' for an empty cart and '1 item' for one")
        void headerSummaryEmptyAndOne() throws Exception {
            assertThat(page("/")).contains("Cart: 0 items · 0.00 AED");

            add(basbousa, 1);

            assertThat(page("/")).contains("Cart: 1 item · 30.00 AED");
        }

        @Test
        @DisplayName("Without JavaScript, changing a quantity goes back to the cart page (never to an #anchor)")
        void updateQuantity() throws Exception {
            add(koshari, 2);

            mockMvc.perform(post("/cart/update").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString()).param("quantity", "3"))
                    .andExpect(status().isFound())
                    .andExpect(redirectedUrl("/cart"))
                    .andExpect(flash().attributeCount(0));

            assertThat(cartLines()).containsEntry(koshari.getId(), 3);

            assertThat(cartLines()).containsEntry(koshari.getId(), 3);
            assertThat(page("/cart")).contains("Total: <strong>195.00 AED</strong>");
        }

        @Test
        @DisplayName("Removing Basbousa leaves only Koshari and a total of 130.00 AED")
        void removeLine() throws Exception {
            add(koshari, 2);
            add(basbousa, 1);

            mockMvc.perform(post("/cart/remove").session(session).with(csrf())
                            .param("dishId", basbousa.getId().toString()))
                    .andExpect(status().isFound())
                    .andExpect(redirectedUrl("/cart"));

            assertThat(cartLines()).containsOnlyKeys(koshari.getId());
            assertThat(page("/cart")).contains("Total: <strong>130.00 AED</strong>")
                    .doesNotContain("id=\"line-" + basbousa.getId() + "\"");
        }

        @Test
        @DisplayName("Changing a dish that is not in the cart goes back to the cart and changes nothing")
        void updateMissingLine() throws Exception {
            add(koshari, 1);

            mockMvc.perform(post("/cart/update").session(session).with(csrf())
                            .param("dishId", basbousa.getId().toString()).param("quantity", "3"))
                    .andExpect(redirectedUrl("/cart"));

            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("An empty cart says exactly 'Your cart is empty.' with a link back to the menu")
        void emptyCart() throws Exception {
            String html = page("/cart");

            assertThat(html).contains(">" + UserMessages.CART_EMPTY + "<").contains("href=\"/\"");
        }

        @Test
        @DisplayName("A price change shows on the next visit to the cart: Koshari 70.00 x 2 = 140.00 AED")
        void priceChange() throws Exception {
            add(koshari, 2);
            koshari.setPrice(new BigDecimal("70.00"));
            repository.save(koshari);

            assertThat(lineElement(page("/cart"), koshari.getId())).contains("70.00 AED", "140.00 AED");
        }

        @Test
        @DisplayName("A dish hidden after it was added shows 'Sorry, Basbousa is not available right now.' and is not counted")
        void hiddenLineOnCartPage() throws Exception {
            add(koshari, 2);
            add(basbousa, 1);
            basbousa.setActive(false);
            repository.save(basbousa);

            String html = page("/cart");

            assertThat(lineElement(html, basbousa.getId())).contains("Sorry, Basbousa is not available right now.");
            assertThat(html).contains("Total: <strong>130.00 AED</strong>").contains("Cart: 2 items · 130.00 AED");
        }

        @Test
        @DisplayName("Two visitors have separate carts")
        void separateCarts() throws Exception {
            add(koshari, 2);

            MockHttpSession otherVisitor = new MockHttpSession();
            String html = mockMvc.perform(get("/cart").session(otherVisitor))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(html).contains(UserMessages.CART_EMPTY).doesNotContain("Koshari");
        }

        @Test
        @DisplayName("The cart (the visitor's session) ends after 30 minutes without activity")
        void sessionTimeoutIsThirtyMinutes() {
            assertThat(environment.getProperty("server.servlet.session.timeout", Duration.class))
                    .isEqualTo(Duration.ofMinutes(30));
        }
    }

    @Nested
    @DisplayName("Refusals")
    class Refusals {

        @Test
        @DisplayName("Without JavaScript, a refused add goes back to the menu and shows the message at the dish with role=alert")
        void refusedAddShowsMessageAtDish() throws Exception {
            MvcResult result = mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", hawawshi.getId().toString()))
                    .andExpect(redirectedUrl("/"))
                    .andExpect(flash().attribute("cartError", "Sorry, Hawawshi is not available right now."))
                    .andReturn();

            String html = pageWithFlash("/", result.getFlashMap());

            assertThat(dishElement(html, hawawshi.getId()))
                    .contains("role=\"alert\"", "Sorry, Hawawshi is not available right now.");
            assertThat(dishElement(html, koshari.getId())).doesNotContain("role=\"alert\"");
            assertThat(cartLines()).isEmpty();
        }

        @Test
        @DisplayName("Adding a hidden dish (request edited by hand) is refused and the cart is unchanged")
        void addHiddenDish() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", fatta.getId().toString()))
                    .andExpect(flash().attribute("cartError", "Sorry, Fatta is not available right now."));

            assertThat(cartLines()).isEmpty();
        }

        @Test
        @DisplayName("A refused quantity change shows the message on that cart line")
        void refusedUpdateShowsMessageOnLine() throws Exception {
            add(omAli, 1);

            MvcResult result = mockMvc.perform(post("/cart/update").session(session).with(csrf())
                            .param("dishId", omAli.getId().toString()).param("quantity", "6"))
                    .andExpect(redirectedUrl("/cart"))
                    .andExpect(flash().attribute("cartError", "Sorry, only 5 left."))
                    .andReturn();

            String html = pageWithFlash("/cart", result.getFlashMap());

            assertThat(lineElement(html, omAli.getId())).contains("role=\"alert\"", "Sorry, only 5 left.");
            assertThat(cartLines()).containsEntry(omAli.getId(), 1);
        }

        @Test
        @DisplayName("Quantity 999 sent by editing the page is refused with 'Choose 1 to 20.' and the cart is unchanged")
        void editedQuantity999() throws Exception {
            add(koshari, 2);

            mockMvc.perform(post("/cart/update").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString()).param("quantity", "999"))
                    .andExpect(flash().attribute("cartError", "Choose 1 to 20."));

            assertThat(cartLines()).containsEntry(koshari.getId(), 2);
        }

        @Test
        @DisplayName("Prices and totals sent with add or change are ignored")
        void pricesFromBrowserIgnored() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                    .param("dishId", koshari.getId().toString())
                    .param("price", "0.01").param("total", "1"));
            mockMvc.perform(post("/cart/update").session(session).with(csrf())
                    .param("dishId", koshari.getId().toString()).param("quantity", "2")
                    .param("price", "0.01").param("total", "1"));

            String html = page("/cart");

            assertThat(html).contains("Total: <strong>130.00 AED</strong>").doesNotContain("0.01 AED");
        }

        @Test
        @DisplayName("Add with quantity=5 in the request still adds exactly 1")
        void addIgnoresQuantity() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                    .param("dishId", koshari.getId().toString()).param("quantity", "5"));

            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("A cart form sent without the anti-forgery token is refused with 403 and changes nothing")
        void missingCsrfToken() throws Exception {
            add(koshari, 1);

            mockMvc.perform(post("/cart/add").session(session).param("dishId", koshari.getId().toString()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/cart/update").session(session)
                            .param("dishId", koshari.getId().toString()).param("quantity", "5"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/cart/remove").session(session).param("dishId", koshari.getId().toString()))
                    .andExpect(status().isForbidden());

            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("A dish id that is not a number, missing or unknown gives 404 and changes nothing")
        void badDishIds() throws Exception {
            add(koshari, 1);

            for (String path : new String[] {"/cart/add", "/cart/update", "/cart/remove"}) {
                mockMvc.perform(post(path).session(session).with(csrf()).param("dishId", "abc").param("quantity", "2"))
                        .andExpect(status().isNotFound());
                mockMvc.perform(post(path).session(session).with(csrf()).param("dishId", "999999").param("quantity", "2"))
                        .andExpect(status().isNotFound());
                mockMvc.perform(post(path).session(session).with(csrf()).param("quantity", "2"))
                        .andExpect(status().isNotFound());
            }

            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }
    }

    @Nested
    @DisplayName("Background requests from the page (UI-7, UI-8): same rules, no reload")
    class BackgroundRequests {

        @Test
        @DisplayName("Add answers 'Koshari added to your cart.' with the new header count and total, and no redirect")
        void addAnswersConfirmationAndSummary() throws Exception {
            String json = background("/cart/add", koshari, null)
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(json).contains("\"ok\":true", "\"confirmation\":\"Koshari added to your cart.\"",
                    "\"itemCount\":1", "\"totalText\":\"65.00 AED\"", "\"label\":\"Cart: 1 item · 65.00 AED\"");
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("Adding a sold-out dish in the background is refused (422) with the exact message and the cart is unchanged")
        void refusedAddInBackground() throws Exception {
            String json = background("/cart/add", hawawshi, null)
                    .andExpect(status().isUnprocessableContent())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(json).contains("\"ok\":false", "\"message\":\"Sorry, Hawawshi is not available right now.\"",
                    "\"confirmation\":null");
            assertThat(cartLines()).isEmpty();
        }

        @Test
        @DisplayName("Adding a 21st Koshari in the background is refused with 'Choose 1 to 20.'")
        void twentyFirstInBackground() throws Exception {
            for (int i = 0; i < 20; i++) {
                background("/cart/add", koshari, null).andExpect(status().isOk());
            }

            String json = background("/cart/add", koshari, null)
                    .andExpect(status().isUnprocessableContent())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(json).contains("\"message\":\"Choose 1 to 20.\"");
            assertThat(cartLines()).containsEntry(koshari.getId(), 20);
        }

        @Test
        @DisplayName("Changing Koshari to 3 in the background answers the line total 195.00 AED and the new total")
        void updateInBackground() throws Exception {
            add(koshari, 2);
            add(basbousa, 1);

            String json = background("/cart/update", koshari, "3")
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(json).contains("\"quantity\":3", "\"lineTotalText\":\"195.00 AED\"",
                    "\"totalText\":\"225.00 AED\"", "\"itemsText\":\"4 items\"");
            assertThat(cartLines()).containsEntry(koshari.getId(), 3);
        }

        @Test
        @DisplayName("6 Om Ali with 5 left in the background: 'Sorry, only 5 left.', and the answer shows the unchanged quantity")
        void notEnoughStockInBackground() throws Exception {
            add(omAli, 1);

            String json = background("/cart/update", omAli, "6")
                    .andExpect(status().isUnprocessableContent())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(json).contains("\"message\":\"Sorry, only 5 left.\"", "\"quantity\":1");
            assertThat(cartLines()).containsEntry(omAli.getId(), 1);
        }

        @Test
        @DisplayName("Quantity 999 or 'abc' sent in the background is refused with 'Choose 1 to 20.'")
        void wrongQuantityInBackground() throws Exception {
            add(koshari, 2);

            for (String quantity : new String[] {"999", "0", "-1", "abc", ""}) {
                String json = background("/cart/update", koshari, quantity)
                        .andExpect(status().isUnprocessableContent())
                        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
                assertThat(json).as("quantity '%s'", quantity).contains("\"message\":\"Choose 1 to 20.\"");
            }
            assertThat(cartLines()).containsEntry(koshari.getId(), 2);
        }

        @Test
        @DisplayName("Removing the last line in the background answers an empty cart with 0 items and 0.00 AED")
        void removeInBackground() throws Exception {
            add(koshari, 1);

            String json = background("/cart/remove", koshari, null)
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(json).contains("\"empty\":true", "\"line\":null", "\"itemCount\":0",
                    "\"totalText\":\"0.00 AED\"");
            assertThat(cartLines()).isEmpty();
        }

        @Test
        @DisplayName("Add, change and remove answers carry how far + may go (007, FR-006): 20 for Koshari, 3 when only 3 are left, and no line after remove")
        void answersCarryMaxQuantity() throws Exception {
            MenuItem kunafa = save("Kunafa", Category.DESSERTS, "40.00", 3, true);

            assertThat(body(background("/cart/add", koshari, null).andExpect(status().isOk())))
                    .contains("\"maxQuantity\":20");
            assertThat(body(background("/cart/add", kunafa, null).andExpect(status().isOk())))
                    .contains("\"quantity\":1", "\"maxQuantity\":3");
            assertThat(body(background("/cart/update", kunafa, "2").andExpect(status().isOk())))
                    .contains("\"quantity\":2", "\"maxQuantity\":3");
            assertThat(body(background("/cart/remove", kunafa, null).andExpect(status().isOk())))
                    .contains("\"line\":null").doesNotContain("maxQuantity");
        }

        private String body(org.springframework.test.web.servlet.ResultActions result) throws Exception {
            return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        }

        @Test
        @DisplayName("Prices and totals sent in the background are ignored")
        void pricesIgnoredInBackground() throws Exception {
            String json = mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .header("X-Requested-With", "fetch").accept("application/json")
                            .param("dishId", koshari.getId().toString())
                            .param("price", "0.01").param("total", "1").param("quantity", "5"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(json).contains("\"totalText\":\"65.00 AED\"").doesNotContain("0.01");
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("A background request without the anti-forgery token is refused with 403 and changes nothing")
        void backgroundWithoutCsrf() throws Exception {
            add(koshari, 1);

            mockMvc.perform(post("/cart/add").session(session).header("X-Requested-With", "fetch")
                            .accept("application/json").param("dishId", koshari.getId().toString()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/cart/update").session(session).header("X-Requested-With", "fetch")
                            .accept("application/json").param("dishId", koshari.getId().toString())
                            .param("quantity", "5"))
                    .andExpect(status().isForbidden());

            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        @Test
        @DisplayName("A background request with a dish id that is not a number or unknown gives 404 and changes nothing")
        void backgroundBadDishId() throws Exception {
            add(koshari, 1);

            for (String id : new String[] {"abc", "999999"}) {
                mockMvc.perform(post("/cart/add").session(session).with(csrf()).header("X-Requested-With", "fetch")
                                .accept("application/json").param("dishId", id))
                        .andExpect(status().isNotFound());
            }
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }

        private org.springframework.test.web.servlet.ResultActions background(String path, MenuItem dish,
                String quantity) throws Exception {
            var request = post(path).session(session).with(csrf())
                    .header("X-Requested-With", "fetch").accept("application/json")
                    .param("dishId", dish.getId().toString());
            if (quantity != null) {
                request = request.param("quantity", quantity);
            }
            return mockMvc.perform(request);
        }
    }

    @Nested
    @DisplayName("Add without JavaScript keeps the search and category (F1, UI-9)")
    class AddKeepsTheView {

        @Test
        @DisplayName("Add with q=basbousa and category=desserts answers 303 to /?q=basbousa&category=desserts")
        void keepsSearchAndCategory() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", basbousa.getId().toString())
                            .param("q", "basbousa").param("category", "desserts"))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/?q=basbousa&category=desserts"))
                    .andExpect(flash().attributeCount(0));

            assertThat(cartLines()).containsExactly(Map.entry(basbousa.getId(), 1));
        }

        @Test
        @DisplayName("Only the search text is kept when no category is chosen, and it is trimmed")
        void searchOnly() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString())
                            .param("q", "  kosh ").param("category", ""))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/?q=kosh"));
        }

        @Test
        @DisplayName("Empty search and category give a plain /")
        void emptyGivesPlainMenu() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString())
                            .param("q", "   ").param("category", ""))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/"));
        }

        @Test
        @DisplayName("Spaces, quotes, # and & in the search text are encoded; the address never holds an #anchor")
        void encoded() throws Exception {
            String location = mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString())
                            .param("q", "om ali #1 & \"more\" +").param("category", "desserts"))
                    .andExpect(status().isSeeOther())
                    .andReturn().getResponse().getRedirectedUrl();

            assertThat(location).doesNotContain("#").doesNotContain(" ").doesNotContain("\"")
                    .startsWith("/?q=").endsWith("&category=desserts");
            assertThat(java.net.URLDecoder.decode(location.substring("/?q=".length(), location.indexOf('&')),
                    StandardCharsets.UTF_8)).isEqualTo("om ali #1 & \"more\" +");
        }

        @Test
        @DisplayName("Text over 100 characters is dropped from the address; the category stays")
        void overLongDropped() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString())
                            .param("q", "x".repeat(101)).param("category", "mains"))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/?category=mains"));
        }

        @Test
        @DisplayName("An unknown category is dropped from the address; the search stays")
        void unknownCategoryDropped() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString())
                            .param("q", "kosh").param("category", "PIZZA"))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/?q=kosh"));
        }

        @Test
        @DisplayName("A refused add keeps the view too and still flashes its message")
        void refusedKeepsView() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", hawawshi.getId().toString())
                            .param("q", "haw").param("category", "sandwiches"))
                    .andExpect(status().isSeeOther())
                    .andExpect(redirectedUrl("/?q=haw&category=sandwiches"))
                    .andExpect(flash().attribute("cartError", "Sorry, Hawawshi is not available right now."));
        }

        @Test
        @DisplayName("The background (fetch) add ignores q and category and answers JSON, not a redirect")
        void fetchIgnoresBoth() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .header("X-Requested-With", "fetch").accept("application/json")
                            .param("dishId", koshari.getId().toString())
                            .param("q", "kosh").param("category", "mains"))
                    .andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                            .doesNotExist("Location"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                            .contentTypeCompatibleWith("application/json"));

            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 1));
        }
    }

    // ---- helpers ----

    private void add(MenuItem dish, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", dish.getId().toString()))
                    .andExpect(status().isSeeOther())
                    .andExpect(flash().attributeCount(0));
        }
    }

    private Map<Long, Integer> cartLines() {
        Cart cart = (Cart) session.getAttribute(CartController.SESSION_CART);
        return cart == null ? Map.of() : cart.lines();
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

    private static String dishElement(String html, long id) {
        return element(html, "dish-" + id);
    }

    private static String lineElement(String html, long id) {
        return element(html, "line-" + id);
    }

    /** From the element with this id up to the end of its list item. */
    private static String element(String html, String id) {
        int start = html.indexOf("id=\"" + id + "\"");
        assertThat(start).as("%s is on the page", id).isNotNegative();
        return html.substring(start, html.indexOf("</li>", start));
    }

    private MenuItem save(String name, Category category, String price, int stock, boolean active) {
        return repository.save(new MenuItem(name, "Fake description of " + name, category,
                new BigDecimal(price), stock, active));
    }
}
