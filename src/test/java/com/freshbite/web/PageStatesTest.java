package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

/**
 * Every state of the menu is styled (empty, sold out, pressed, disabled), and nothing moves by
 * itself (UI-7 to UI-10). The rules and messages themselves are tested in MenuPageTest; this class
 * checks where and how they show. The browser check at 375 px and 1280 px (UI-12) measures the same
 * things on screen.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Page states and nothing moving by itself (UI-7 to UI-10)")
class PageStatesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository repository;

    private MenuItem koshari;
    private MenuItem hawawshi;

    @BeforeEach
    void dishes() {
        repository.deleteAll();
        koshari = repository.save(new MenuItem("Koshari", "Fake description", Category.MAINS,
                new BigDecimal("65.00"), 30, true));
        hawawshi = repository.save(new MenuItem("Hawawshi", "Fake description", Category.SANDWICHES,
                new BigDecimal("35.00"), 0, true));
    }

    @Test
    @DisplayName("A sold-out card has a quiet 'Sold out' bar, so it lines up with the other cards (UI-6)")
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
    @DisplayName("The stylesheet styles every state: pressed and disabled links and buttons")
    void stylesheetHasEveryState() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(rule(css, "a:active")).contains("color: var(--fb-primary-dark);");
        assertThat(rule(css, "a[aria-disabled=\"true\"]")).contains("pointer-events: none;");
        assertThat(css).contains(".btn[aria-disabled=\"true\"] {");
    }

    @Test
    @DisplayName("Cards are laid out so a longer card never moves the card beside it (UI-9)")
    void layoutKeepsControlsInPlace() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(rule(css, ".dish-grid")).contains("align-items: start;");
        assertThat(rule(css, ".dish-card__description")).contains("min-height: 2lh;");
    }

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path))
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
