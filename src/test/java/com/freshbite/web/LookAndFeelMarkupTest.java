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
import java.util.List;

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

import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

/**
 * The look-and-feel rules (UI-1 to UI-11) that can be read from the HTML, CSS and JavaScript.
 * How the pages really look at 375 px and 1280 px is checked in a browser (UI-12, screenshots in
 * docs/screenshots/).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Look and feel (UI-1 to UI-11)")
class LookAndFeelMarkupTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository repository;

    private String menuHtml;
    private String cartHtml;

    @BeforeEach
    void loadPages() throws Exception {
        repository.deleteAll();
        MenuItem koshari = repository.save(new MenuItem("Koshari", "Fake description", Category.MAINS,
                new BigDecimal("65.00"), 30, true));
        repository.save(new MenuItem("Hawawshi", "Fake description", Category.SANDWICHES,
                new BigDecimal("35.00"), 0, true));
        repository.save(new MenuItem("Karkadeh", "Fake description", Category.DRINKS,
                new BigDecimal("12.00"), 10, true));
        repository.save(new MenuItem("House Stew", "Fake dish that has no photo", Category.MAINS,
                new BigDecimal("40.00"), 10, true));

        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", koshari.getId().toString()))
                .andExpect(status().isFound());
        menuHtml = page("/", session);
        cartHtml = page("/cart", session);
    }

    @Test
    @DisplayName("The stylesheet defines every brand colour of UI-1 as a CSS variable")
    void brandColourTokens() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(css).contains("--fb-primary: #C2410C;", "--fb-primary-dark: #9A3412;", "--fb-accent: #E9A23B;",
                "--fb-ink: #1C1917;", "--fb-muted: #57534E;", "--fb-cream: #FFF8F0;", "--fb-surface: #FFFFFF;",
                "--fb-sand: #F1E4D3;", "--fb-success: #2F7D32;", "--fb-danger: #B42318;");
    }

    @Test
    @DisplayName("The stylesheet has the spacing scale 4 to 64 px and 16 px rounded corners (UI-3)")
    void spacingAndShapeTokens() throws IOException {
        String css = resource("static/css/site.css");

        for (String space : List.of("4px", "8px", "12px", "16px", "24px", "32px", "48px", "64px")) {
            assertThat(css).containsPattern("--fb-space-\\d: " + space + ";");
        }
        assertThat(css).contains("--fb-radius: 16px;");
    }

    @Test
    @DisplayName("No page uses inline style attributes; looks come only from site.css (UI-3)")
    void noInlineStyles() {
        for (String html : List.of(menuHtml, cartHtml)) {
            assertThat(html).doesNotContain("style=\"");
        }
    }

    @Test
    @DisplayName("Animations are turned off when the visitor asks for reduced motion (UI-9)")
    void reducedMotion() throws IOException {
        assertThat(resource("static/css/site.css")).contains("@media (prefers-reduced-motion: reduce)");
    }

    @Test
    @DisplayName("The menu grid has 1 column on phones, 2 from 640 px and 3 from 1024 px (UI-5)")
    void responsiveGrid() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(css).contains("@media (min-width: 640px)", "@media (min-width: 1024px)",
                "grid-template-columns: repeat(2, minmax(0, 1fr));", "grid-template-columns: repeat(3, minmax(0, 1fr));");
    }

    @Test
    @DisplayName("The menu has the welcome banner and a link to each category that has dishes (UI-5)")
    void bannerAndCategoryLinks() {
        assertThat(menuHtml).contains("Egyptian home cooking, delivered across Dubai")
                .contains("href=\"#cat-mains\"", "href=\"#cat-sandwiches\"", "href=\"#cat-drinks\"")
                .contains("id=\"cat-mains\"", "id=\"cat-sandwiches\"", "id=\"cat-drinks\"")
                .doesNotContain("href=\"#cat-desserts\"");
    }

    @Test
    @DisplayName("Every dish card shows its own photo with the dish name as alt text (UI-6, UI-11)")
    void dishPictures() {
        assertThat(menuHtml).containsPattern("src=\"/images/dishes/koshari.jpg\"\\s+alt=\"Koshari\"")
                .containsPattern("src=\"/images/dishes/hawawshi.jpg\"\\s+alt=\"Hawawshi\"")
                .containsPattern("src=\"/images/dishes/karkadeh.jpg\"\\s+alt=\"Karkadeh\"");
    }

    @Test
    @DisplayName("The Add button sits on its own row under the price and fills the card's width (UI-6)")
    void addButtonIsFullWidth() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(css).containsPattern("\\.add-form \\{[^}]*flex-basis: 100%;")
                .containsPattern("\\.add-form \\.btn--add \\{[^}]*width: 100%;");
    }

    @Test
    @DisplayName("A dish without a photo shows the branded placeholder of its category, with the dish name as alt text (UI-11)")
    void dishWithoutPhotoUsesPlaceholder() {
        assertThat(menuHtml).containsPattern("src=\"/images/placeholders/mains.svg\"\\s+alt=\"House Stew\"");
    }

    @Test
    @DisplayName("A sold-out card is marked for the greyscale style and shows the 'Sold out' badge (UI-6)")
    void soldOutCard() {
        assertThat(menuHtml).containsPattern("class=\"dish-card is-sold-out\"[^>]*>")
                .contains("<span class=\"badge badge--sold-out\">Sold out</span>");
    }

    @Test
    @DisplayName("The header shows the item-count badge and the total; every page loads the cart script (UI-4, UI-7)")
    void headerBadgeAndScript() {
        for (String html : List.of(menuHtml, cartHtml)) {
            assertThat(html).contains("data-cart-count>1</span>", "data-cart-total>65.00 AED</span>")
                    .contains("<script src=\"/js/cart.js\" defer></script>");
        }
    }

    @Test
    @DisplayName("The cart page has the quantity stepper and the order summary card (UI-8)")
    void cartStepperAndSummary() {
        assertThat(cartHtml).contains("aria-label=\"Decrease quantity of Koshari\"", "aria-label=\"Increase quantity of Koshari\"")
                .contains("Order summary");
    }

    @Test
    @DisplayName("The cart script sends forms in the background with the form's CSRF token and never reloads or scrolls (UI-7, UI-9)")
    void cartScriptStaysInPlace() throws IOException {
        String js = resource("static/js/cart.js");

        assertThat(js).contains("new FormData(form)", "'X-Requested-With': 'fetch'", "event.preventDefault()")
                .doesNotContain("location.reload").doesNotContain("scrollTo").doesNotContain("scrollIntoView")
                .doesNotContain("location.hash");
    }

    @Test
    @DisplayName("The menu loads menu.js, which only marks the chip of the section being read and never scrolls (UI-5, UI-9)")
    void menuScriptMarksTheCurrentChip() throws IOException {
        String js = resource("static/js/menu.js");

        assertThat(menuHtml).contains("<script src=\"/js/menu.js\" defer></script>");
        assertThat(cartHtml).doesNotContain("/js/menu.js");
        assertThat(js).contains("IntersectionObserver", "'aria-current', 'location'")
                .doesNotContain("scrollTo").doesNotContain("scrollIntoView").doesNotContain("scrollBy")
                .doesNotContain("scrollTop").doesNotContain("scrollLeft").doesNotContain("location.hash");
        assertThat(resource("static/css/site.css")).containsPattern("\\.chip\\[aria-current=\"location\"\\] \\{");
    }

    @Test
    @DisplayName("The welcome banner shows two dish photos as decoration, with empty alt text (UI-5)")
    void bannerPhotos() {
        assertThat(menuHtml).containsPattern("<div class=\"hero__art\" aria-hidden=\"true\">\\s*<img class=\"hero__photo\" src=\"/images/dishes/koshari.jpg\" alt=\"\"")
                .containsPattern("<img class=\"hero__photo hero__photo--small\" src=\"/images/dishes/basbousa.jpg\" alt=\"\"");
    }

    @Test
    @DisplayName("Visitors who are not logged in can load the stylesheet, cart script, font, dish photos and illustrations")
    void staticFilesArePublic() throws Exception {
        for (String path : List.of("/css/site.css", "/js/cart.js", "/fonts/fraunces-latin.woff2",
                "/images/dishes/koshari.jpg", "/images/placeholders/mains.svg", "/images/logo-mark.svg",
                "/images/hero-bowl.svg", "/images/placeholders/cloche.svg", "/js/menu.js",
                "/images/placeholders/error-plate.svg")) {
            mockMvc.perform(get(path)).andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("Checkout and order pages have no inline styles, load checkout.js from this site, and the stylesheet styles their parts")
    void checkoutPages() throws Exception {
        MenuItem dish = repository.findAll().get(0);
        CheckoutPages pages = CheckoutPages.load(mockMvc, dish);

        for (String html : List.of(pages.emptyCheckout(), pages.checkout(), pages.checkoutWithErrors(), pages.order())) {
            assertThat(html).doesNotContain("style=\"").doesNotContainPattern("src=\"(https?:)?//");
        }
        assertThat(pages.checkout()).contains("<script src=\"/js/checkout.js\" defer></script>");
        assertThat(menuHtml).doesNotContain("/js/checkout.js");
        assertThat(cartHtml).doesNotContain("/js/checkout.js");
        mockMvc.perform(get("/js/checkout.js")).andExpect(status().isOk());

        String css = resource("static/css/site.css");
        assertThat(css).contains(".checkout-layout {", ".field {", ".field__error {", ".pay-choice {",
                ".pay-choice:has(input:checked) {", ".status-pill {", ".order-lines {");
        for (String status : List.of("awaiting-payment", "new", "preparing", "out-for-delivery", "delivered", "cancelled")) {
            assertThat(css).contains(".status-pill--" + status + " {");
        }
        assertThat(css).containsPattern("@media \\(min-width: 1024px\\) \\{(?s:.*)\\.checkout-layout \\{\\s*grid-template-columns");
    }

    @Test
    @DisplayName("The checkout script sends Place order in the background with the form's CSRF token and never reloads, scrolls or changes the #anchor")
    void checkoutScriptStaysInPlace() throws IOException {
        String js = resource("static/js/checkout.js");

        assertThat(js).contains("new FormData(form)", "'X-Requested-With': 'fetch'", "event.preventDefault()",
                        "aria-busy", "Placing order", "form.submit()", "Something went wrong. Please try again.",
                        "updateTotals(answer.cart)")
                .doesNotContain("location.reload").doesNotContain("scrollTo").doesNotContain("scrollIntoView")
                .doesNotContain("location.hash");
    }

    private String page(String path, MockHttpSession session) throws Exception {
        return mockMvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
