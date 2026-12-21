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

import com.freshbite.account.CustomerAccountRepository;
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
    private CustomerAccountRepository accounts;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository repository;

    private String menuHtml;
    private String cartHtml;
    private MenuItem koshari;

    @BeforeEach
    void loadPages() throws Exception {
        repository.deleteAll();
        koshari = repository.save(new MenuItem("Koshari", "Fake description", Category.MAINS,
                new BigDecimal("65.00"), 30, true));
        repository.save(new MenuItem("Hawawshi", "Fake description", Category.SANDWICHES,
                new BigDecimal("35.00"), 0, true));
        repository.save(new MenuItem("Karkadeh", "Fake description", Category.DRINKS,
                new BigDecimal("12.00"), 10, true));
        repository.save(new MenuItem("House Stew", "Fake dish that has no photo", Category.MAINS,
                new BigDecimal("40.00"), 10, true));

        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", koshari.getId().toString()))
                .andExpect(status().isSeeOther());
        menuHtml = page("/", session);
        cartHtml = page("/cart", session);
    }

    @Test
    @DisplayName("The stylesheet defines every brand colour of UI-1 as a CSS variable")
    void brandColourTokens() throws IOException {
        String css = resource("static/css/site.css");

        // UI-1 as updated on 2026-12-20 (feature 006, change C-7): deep green, orange only for the cart badge.
        assertThat(css).contains("--fb-primary: #166534;", "--fb-primary-dark: #14532D;", "--fb-accent: #F97316;",
                "--fb-ink: #1C1917;", "--fb-muted: #57534E;", "--fb-cream: #FFF8F0;", "--fb-surface: #FFFFFF;",
                "--fb-sand: #F1E4D3;", "--fb-success: #2F7D32;", "--fb-danger: #B42318;");
    }

    @Test
    @DisplayName("The browser bar colour is the primary green, not the old orange (UI-1, SC-010)")
    void themeColourIsGreen() {
        for (String html : List.of(menuHtml, cartHtml)) {
            assertThat(html).contains("<meta name=\"theme-color\" content=\"#166534\">").doesNotContain("#C2410C");
        }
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
    @DisplayName("The menu grid has 1 column on phones, 2 from 640 px, 3 from 1024 px and 4 from 1200 px, at most 1280 px wide (UI-5)")
    void responsiveGrid() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(css).contains("@media (min-width: 640px)", "@media (min-width: 1024px)",
                "grid-template-columns: repeat(2, minmax(0, 1fr));", "grid-template-columns: repeat(3, minmax(0, 1fr));");
        assertThat(css).containsPattern("@media \\(min-width: 1200px\\) \\{\\s*\\.dish-grid \\{\\s*"
                + "grid-template-columns: repeat\\(4, minmax\\(0, 1fr\\)\\);");
        assertThat(css).contains("--fb-content: 80rem;");
    }

    @Test
    @DisplayName("The banner has the \"Fresh every day\" label, the UI-5 heading with part in green and a supporting line (UI-5)")
    void banner() throws IOException {
        String hero = between(menuHtml, "<section class=\"hero\"", "</section>");

        assertThat(hero).containsPattern("<p class=\"hero__label\">Fresh every day</p>")
                .contains("Koshari, molokhia, taameya and more, from our kitchen to your door.");
        String heading = between(hero, "<h1", "</h1>");
        assertThat(heading.replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").strip())
                .isEqualTo("Egyptian home cooking, delivered across Dubai");
        assertThat(heading).contains("<span class=\"hero__accent\">");
        assertThat(resource("static/css/site.css")).containsPattern("\\.hero__accent \\{[^}]*color: var\\(--fb-primary\\);");
    }

    @Test
    @DisplayName("The reassurance strip has three points, each with a small icon in a pale-green circle (UI-5)")
    void reassuranceStrip() throws IOException {
        String strip = between(menuHtml, "<ul class=\"strip\"", "</ul>");

        assertThat(strip).contains("Delivery within Dubai", "Cash on delivery or card", "Cooked fresh every day")
                .contains("/images/icons/delivery.svg", "/images/icons/payment.svg", "/images/icons/fresh.svg");
        assertThat(menuHtml.indexOf("<ul class=\"strip\"")).isGreaterThan(menuHtml.indexOf("</section>"));
        assertThat(resource("static/css/site.css")).containsPattern("\\.strip__icon \\{[^}]*background: var\\(--fb-primary-soft\\);");
    }

    @Test
    @DisplayName("\"Our menu\" is the heading above the chips, with the dish count beside it (UI-5)")
    void ourMenuHeading() {
        int heading = menuHtml.indexOf(">Our menu</h2>");

        assertThat(heading).isNotNegative();
        assertThat(menuHtml.indexOf("data-menu-count")).isGreaterThan(heading);
        assertThat(menuHtml.indexOf("class=\"category-nav\"")).isGreaterThan(heading);
    }

    @Test
    @DisplayName("The chips are links to / and /?category=..., one per category with dishes, with \"All\" chosen (UI-5)")
    void chipsAreFilterLinks() {
        String nav = between(menuHtml, "class=\"category-nav\"", "</nav>");

        assertThat(nav).containsPattern("<a class=\"chip\" href=\"/\" data-category=\"\" aria-current=\"page\">All</a>")
                .containsPattern("<a class=\"chip\" href=\"/\\?category=mains\" data-category=\"mains\">Mains</a>")
                .containsPattern("<a class=\"chip\" href=\"/\\?category=sandwiches\" data-category=\"sandwiches\">Sandwiches</a>")
                .containsPattern("<a class=\"chip\" href=\"/\\?category=drinks\" data-category=\"drinks\">Drinks</a>")
                .doesNotContain("category=desserts");
        assertThat(nav.split("aria-current=", -1)).as("one chosen chip").hasSize(2);
    }

    @Test
    @DisplayName("A chosen chip has aria-current=\"page\"; the chip links stay / and /?category=...")
    void chosenChip() throws Exception {
        String nav = between(page("/?category=mains", new MockHttpSession()), "class=\"category-nav\"", "</nav>");

        assertThat(nav).contains("<a class=\"chip\" href=\"/\" data-category=\"\">All</a>")
                .contains("<a class=\"chip\" href=\"/?category=mains\" data-category=\"mains\" aria-current=\"page\">Mains</a>")
                .contains("<a class=\"chip\" href=\"/?category=drinks\" data-category=\"drinks\">Drinks</a>");
        assertThat(nav.split("aria-current=", -1)).as("one chosen chip").hasSize(2);
    }

    @Test
    @DisplayName("The menu has no #anchor links except \"Skip to content\" (UI-9)")
    void noAnchorLinks() {
        assertThat(menuHtml.replace("<a class=\"skip-link\" href=\"#main\">", "")).doesNotContain("href=\"#");
    }

    @Test
    @DisplayName("Every dish card shows its own photo with the dish name as alt text (UI-6, UI-11)")
    void dishPictures() {
        assertThat(menuHtml).containsPattern("src=\"/images/dishes/koshari.jpg\"\\s+alt=\"Koshari\"")
                .containsPattern("src=\"/images/dishes/hawawshi.jpg\"\\s+alt=\"Hawawshi\"")
                .containsPattern("src=\"/images/dishes/karkadeh.jpg\"\\s+alt=\"Karkadeh\"");
    }

    @Test
    @DisplayName("Each card's bottom row has the price and its portion on the left and a pill \"+ Add\" on the right (UI-6)")
    void priceRowWithPortionAndAdd() throws IOException {
        String card = between(menuHtml, "<li id=\"dish-" + koshari.getId() + "\"", "</li>");
        String footer = between(card, "<div class=\"dish-card__footer\">", "</form>");

        assertThat(footer).contains("<p class=\"price\">65.00 AED</p>", "<p class=\"portion\">per plate</p>", ">Add<");
        assertThat(footer.indexOf("class=\"price\"")).isLessThan(footer.indexOf("class=\"portion\""));
        assertThat(footer.indexOf("class=\"portion\"")).isLessThan(footer.indexOf("<form"));
        String css = resource("static/css/site.css");
        assertThat(css).containsPattern("\\.dish-card__footer \\{[^}]*justify-content: space-between;")
                .doesNotContainPattern("\\.add-form \\{[^}]*flex-basis: 100%;");
    }

    @Test
    @DisplayName("Card photos are square and zoom in slightly (scale 1.04) on hover (UI-6)")
    void squarePhotoWithZoom() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(css).containsPattern("\\.dish-card__media \\{[^}]*aspect-ratio: 1;")
                .contains("--fb-zoom: 1.04;");
        assertThat(menuHtml).containsPattern("alt=\"Koshari\" width=\"800\" height=\"800\"");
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
    @DisplayName("The menu loads menu.js, which filters on a chip click, marks the chosen chip and never scrolls (UI-5, UI-9)")
    void menuScriptMarksTheChosenChip() throws IOException {
        String js = resource("static/js/menu.js");

        assertThat(menuHtml).contains("<script src=\"/js/menu.js\" defer></script>");
        assertThat(cartHtml).doesNotContain("/js/menu.js");
        assertThat(js).contains("'aria-current', 'page'", "a.chip")
                .doesNotContain("IntersectionObserver")
                .doesNotContain("scrollTo").doesNotContain("scrollIntoView").doesNotContain("scrollBy")
                .doesNotContain("scrollTop").doesNotContain("scrollLeft").doesNotContain("location.hash");
        assertThat(resource("static/css/site.css")).containsPattern("\\.chip\\[aria-current=\"page\"\\] \\{[^}]*background: var\\(--fb-primary\\);");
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
                "/images/placeholders/error-plate.svg", "/images/icons/delivery.svg", "/images/icons/payment.svg",
                "/images/icons/fresh.svg")) {
            mockMvc.perform(get(path)).andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("Checkout and order pages have no inline styles, load checkout.js from this site, and the stylesheet styles their parts")
    void checkoutPages() throws Exception {
        MenuItem dish = repository.findAll().get(0);
        CheckoutPages pages = CheckoutPages.load(mockMvc, dish, accounts);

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

    private static String between(String html, String start, String end) {
        int from = html.indexOf(start);
        assertThat(from).as("%s is on the page", start).isNotNegative();
        return html.substring(from, html.indexOf(end, from) + end.length());
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
