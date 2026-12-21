package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.common.UserMessages;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Menu page (F1)")
class MenuPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository repository;

    @BeforeEach
    void startWithNoDishes() {
        repository.deleteAll();
    }

    @Test
    @DisplayName("Anyone can open the menu without logging in")
    void menuIsPublic() throws Exception {
        save("Koshari", Category.MAINS, "65.00", 30, true);

        mockMvc.perform(get("/")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Koshari is shown under Mains with its description and the price 65.00 AED")
    void kosharyUnderMainsWithPrice() throws Exception {
        MenuItem koshari = save("Koshari", Category.MAINS, "65.00", 30, true);
        save("Basbousa", Category.DESSERTS, "30.00", 20, true);

        String html = menuPage();
        String dish = dishElement(html, koshari.getId());

        assertThat(html.indexOf("<h2>Mains</h2>")).isNotNegative()
                .isLessThan(html.indexOf("id=\"dish-" + koshari.getId() + "\""));
        assertThat(html.indexOf("id=\"dish-" + koshari.getId() + "\""))
                .isLessThan(html.indexOf("<h2>Desserts</h2>"));
        assertThat(dish).contains("Koshari", "Fake description of Koshari", "65.00 AED");
        assertThat(dish).doesNotContain(UserMessages.SOLD_OUT);
    }

    @Test
    @DisplayName("Hawawshi with stock 0 shows exactly 'Sold out'")
    void soldOutDish() throws Exception {
        MenuItem hawawshi = save("Hawawshi", Category.SANDWICHES, "35.00", 0, true);

        String dish = dishElement(menuPage(), hawawshi.getId());

        assertThat(dish).contains("Hawawshi", ">" + UserMessages.SOLD_OUT + "<");
    }

    @Test
    @DisplayName("A hidden dish does not appear anywhere on the menu")
    void hiddenDishIsAbsent() throws Exception {
        save("Koshari", Category.MAINS, "65.00", 30, true);
        MenuItem fatta = save("Fatta", Category.MAINS, "70.00", 8, false);

        String html = menuPage();

        assertThat(html).doesNotContain("Fatta").doesNotContain("dish-" + fatta.getId() + "\"");
    }

    @Test
    @DisplayName("With no visible dish, the page says exactly 'Our menu is being updated. Please check back soon.'")
    void emptyMenuMessage() throws Exception {
        save("Fatta", Category.MAINS, "70.00", 8, false);

        String html = menuPage();

        assertThat(html).contains(">" + UserMessages.MENU_EMPTY + "<");
        assertThat(html).doesNotContain("<h2>");
    }

    @Test
    @DisplayName("The empty-menu message is not shown when dishes are visible")
    void noEmptyMessageWithDishes() throws Exception {
        save("Koshari", Category.MAINS, "65.00", 30, true);

        assertThat(menuPage()).doesNotContain(UserMessages.MENU_EMPTY);
    }

    @Test
    @DisplayName("A price changed by staff is shown the next time the menu is opened")
    void priceChangeIsShown() throws Exception {
        MenuItem koshari = save("Koshari", Category.MAINS, "65.00", 30, true);
        assertThat(dishElement(menuPage(), koshari.getId())).contains("65.00 AED");

        koshari.setPrice(new BigDecimal("70.00"));
        repository.save(koshari);

        assertThat(dishElement(menuPage(), koshari.getId())).contains("70.00 AED").doesNotContain("65.00 AED");
    }

    @Test
    @DisplayName("Each dish is in its own element with id dish-{id}")
    void eachDishHasAnId() throws Exception {
        MenuItem koshari = save("Koshari", Category.MAINS, "65.00", 30, true);
        MenuItem basbousa = save("Basbousa", Category.DESSERTS, "30.00", 20, true);

        String html = menuPage();

        assertThat(html).contains("id=\"dish-" + koshari.getId() + "\"", "id=\"dish-" + basbousa.getId() + "\"");
    }

    @Nested
    @DisplayName("Categories, each with its own heading and grid (UI-5, change C-3)")
    class Categories {

        @Test
        @DisplayName("With \"All\", the headings are Mains, Sandwiches, Desserts, Drinks in that order, each followed by its own grid")
        void headingsInOrderEachWithAGrid() throws Exception {
            save("Karkadeh", Category.DRINKS, "12.00", 50, true);
            save("Basbousa", Category.DESSERTS, "30.00", 20, true);
            save("Taameya Sandwich", Category.SANDWICHES, "15.00", 40, true);
            save("Koshari", Category.MAINS, "65.00", 30, true);

            String html = menuPage();

            int previous = -1;
            for (String name : List.of("Mains", "Sandwiches", "Desserts", "Drinks")) {
                int heading = html.indexOf("<h2>" + name + "</h2>");
                assertThat(heading).as(name).isGreaterThan(previous);
                int grid = html.indexOf("<ul class=\"dish-grid\">", heading);
                int nextHeading = html.indexOf("<h2>", heading + 1);
                assertThat(grid).as("%s has its own grid", name).isGreaterThan(heading);
                if (nextHeading >= 0) {
                    assertThat(grid).as("%s grid comes before the next heading", name).isLessThan(nextHeading);
                }
                previous = heading;
            }
        }

        @Test
        @DisplayName("/?category=desserts shows only the Desserts section and counts only its dishes")
        void oneCategory() throws Exception {
            save("Koshari", Category.MAINS, "65.00", 30, true);
            save("Basbousa", Category.DESSERTS, "30.00", 20, true);
            save("Om Ali", Category.DESSERTS, "35.00", 5, true);

            String html = menuPage("/?category=desserts");

            assertThat(openTag(html, "id=\"cat-desserts\"")).doesNotContain("hidden");
            assertThat(openTag(html, "id=\"cat-mains\"")).contains("hidden");
            assertThat(openTag(html, "data-menu-count") + html.substring(html.indexOf("data-menu-count")))
                    .containsPattern("data-menu-count[^>]*>2 dishes<");
        }

        @Test
        @DisplayName("/?category=desserts hides the cards of other categories and marks the Desserts chip as current")
        void oneCategoryCardsAndChip() throws Exception {
            MenuItem omAli = save("Om Ali", Category.DESSERTS, "35.00", 5, true);
            MenuItem basbousa = save("Basbousa", Category.DESSERTS, "30.00", 20, true);
            MenuItem koshari = save("Koshari", Category.MAINS, "65.00", 30, true);

            String html = menuPage("/?category=desserts");

            assertThat(openTag(html, "id=\"dish-" + omAli.getId() + "\"")).doesNotContain("hidden");
            assertThat(openTag(html, "id=\"dish-" + basbousa.getId() + "\"")).doesNotContain("hidden");
            assertThat(openTag(html, "id=\"dish-" + koshari.getId() + "\"")).contains("hidden");
            assertThat(openTag(html, "data-category=\"desserts\" aria-current")).contains("aria-current=\"page\"");
            assertThat(openTag(html, "data-category=\"\"")).doesNotContain("aria-current");
        }

        @Test
        @DisplayName("A category with no visible dish (/?category=drinks) shows every dish under \"All\"")
        void categoryWithoutDishesShowsAll() throws Exception {
            save("Koshari", Category.MAINS, "65.00", 30, true);
            save("Mango Juice", Category.DRINKS, "15.00", 10, false);

            String html = menuPage("/?category=drinks");

            assertThat(openTag(html, "id=\"cat-mains\"")).doesNotContain("hidden");
            assertThat(html).doesNotContain("id=\"cat-drinks\"");
            assertThat(openTag(html, "data-category=\"\"")).contains("aria-current=\"page\"");
            assertThat(html).containsPattern("data-menu-count[^>]*>1 dish<");
        }

        @Test
        @DisplayName("There is no text search on the menu (F1 \"Not included\"): no search box and no q field")
        void noTextSearch() throws Exception {
            save("Koshari", Category.MAINS, "65.00", 30, true);

            String html = menuPage();

            assertThat(html).doesNotContain("role=\"search\"", "type=\"search\"", "name=\"q\"", "data-search");
        }

        @Test
        @DisplayName("Every card shows its portion: \"per plate\" by default, \"per glass\" for a drink sold by the glass")
        void portionOnEveryCard() throws Exception {
            MenuItem koshari = save("Koshari", Category.MAINS, "65.00", 30, true);
            MenuItem karkadeh = repository.save(new MenuItem("Karkadeh", "Fake description of Karkadeh",
                    Category.DRINKS, new BigDecimal("12.00"), 50, true, Portion.GLASS));

            String html = menuPage();

            assertThat(dishElement(html, koshari.getId())).contains("<p class=\"portion\">per plate</p>");
            assertThat(dishElement(html, karkadeh.getId())).contains("<p class=\"portion\">per glass</p>");
        }

        @Test
        @DisplayName("There is one dish count, next to \"Our menu\", and none under each category heading (FR-007)")
        void oneTotalCount() throws Exception {
            save("Koshari", Category.MAINS, "65.00", 30, true);
            save("Basbousa", Category.DESSERTS, "30.00", 20, true);

            String html = menuPage();

            assertThat(html).doesNotContain("menu-section__count");
            assertThat(html.split("data-menu-count", -1)).hasSize(2);
            assertThat(html.indexOf("data-menu-count")).isGreaterThan(html.indexOf(">Our menu</h2>"));
            assertThat(html).containsPattern("data-menu-count[^>]*>2 dishes<");
        }

        @Test
        @DisplayName("An empty menu shows no \"Our menu\" heading, no chips and no count")
        void emptyMenuHasNoMenuHead() throws Exception {
            save("Fatta", Category.MAINS, "70.00", 8, false);

            String html = menuPage();

            assertThat(html).doesNotContain(">Our menu</h2>", "data-menu-count", "category-nav");
        }
    }

    private String menuPage(String path) throws Exception {
        return mockMvc.perform(get(java.net.URI.create(path)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    /** The opening tag that holds this attribute text. */
    private static String openTag(String html, String marker) {
        int at = html.indexOf(marker);
        assertThat(at).as("%s is on the page", marker).isNotNegative();
        return html.substring(html.lastIndexOf('<', at), html.indexOf('>', at) + 1);
    }

    private String menuPage() throws Exception {
        return mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** The HTML of one dish: from its id="dish-{id}" element up to the end of that list item. */
    static String dishElement(String html, long id) {
        int start = html.indexOf("id=\"dish-" + id + "\"");
        assertThat(start).as("dish-%d is on the page", id).isNotNegative();
        int end = html.indexOf("</li>", start);
        return html.substring(start, end);
    }

    private MenuItem save(String name, Category category, String price, int stock, boolean active) {
        return repository.save(new MenuItem(name, "Fake description of " + name, category,
                new BigDecimal(price), stock, active));
    }
}
