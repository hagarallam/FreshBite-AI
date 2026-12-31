package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.menu.Portion;
import com.freshbite.order.CustomerOrderRepository;

/**
 * The add-dish rules in {@link AdminMenuService#add} (specs/008 data-model.md "MenuItem" form-field
 * rules; FR-003, FR-004, FR-019, FR-020).
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Adding a dish: every field is checked on the server, and nothing is saved until all are right (F5)")
class NewDishValidationTest {

    @Autowired
    private AdminMenuService service;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    private StaffFixtures fx;

    @BeforeEach
    void setUp() {
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
        fx.dish("Koshari", "65.00", 12);
        fx.dish("Fatta", "70.00", 4, false, Category.MAINS);
    }

    private static NewDishForm form(String name, String description, String category, String portion, String price,
            String stock, String visible) {
        return new NewDishForm(name, description, category, portion, price, stock, visible);
    }

    private static NewDishForm valid(String name) {
        return form(name, "Spiced minced meat baked in bread", "SANDWICHES", "SANDWICH", "38.50", "20", "on");
    }

    private NewDishForm refused(NewDishForm form) {
        long before = dishes.count();
        AddDishResult result = service.add(form);
        assertThat(result).isInstanceOf(AddDishResult.Invalid.class);
        assertThat(dishes.count()).as("nothing is saved").isEqualTo(before);
        return ((AddDishResult.Invalid) result).form();
    }

    private MenuItem added(NewDishForm form) {
        AddDishResult result = service.add(form);
        assertThat(result).isInstanceOf(AddDishResult.Added.class);
        return dishes.findById(((AddDishResult.Added) result).dishId()).orElseThrow();
    }

    @Test
    @DisplayName("A valid dish is saved once with its values, and its new id and name are returned")
    void validDishIsSaved() {
        AddDishResult result = service.add(valid("Hawawshi with Cheese"));

        assertThat(result).isInstanceOf(AddDishResult.Added.class);
        AddDishResult.Added added = (AddDishResult.Added) result;
        assertThat(added.name()).isEqualTo("Hawawshi with Cheese");
        MenuItem dish = dishes.findById(added.dishId()).orElseThrow();
        assertThat(dish.getName()).isEqualTo("Hawawshi with Cheese");
        assertThat(dish.getDescription()).isEqualTo("Spiced minced meat baked in bread");
        assertThat(dish.getCategory()).isEqualTo(Category.SANDWICHES);
        assertThat(dish.getPortion()).isEqualTo(Portion.SANDWICH);
        assertThat(dish.getPrice()).isEqualByComparingTo("38.50");
        assertThat(dish.getPrice().scale()).isEqualTo(2);
        assertThat(dish.getStock()).isEqualTo(20);
        assertThat(dish.isActive()).isTrue();
        assertThat(dishes.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("Spaces before and after the name and description are removed before checking and saving")
    void spacesAreRemoved() {
        MenuItem dish = added(form("  Om Ali  ", "  Warm pastry pudding  ", "DESSERTS", "BOWL", " 35 ", " 8 ", "on"));

        assertThat(dish.getName()).isEqualTo("Om Ali");
        assertThat(dish.getDescription()).isEqualTo("Warm pastry pudding");
        assertThat(dish.getPrice()).isEqualByComparingTo("35.00");
        assertThat(dish.getStock()).isEqualTo(8);
    }

    @ParameterizedTest(name = "name of {0} characters is refused")
    @ValueSource(ints = {0, 1, 81})
    @DisplayName("A dish name that is empty, 1 character or longer than 80 gets \"Enter a dish name (2 to 80 characters).\"")
    void nameLengthRefused(int length) {
        NewDishForm form = refused(valid("x".repeat(length)));

        assertThat(form.error("name")).isEqualTo(UserMessages.DISH_NAME_INVALID);
    }

    @Test
    @DisplayName("A name of only spaces counts as empty")
    void nameOnlySpaces() {
        assertThat(refused(valid("     ")).error("name")).isEqualTo(UserMessages.DISH_NAME_INVALID);
    }

    @Test
    @DisplayName("A name may be 2 or 80 characters long")
    void nameLengthAccepted() {
        assertThat(added(valid("Fu")).getName()).isEqualTo("Fu");
        assertThat(added(valid("y".repeat(80))).getName()).hasSize(80);
    }

    @Test
    @DisplayName("Characters are counted as the reader sees them: one emoji alone is 1 character, too short")
    void nameCountsCodePoints() {
        assertThat(refused(valid("\uD83C\uDF5E")).error("name")).isEqualTo(UserMessages.DISH_NAME_INVALID);
        assertThat(added(valid("Fu\uD83C\uDF5E")).getName()).isEqualTo("Fu\uD83C\uDF5E");
    }

    @ParameterizedTest(name = "\"{0}\" is taken")
    @ValueSource(strings = {"Koshari", "koshari", " koshari ", "KOSHARI", "Fatta", "fatta  "})
    @DisplayName("A name used by another dish, ignoring capitals and spaces around it, hidden dishes included, is refused")
    void duplicateName(String name) {
        assertThat(refused(valid(name)).error("name")).isEqualTo(UserMessages.DISH_NAME_TAKEN);
    }

    @Test
    @DisplayName("A name that only contains another dish's name is not a duplicate")
    void similarNameIsFine() {
        assertThat(added(valid("Koshari Special")).getName()).isEqualTo("Koshari Special");
    }

    @ParameterizedTest(name = "description of {0} characters is refused")
    @ValueSource(ints = {0, 1, 301})
    @DisplayName("A description that is empty, 1 character or longer than 300 gets \"Enter a description (2 to 300 characters).\"")
    void descriptionLengthRefused(int length) {
        NewDishForm form = refused(form("Om Ali", "d".repeat(length), "DESSERTS", "BOWL", "35", "8", "on"));

        assertThat(form.error("description")).isEqualTo(UserMessages.DISH_DESCRIPTION_INVALID);
    }

    @Test
    @DisplayName("A description may be 2 or 300 characters long")
    void descriptionLengthAccepted() {
        assertThat(added(form("Om Ali", "ok", "DESSERTS", "BOWL", "35", "8", "on")).getDescription()).isEqualTo("ok");
        assertThat(added(form("Basbousa", "d".repeat(300), "DESSERTS", "PIECE", "15", "8", "on")).getDescription())
                .hasSize(300);
    }

    @ParameterizedTest(name = "category \"{0}\" is refused")
    @ValueSource(strings = {"", " ", "SOUPS", "mains", "Mains"})
    @DisplayName("A missing or unknown category gets \"Choose a category.\"")
    void unknownCategory(String category) {
        NewDishForm form = refused(form("Om Ali", "Warm pudding", category, "BOWL", "35", "8", "on"));

        assertThat(form.error("category")).isEqualTo(UserMessages.CHOOSE_CATEGORY);
    }

    @Test
    @DisplayName("No category at all (null) also gets \"Choose a category.\"")
    void missingCategory() {
        assertThat(refused(form("Om Ali", "Warm pudding", null, "BOWL", "35", "8", "on")).error("category"))
                .isEqualTo(UserMessages.CHOOSE_CATEGORY);
    }

    @ParameterizedTest(name = "portion \"{0}\" is refused")
    @ValueSource(strings = {"", "plate", "CUP", "Plate"})
    @DisplayName("A missing or unknown portion gets \"Choose a portion.\"")
    void unknownPortion(String portion) {
        NewDishForm form = refused(form("Om Ali", "Warm pudding", "DESSERTS", portion, "35", "8", "on"));

        assertThat(form.error("portion")).isEqualTo(UserMessages.CHOOSE_PORTION);
    }

    @Test
    @DisplayName("Every listed category and portion is accepted")
    void everyCategoryAndPortion() {
        int i = 0;
        for (Category category : Category.values()) {
            for (Portion portion : Portion.values()) {
                MenuItem dish = added(form("Dish " + i++, "Fake dish", category.name(), portion.name(), "10", "1", "on"));
                assertThat(dish.getCategory()).isEqualTo(category);
                assertThat(dish.getPortion()).isEqualTo(portion);
            }
        }
    }

    @ParameterizedTest(name = "price \"{0}\" is refused")
    @ValueSource(strings = {"", "5.555", "0", "0.00", "10000.01", "-1", "abc", "65,50"})
    @DisplayName("A wrong price gets the existing F5 price message")
    void wrongPrice(String price) {
        NewDishForm form = refused(form("Om Ali", "Warm pudding", "DESSERTS", "BOWL", price, "8", "on"));

        assertThat(form.error("price")).isEqualTo(UserMessages.PRICE_INVALID);
    }

    @ParameterizedTest(name = "stock \"{0}\" is refused")
    @ValueSource(strings = {"", "-1", "10001", "abc", "2.5"})
    @DisplayName("A wrong stock gets the existing F5 stock message")
    void wrongStock(String stock) {
        NewDishForm form = refused(form("Om Ali", "Warm pudding", "DESSERTS", "BOWL", "35", stock, "on"));

        assertThat(form.error("stock")).isEqualTo(UserMessages.STOCK_INVALID);
    }

    @Test
    @DisplayName("Price 0.01 and 10,000.00, stock 0 and 10,000 are accepted")
    void priceAndStockEdges() {
        MenuItem cheap = added(form("Cheap", "Fake dish", "DRINKS", "GLASS", "0.01", "0", "on"));
        MenuItem dear = added(form("Dear", "Fake dish", "DRINKS", "GLASS", "10000.00", "10000", "on"));

        assertThat(cheap.getPrice()).isEqualByComparingTo("0.01");
        assertThat(cheap.getStock()).isZero();
        assertThat(dear.getPrice()).isEqualByComparingTo("10000.00");
        assertThat(dear.getStock()).isEqualTo(10_000);
    }

    @ParameterizedTest(name = "visible \"{0}\" means {1}")
    @CsvSource(value = {"on,true", "NULL,false", "'',false", "off,false", "VISIBLE,false", "true,false"},
            nullValues = "NULL")
    @DisplayName("\"Show on the menu\" ticked (on) means visible; missing or any other value means hidden")
    void visible(String visible, boolean expected) {
        MenuItem dish = added(form("Om Ali " + expected + visible, "Warm pudding", "DESSERTS", "BOWL", "35", "8",
                visible));

        assertThat(dish.isActive()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Several wrong fields: every message is returned in form order, and the typed values are kept")
    void severalErrors() {
        NewDishForm form = refused(form("K", "", "SOUPS", "", "5.555", "20000", "on"));

        assertThat(form.errors()).containsExactly(
                java.util.Map.entry("name", UserMessages.DISH_NAME_INVALID),
                java.util.Map.entry("description", UserMessages.DISH_DESCRIPTION_INVALID),
                java.util.Map.entry("category", UserMessages.CHOOSE_CATEGORY),
                java.util.Map.entry("portion", UserMessages.CHOOSE_PORTION),
                java.util.Map.entry("price", UserMessages.PRICE_INVALID),
                java.util.Map.entry("stock", UserMessages.STOCK_INVALID));
        assertThat(form.firstError()).isEqualTo("name");
        assertThat(List.of(form.getName(), form.getDescription(), form.getCategory(), form.getPortion(),
                form.getPrice(), form.getStock())).containsExactly("K", "", "SOUPS", "", "5.555", "20000");
        assertThat(form.isVisible()).isTrue();
    }

    @Test
    @DisplayName("A duplicate name and a wrong price are both reported together")
    void duplicateAndPrice() {
        NewDishForm form = refused(form("koshari", "Lentils and rice", "MAINS", "PLATE", "abc", "5", "on"));

        assertThat(form.errors()).containsOnlyKeys("name", "price");
        assertThat(form.error("name")).isEqualTo(UserMessages.DISH_NAME_TAKEN);
        assertThat(form.firstError()).isEqualTo("name");
    }

    @Test
    @DisplayName("The first wrong field follows the form order, e.g. the price when only price and stock are wrong")
    void firstErrorFollowsFormOrder() {
        NewDishForm form = refused(form("Om Ali", "Warm pudding", "DESSERTS", "BOWL", "x", "y", "on"));

        assertThat(form.firstError()).isEqualTo("price");
    }

    @Test
    @DisplayName("The empty form has \"Show on the menu\" ticked and no errors")
    void emptyForm() {
        NewDishForm form = NewDishForm.empty();

        assertThat(form.isVisible()).isTrue();
        assertThat(form.hasErrors()).isFalse();
        assertThat(form.firstError()).isNull();
        assertThat(form.getName()).isEmpty();
    }
}
