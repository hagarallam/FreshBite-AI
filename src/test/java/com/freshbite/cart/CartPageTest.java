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
    @DisplayName("Happy path")
    class HappyPath {

        @Test
        @DisplayName("Add stays on the menu at the same dish, with no message")
        void addRedirectsToDishWithoutMessage() throws Exception {
            mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString()))
                    .andExpect(status().isFound())
                    .andExpect(redirectedUrl("/#dish-" + koshari.getId()))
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
        @DisplayName("Changing a quantity stays on that cart line and recalculates the total")
        void updateQuantity() throws Exception {
            add(koshari, 2);

            mockMvc.perform(post("/cart/update").session(session).with(csrf())
                            .param("dishId", koshari.getId().toString()).param("quantity", "3"))
                    .andExpect(status().isFound())
                    .andExpect(redirectedUrl("/cart#line-" + koshari.getId()))
                    .andExpect(flash().attributeCount(0));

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
        @DisplayName("A refused add goes back to the dish and shows the message there with role=alert")
        void refusedAddShowsMessageAtDish() throws Exception {
            MvcResult result = mockMvc.perform(post("/cart/add").session(session).with(csrf())
                            .param("dishId", hawawshi.getId().toString()))
                    .andExpect(redirectedUrl("/#dish-" + hawawshi.getId()))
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
                    .andExpect(redirectedUrl("/cart#line-" + omAli.getId()))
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

    // ---- helpers ----

    private void add(MenuItem dish, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", dish.getId().toString()))
                    .andExpect(status().isFound())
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
