package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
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

import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

/**
 * USE-1 and USE-3 checks that can be read from the HTML and CSS. How the pages really look in a
 * browser at 375 px is checked by hand (quickstart step 3; plan.md Complexity Tracking). The error
 * pages' viewport check is in ErrorPageTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Phone and keyboard use (USE-1, USE-3)")
class AccessibilityMarkupTest {

    @Autowired
    private CustomerAccountRepository accounts;

    private static final Pattern INPUT = Pattern.compile("<input\\b[^>]*>");
    private static final Pattern BUTTON = Pattern.compile("<button\\b[^>]*>");
    private static final Pattern ID = Pattern.compile("\\bid=\"([^\"]+)\"");
    private static final Pattern CSS_RULE = Pattern.compile("([^{}]+)\\{([^}]*)}");
    private static final Pattern TOKEN = Pattern.compile("(--fb-[a-z0-9-]+)\\s*:\\s*([^;]+);");
    private static final Pattern TOKEN_USE = Pattern.compile("var\\((--fb-[a-z0-9-]+)\\)");
    private static final Pattern MIN_HEIGHT = Pattern.compile("min-height\\s*:\\s*(\\d+(?:\\.\\d+)?)px");
    private static final Pattern WIDTH =
            Pattern.compile("(?<![a-z-])(min-width|width)\\s*:\\s*(\\d+(?:\\.\\d+)?)(px|rem|em)");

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
        MenuItem basbousa = repository.save(new MenuItem("Basbousa", "Fake description", Category.DESSERTS,
                new BigDecimal("30.00"), 20, true));
        repository.save(new MenuItem("Hawawshi", "Fake description", Category.SANDWICHES,
                new BigDecimal("35.00"), 0, true));

        MockHttpSession session = new MockHttpSession();
        for (MenuItem dish : List.of(koshari, basbousa)) {
            mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", dish.getId().toString()))
                    .andExpect(status().isSeeOther());
        }
        menuHtml = page("/", session);
        cartHtml = page("/cart", session);
    }

    @Test
    @DisplayName("The menu and the cart fit the phone screen width and are in English")
    void viewportAndLanguage() {
        for (String html : List.of(menuHtml, cartHtml)) {
            assertThat(html).contains("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                    .contains("<html lang=\"en\">");
        }
    }

    @Test
    @DisplayName("Every quantity box on the cart page has a visible label")
    void everyInputHasALabel() {
        List<String> visibleInputs = visibleInputs(cartHtml);
        assertThat(visibleInputs).as("the cart page has quantity boxes").hasSize(2);

        for (String input : visibleInputs) {
            Matcher id = ID.matcher(input);
            assertThat(id.find()).as("input has an id: %s", input).isTrue();
            assertThat(cartHtml).as("label for %s", id.group(1)).contains("<label for=\"" + id.group(1) + "\">");
        }
        // F1: the menu's only visible input is the search box, with its "Search dishes" label.
        assertThat(visibleInputs(menuHtml)).as("the menu's only visible input is the search box")
                .singleElement().asString().contains("id=\"menu-search\"");
        assertThat(menuHtml).containsPattern("<label [^>]*for=\"menu-search\"[^>]*>Search dishes</label>");
    }

    @Test
    @DisplayName("Every button says what it does for screen readers, e.g. 'Add Koshari'")
    void everyButtonHasAnAccessibleName() {
        assertThat(menuHtml).contains("aria-label=\"Add Koshari\"", "aria-label=\"Add Basbousa\"");
        assertThat(cartHtml).contains("aria-label=\"Remove Koshari\"", "aria-label=\"Update quantity of Koshari\"");
        for (String html : List.of(menuHtml, cartHtml)) {
            Matcher button = BUTTON.matcher(html);
            int count = 0;
            while (button.find()) {
                count++;
                assertThat(button.group()).contains("aria-label=\"");
            }
            assertThat(count).isPositive();
        }
    }

    @Test
    @DisplayName("Chips are real links named by their text, and every Add is a real button named \"Add [dish]\" (UI-5, USE-3)")
    void chipsAndAddButtonsHaveNames() {
        int start = menuHtml.indexOf("class=\"category-nav\"");
        String nav = menuHtml.substring(start, menuHtml.indexOf("</nav>", start));
        Matcher chip = Pattern.compile("<a class=\"chip\" href=\"[^\"#]+\"[^>]*>([^<]+)</a>").matcher(nav);
        List<String> names = new ArrayList<>();
        while (chip.find()) {
            names.add(chip.group(1).strip());
        }
        assertThat(names).containsExactly("All", "Mains", "Sandwiches", "Desserts");
        assertThat(menuHtml).containsPattern("<button type=\"submit\" class=\"btn btn--primary btn--add\"\\s+aria-label=\"Add Koshari\">");
    }

    @Test
    @DisplayName("The dish card's − and + are named \"Decrease/Increase quantity of Koshari\", the signs are hidden from screen readers and the count reads \"Koshari in cart: 1\" (007)")
    void cardStepperNames() {
        assertThat(menuHtml).contains("aria-label=\"Decrease quantity of Koshari\"",
                "aria-label=\"Increase quantity of Koshari\"",
                "<span class=\"visually-hidden\">Koshari in cart: </span>")
                .containsPattern("<span\\s+aria-hidden=\"true\">−</span></button>")
                .containsPattern("<span\\s+aria-hidden=\"true\">\\+</span></button>");
    }

    @Test
    @DisplayName("Customer pages have one polite announcement region for card changes; staff pages have none (007)")
    void oneAnnouncementRegion() throws Exception {
        Matcher region = Pattern.compile("<p class=\"visually-hidden\" aria-live=\"polite\" data-cart-announce></p>")
                .matcher(menuHtml);
        int count = 0;
        while (region.find()) {
            count++;
        }
        assertThat(count).isEqualTo(1);
        assertThat(menuHtml.split("data-cart-announce", -1)).hasSize(2);

        String staff = mockMvc.perform(get("/admin/orders").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(staff).doesNotContain("data-cart-announce");
    }

    @Test
    @DisplayName("The reassurance strip's icons are decoration, hidden from screen readers")
    void stripIconsAreHidden() {
        String strip = menuHtml.substring(menuHtml.indexOf("<ul class=\"strip\""));
        strip = strip.substring(0, strip.indexOf("</ul>"));
        Matcher icon = Pattern.compile("<span class=\"strip__icon\"[^>]*>").matcher(strip);
        int count = 0;
        while (icon.find()) {
            count++;
            assertThat(icon.group()).contains("aria-hidden=\"true\"");
        }
        assertThat(count).isEqualTo(3);
        assertThat(strip).doesNotContainPattern("<img(?![^>]*alt=\"\")[^>]*>");
    }

    @Test
    @DisplayName("Card photos keep the dish name as alt text; photos after the first row load lazily (UI-11)")
    void photosAltAndLazy() throws Exception {
        for (int i = 1; i <= 5; i++) {
            repository.save(new MenuItem("Mains Dish " + i, "Fake description", Category.MAINS,
                    new BigDecimal("40.00"), 10, true));
        }
        String html = page("/", new MockHttpSession());

        Matcher photo = Pattern.compile("<img src=\"[^\"]+\"\\s+alt=\"([^\"]*)\"[^>]*class=\"dish-card__photo\"[^>]*>")
                .matcher(html);
        List<String> loading = new ArrayList<>();
        while (photo.find()) {
            assertThat(photo.group(1)).as("alt text").isNotBlank();
            loading.add(photo.group().contains("loading=\"lazy\"") ? "lazy" : "eager");
        }
        assertThat(loading).hasSize(8);
        assertThat(loading.subList(0, 4)).containsOnly("eager");
        assertThat(loading.subList(4, 8)).containsOnly("lazy");
    }

    @Test
    @DisplayName("Every control can be reached with the keyboard: native controls only, no tab order changes")
    void keyboardReachable() {
        for (String html : List.of(menuHtml, cartHtml)) {
            assertThat(html).doesNotContainPattern("tabindex=\"[1-9]")
                    .doesNotContain("onclick=")
                    .doesNotContain("role=\"button\"")
                    .doesNotContainPattern("<a(?![^>]*href=)[^>]*>");
        }
    }

    @Test
    @DisplayName("Buttons and header links are at least 44 px tall, and inputs at least 48 px (USE-1, UI-10)")
    void tapTargetsAtLeast44px() throws IOException {
        String css = stylesheet();

        assertThat(minHeightFor(css, "button")).isGreaterThanOrEqualTo(44);
        assertThat(minHeightFor(css, "input")).isGreaterThanOrEqualTo(48);
        assertThat(minHeightFor(css, ".site-header a")).isGreaterThanOrEqualTo(44);
    }

    @Test
    @DisplayName("Nothing in the stylesheet is fixed wider than a 375 px phone screen (screen-width conditions of media queries aside)")
    void noFixedWidthAbove375px() throws IOException {
        // "@media (min-width: 640px)" is a condition for wider screens (UI-5), not a fixed width.
        Matcher width = WIDTH.matcher(stylesheet().replaceAll("@media[^{]*\\{", "{"));
        while (width.find()) {
            double value = Double.parseDouble(width.group(2));
            double px = width.group(3).equals("px") ? value : value * 16;
            assertThat(px).as("%s in site.css", width.group()).isLessThanOrEqualTo(375);
        }
    }

    @Test
    @DisplayName("Checkout and order pages: phone width, a label for every field, the payment radios in a fieldset with a legend, phone-friendly keyboards")
    void checkoutPages() throws Exception {
        CheckoutPages pages = CheckoutPages.load(mockMvc, repository.findAll().get(0), accounts);

        for (String html : List.of(pages.emptyCheckout(), pages.checkout(), pages.checkoutWithErrors(), pages.order())) {
            assertThat(html).contains("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                    .contains("<html lang=\"en\">")
                    .doesNotContainPattern("tabindex=\"[1-9]")
                    .doesNotContain("onclick=")
                    .doesNotContainPattern("<a(?![^>]*href=)[^>]*>");
        }
        String checkout = pages.checkout();
        // Name and mobile are shown from the account, not typed (C-5): only the address is a field.
        assertThat(checkout).containsPattern("<label class=\"field__label\" for=\"address\">")
                .containsPattern("<section[^>]*aria-labelledby=\"delivering-to-title\"[^>]*>")
                .contains("<h2 id=\"delivering-to-title\" class=\"delivering-to__title\">Delivering to</h2>")
                .doesNotContain("id=\"name\"").doesNotContain("id=\"mobile\"");
        for (String input : visibleInputs(checkout)) {
            Matcher id = ID.matcher(input);
            if (id.find()) {
                assertThat(checkout).as("label for %s", id.group(1)).contains("for=\"" + id.group(1) + "\"");
            } else {
                assertThat(input).as("a radio without an id sits inside its label").contains("type=\"radio\"");
                assertThat(checkout).contains("<label class=\"pay-choice\">");
            }
        }
        assertThat(checkout).containsPattern("(?s)<fieldset class=\"pay-choices\">\\s*<legend[^>]*>Payment</legend>"
                + "(?:(?!</fieldset>).)*type=\"radio\"");
        assertThat(checkout).containsPattern("<textarea id=\"address\"[^>]*autocomplete=\"street-address\"");
    }

    @Test
    @DisplayName("Checkout fields are at least 48 px tall and the payment choices are at least 48 px tall cards (UI-10)")
    void checkoutTapTargets() throws IOException {
        String css = stylesheet();

        assertThat(minHeightFor(css, ".field textarea")).isGreaterThanOrEqualTo(48);
        assertThat(minHeightFor(css, ".field input")).isGreaterThanOrEqualTo(48);
        assertThat(minHeightFor(css, ".pay-choice")).isGreaterThanOrEqualTo(48);
        assertThat(minHeightFor(css, ".btn--place")).isGreaterThanOrEqualTo(48);
    }

    private static List<String> visibleInputs(String html) {
        List<String> inputs = new ArrayList<>();
        Matcher input = INPUT.matcher(html);
        while (input.find()) {
            if (!input.group().contains("type=\"hidden\"")) {
                inputs.add(input.group());
            }
        }
        return inputs;
    }

    /** The largest min-height (px) in any rule whose selector list includes this selector. */
    private static double minHeightFor(String css, String selector) {
        double best = 0;
        Matcher rule = CSS_RULE.matcher(css.replaceAll("/\\*.*?\\*/", ""));
        while (rule.find()) {
            boolean applies = false;
            for (String part : rule.group(1).split(",")) {
                if (part.strip().equals(selector)) {
                    applies = true;
                }
            }
            Matcher minHeight = MIN_HEIGHT.matcher(rule.group(2));
            if (applies && minHeight.find()) {
                best = Math.max(best, Double.parseDouble(minHeight.group(1)));
            }
        }
        return best;
    }

    /**
     * site.css with every {@code var(--fb-...)} replaced by the value the token has in the first
     * {@code :root} block, so sizes written as design tokens are checked just like plain values.
     */
    private static String stylesheet() throws IOException {
        String css;
        try (InputStream in = new ClassPathResource("static/css/site.css").getInputStream()) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        int rootStart = css.indexOf(":root");
        String root = css.substring(rootStart, css.indexOf('}', rootStart));
        Map<String, String> tokens = new HashMap<>();
        Matcher token = TOKEN.matcher(root);
        while (token.find()) {
            tokens.put(token.group(1), token.group(2).strip());
        }
        Matcher use = TOKEN_USE.matcher(css);
        StringBuilder resolved = new StringBuilder();
        while (use.find()) {
            use.appendReplacement(resolved, Matcher.quoteReplacement(tokens.getOrDefault(use.group(1), use.group())));
        }
        use.appendTail(resolved);
        return resolved.toString();
    }

    private String page(String path, MockHttpSession session) throws Exception {
        return mockMvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
