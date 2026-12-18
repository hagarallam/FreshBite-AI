package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
