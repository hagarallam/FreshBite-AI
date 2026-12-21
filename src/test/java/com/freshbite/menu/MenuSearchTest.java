package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.HtmlUtils;

import com.freshbite.common.UserMessages;

/**
 * The menu page with search and category (contracts/ui-routes.md "GET /", F1). The server filters the
 * dishes too, so everything here also works with JavaScript off.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Menu search on the page (F1)")
class MenuSearchTest {

    private static final Pattern HIDDEN = Pattern.compile("\\shidden(=\"hidden\")?[\\s>]");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository repository;

    private MenuItem koshari;
    private MenuItem basbousa;
    private MenuItem omAli;
    private MenuItem karkadeh;
    private MenuItem hawawshi;
    private MenuItem fatta;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        koshari = save("Koshari", "Rice, lentils and pasta with tomato sauce", Category.MAINS, 30, true);
        basbousa = save("Basbousa", "Semolina cake with syrup", Category.DESSERTS, 20, true);
        omAli = save("Om Ali", "Warm pastry pudding with nuts", Category.DESSERTS, 5, true);
        karkadeh = save("Karkadeh", "Cold hibiscus juice", Category.DRINKS, 50, true);
        hawawshi = save("Hawawshi", "Spiced minced meat in baked bread", Category.SANDWICHES, 0, true);
        fatta = save("Fatta", "Rice, bread and meat with garlic", Category.MAINS, 8, false);
    }

    @Nested
    @DisplayName("The search form")
    class SearchForm {

        @Test
        @DisplayName("Has role search, the label \"Search dishes\", the hint, at most 100 characters and a Search button")
        void formParts() throws Exception {
            String html = page(get("/"));

            String form = between(html, "data-menu-search", "</form>");
            assertThat(openTag(html, "data-menu-search"))
                    .contains("role=\"search\"", "method=\"get\"", "action=\"/\"");
            assertThat(form)
                    .contains("<label", "for=\"menu-search\"", ">Search dishes</label>")
                    .contains("id=\"menu-search\"", "name=\"q\"", "maxlength=\"100\"")
                    .contains("placeholder=\"Search koshari, basbousa, karkadeh…\"")
                    .containsPattern("<button type=\"submit\"[^>]*>\\s*Search\\s*</button>");
        }

        @Test
        @DisplayName("The typed text is shown again in the box")
        void typedTextKept() throws Exception {
            String html = page(get("/").param("q", "kosh"));

            assertThat(openTag(html, "id=\"menu-search\"")).contains("value=\"kosh\"");
        }

        @Test
        @DisplayName("A chosen category is sent again with the next search; none is sent for \"All\"")
        void categoryKeptInForm() throws Exception {
            String withCategory = between(page(get("/").param("category", "desserts")), "data-menu-search", "</form>");
            String all = between(page(get("/")), "data-menu-search", "</form>");

            assertThat(withCategory).containsPattern("<input type=\"hidden\" name=\"category\" value=\"desserts\"");
            assertThat(all).doesNotContain("name=\"category\"");
        }
    }

    @Nested
    @DisplayName("Results")
    class Results {

        @Test
        @DisplayName("/?q=kosh shows \"1 dish\": Koshari is shown and every other card is hidden")
        void koshFindsKoshari() throws Exception {
            String html = page(get("/").param("q", "kosh"));

            assertThat(countText(html)).isEqualTo("1 dish");
            assertThat(isHidden(html, koshari)).isFalse();
            assertThat(isHidden(html, basbousa)).isTrue();
            assertThat(isHidden(html, omAli)).isTrue();
            assertThat(isHidden(html, karkadeh)).isTrue();
            assertThat(isHidden(html, hawawshi)).isTrue();
            assertThat(isHidden(openTag(html, "id=\"cat-mains\""))).isFalse();
            assertThat(isHidden(openTag(html, "id=\"cat-desserts\""))).isTrue();
            assertThat(isHidden(openTag(html, "data-no-match"))).isTrue();
        }

        @Test
        @DisplayName("Without a search the count is every visible dish, \"5 dishes\", and nothing is hidden")
        void noSearchShowsAll() throws Exception {
            String html = page(get("/"));

            assertThat(countText(html)).isEqualTo("5 dishes");
            for (MenuItem dish : new MenuItem[] {koshari, basbousa, omAli, karkadeh, hawawshi}) {
                assertThat(isHidden(html, dish)).as(dish.getName()).isFalse();
            }
            assertThat(html).doesNotContain("id=\"dish-" + fatta.getId() + "\"");
        }

        @Test
        @DisplayName("The count is a polite live region, so screen readers hear the new number")
        void countIsLiveRegion() throws Exception {
            assertThat(openTag(page(get("/")), "data-menu-count")).contains("aria-live=\"polite\"");
        }

        @Test
        @DisplayName("A word from the description finds the dish: \"juice\" shows only Karkadeh, with its section")
        void descriptionWord() throws Exception {
            String html = page(get("/").param("q", "juice"));

            assertThat(countText(html)).isEqualTo("1 dish");
            assertThat(isHidden(html, karkadeh)).isFalse();
            assertThat(isHidden(openTag(html, "id=\"cat-drinks\""))).isFalse();
            assertThat(isHidden(openTag(html, "id=\"cat-mains\""))).isTrue();
        }

        @Test
        @DisplayName("Search and category together: Desserts + \"om\" shows only Om Ali")
        void searchAndCategory() throws Exception {
            String html = page(get("/").param("q", "om").param("category", "desserts"));

            assertThat(countText(html)).isEqualTo("1 dish");
            assertThat(isHidden(html, omAli)).isFalse();
            assertThat(isHidden(html, basbousa)).isTrue();
        }

        @Test
        @DisplayName("A sold-out dish found by search still shows \"Sold out\" and has no Add button")
        void soldOutInResults() throws Exception {
            String html = page(get("/").param("q", "hawawshi"));

            assertThat(isHidden(html, hawawshi)).isFalse();
            assertThat(MenuPageTest.dishElement(html, hawawshi.getId()))
                    .contains(UserMessages.SOLD_OUT).doesNotContain("/cart/add");
        }

        @Test
        @DisplayName("A hidden dish is never found: \"fatta\" gives no match")
        void hiddenDishNotFound() throws Exception {
            String html = page(get("/").param("q", "fatta"));

            assertThat(html).doesNotContain("id=\"dish-" + fatta.getId() + "\"");
            assertThat(HtmlUtils.htmlUnescape(html)).contains(UserMessages.noDishMatch("fatta"));
        }
    }

    @Nested
    @DisplayName("When it goes wrong")
    class WhenItGoesWrong {

        @Test
        @DisplayName("/?q=pizza shows exactly No dishes match \"pizza\". and a \"Clear search\" link to /")
        void noMatch() throws Exception {
            String html = page(get("/").param("q", "pizza"));

            String block = between(html, "data-no-match", "</div>");
            assertThat(isHidden(openTag(html, "data-no-match"))).isFalse();
            assertThat(HtmlUtils.htmlUnescape(block)).contains("No dishes match \"pizza\".")
                    .contains(UserMessages.noDishMatch("pizza"));
            assertThat(block).containsPattern("<a [^>]*href=\"/\"[^>]*>Clear search</a>");
            assertThat(countText(html)).isEqualTo("0 dishes");
        }

        @Test
        @DisplayName("The no-match text uses the trimmed search text")
        void noMatchTrimmed() throws Exception {
            String html = page(get("/").param("q", "   pizza  "));

            assertThat(HtmlUtils.htmlUnescape(between(html, "data-no-match", "</div>")))
                    .contains("No dishes match \"pizza\".");
        }

        @Test
        @DisplayName("101 characters show \"Use up to 100 characters.\" and every dish")
        void tooLong() throws Exception {
            String text = "k".repeat(101);

            String html = page(get("/").param("q", text));

            String message = openTag(html, "data-search-error");
            assertThat(isHidden(message)).isFalse();
            assertThat(between(html, "data-search-error", "</p>")).contains(UserMessages.SEARCH_TOO_LONG);
            assertThat(countText(html)).isEqualTo("5 dishes");
            assertThat(isHidden(html, basbousa)).isFalse();
            assertThat(isHidden(openTag(html, "data-no-match"))).isTrue();
            assertThat(openTag(html, "id=\"menu-search\"")).contains("value=\"" + text + "\"");
        }

        @Test
        @DisplayName("Exactly 100 characters give no message")
        void hundredIsFine() throws Exception {
            String html = page(get("/").param("q", "k".repeat(100)));

            assertThat(isHidden(openTag(html, "data-search-error"))).isTrue();
        }

        @Test
        @DisplayName("The message is in the page but hidden when the text is fine, and the box points to it")
        void messageWaitsHidden() throws Exception {
            String html = page(get("/").param("q", "kosh"));

            assertThat(isHidden(openTag(html, "data-search-error"))).isTrue();
            assertThat(openTag(html, "data-search-error")).contains("id=\"search-error\"");
            assertThat(openTag(html, "id=\"menu-search\"")).contains("aria-describedby=\"search-error\"");
        }

        @Test
        @DisplayName("/?q=%3Cscript%3E is shown as plain text, with no error")
        void scriptIsEscaped() throws Exception {
            String html = page(get(URI.create("/?q=%3Cscript%3Ealert(1)%3C/script%3E")));

            assertThat(html).doesNotContain("<script>alert(1)</script>")
                    .contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        }

        @Test
        @DisplayName("/?category=PIZZA shows every dish (\"All\"), with no message")
        void unknownCategory() throws Exception {
            String html = page(get("/").param("category", "PIZZA"));

            assertThat(countText(html)).isEqualTo("5 dishes");
            assertThat(isHidden(openTag(html, "data-search-error"))).isTrue();
            assertThat(isHidden(openTag(html, "data-no-match"))).isTrue();
            assertThat(between(html, "data-menu-search", "</form>")).doesNotContain("name=\"category\"");
        }

        @Test
        @DisplayName("% and _ are plain text, not wildcards")
        void wildcardsArePlain() throws Exception {
            assertThat(countText(page(get("/").param("q", "%")))).isEqualTo("0 dishes");
            assertThat(countText(page(get("/").param("q", "_")))).isEqualTo("0 dishes");
        }

        @Test
        @DisplayName("With no visible dish, only \"Our menu is being updated…\" is shown, never the no-match text")
        void emptyWins() throws Exception {
            repository.deleteAll();
            save("Fatta", "Rice, bread and meat", Category.MAINS, 8, false);

            String html = page(get("/").param("q", "pizza"));

            assertThat(html).contains(UserMessages.MENU_EMPTY)
                    .doesNotContain("data-no-match").doesNotContain("No dishes match");
        }
    }

    @Nested
    @DisplayName("Add keeps the search (JavaScript off)")
    class AddKeepsTheView {

        @Test
        @DisplayName("Each Add form carries the checked search text and category")
        void hiddenFields() throws Exception {
            String html = page(get("/").param("q", "  kosh ").param("category", "mains"));

            assertThat(MenuPageTest.dishElement(html, koshari.getId()))
                    .contains("<input type=\"hidden\" name=\"q\" value=\"kosh\">")
                    .contains("<input type=\"hidden\" name=\"category\" value=\"mains\">");
        }

        @Test
        @DisplayName("Without a search the hidden fields are empty")
        void hiddenFieldsEmpty() throws Exception {
            String html = page(get("/"));

            assertThat(MenuPageTest.dishElement(html, koshari.getId()))
                    .contains("<input type=\"hidden\" name=\"q\" value=\"\">")
                    .contains("<input type=\"hidden\" name=\"category\" value=\"\">");
        }

        @Test
        @DisplayName("Over-long text and an unknown category are never written into the Add forms")
        void refusedValuesNotCarried() throws Exception {
            String html = page(get("/").param("q", "x".repeat(101)).param("category", "PIZZA"));

            assertThat(MenuPageTest.dishElement(html, koshari.getId()))
                    .contains("<input type=\"hidden\" name=\"q\" value=\"\">")
                    .contains("<input type=\"hidden\" name=\"category\" value=\"\">");
        }

        @Test
        @DisplayName("Each card tells the page script its category and its search text")
        void cardData() throws Exception {
            String tag = openTag(page(get("/")), "id=\"dish-" + koshari.getId() + "\"");

            assertThat(tag).contains("data-category=\"mains\"",
                    "data-search=\"koshari rice, lentils and pasta with tomato sauce\"");
        }
    }

    private String page(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String countText(String html) {
        String tag = openTag(html, "data-menu-count");
        int start = html.indexOf(tag) + tag.length();
        return html.substring(start, html.indexOf('<', start)).strip();
    }

    private static boolean isHidden(String html, MenuItem dish) {
        return isHidden(openTag(html, "id=\"dish-" + dish.getId() + "\""));
    }

    private static boolean isHidden(String openTag) {
        return HIDDEN.matcher(openTag).find();
    }

    /** The whole opening tag that holds this attribute text. */
    private static String openTag(String html, String marker) {
        int at = html.indexOf(marker);
        assertThat(at).as("%s is on the page", marker).isNotNegative();
        int start = html.lastIndexOf('<', at);
        return html.substring(start, html.indexOf('>', at) + 1);
    }

    private static String between(String html, String marker, String end) {
        int at = html.indexOf(marker);
        assertThat(at).as("%s is on the page", marker).isNotNegative();
        return html.substring(at, html.indexOf(end, at) + end.length());
    }

    private MenuItem save(String name, String description, Category category, int stock, boolean active) {
        return repository.save(new MenuItem(name, description, category, new BigDecimal("30.00"), stock, active));
    }
}
