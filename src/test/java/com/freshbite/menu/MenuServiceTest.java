package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.freshbite.cart.CartQuantity;

@ExtendWith(MockitoExtension.class)
@DisplayName("Menu rules (F1)")
class MenuServiceTest {

    @Mock
    private MenuItemRepository repository;

    @InjectMocks
    private MenuService menuService;

    private long nextId = 1;

    @Test
    @DisplayName("Categories are shown in the order Mains, Sandwiches, Desserts, Drinks")
    void categoriesInFixedOrder() {
        visibleDishes(
                dish("Karkadeh", Category.DRINKS, "12.00", 50, true),
                dish("Basbousa", Category.DESSERTS, "30.00", 20, true),
                dish("Taameya Sandwich", Category.SANDWICHES, "15.00", 40, true),
                dish("Koshari", Category.MAINS, "65.00", 30, true));

        MenuView menu = menuService.menu();

        assertThat(menu.sections()).extracting(MenuSection::name)
                .containsExactly("Mains", "Sandwiches", "Desserts", "Drinks");
    }

    @Test
    @DisplayName("A category with no visible dishes is not shown")
    void emptyCategoryIsLeftOut() {
        visibleDishes(
                dish("Koshari", Category.MAINS, "65.00", 30, true),
                dish("Karkadeh", Category.DRINKS, "12.00", 50, true));

        MenuView menu = menuService.menu();

        assertThat(menu.sections()).extracting(MenuSection::name).containsExactly("Mains", "Drinks");
    }

    @Test
    @DisplayName("Inside a category, dishes are listed by name A to Z")
    void dishesByNameAToZ() {
        visibleDishes(
                dish("Molokhia with Rice", Category.MAINS, "55.00", 12, true),
                dish("Koshari", Category.MAINS, "65.00", 30, true));

        MenuView menu = menuService.menu();

        assertThat(menu.sections().getFirst().dishes()).extracting(MenuDishView::name)
                .containsExactly("Koshari", "Molokhia with Rice");
    }

    @Test
    @DisplayName("A hidden dish is never shown, whether it has stock or not")
    void hiddenDishNeverShown() {
        visibleDishes(
                dish("Koshari", Category.MAINS, "65.00", 30, true),
                dish("Fatta", Category.MAINS, "70.00", 8, false),
                dish("Hidden Soup", Category.MAINS, "20.00", 0, false));

        MenuView menu = menuService.menu();

        assertThat(menu.sections()).flatExtracting(MenuSection::dishes).extracting(MenuDishView::name)
                .containsExactly("Koshari");
    }

    @Test
    @DisplayName("A visible dish with stock 0 is marked sold out; a dish with stock is not")
    void stockZeroIsSoldOut() {
        visibleDishes(
                dish("Hawawshi", Category.SANDWICHES, "35.00", 0, true),
                dish("Taameya Sandwich", Category.SANDWICHES, "15.00", 40, true));

        List<MenuDishView> dishes = menuService.menu().sections().getFirst().dishes();

        assertThat(dishes.get(0).name()).isEqualTo("Hawawshi");
        assertThat(dishes.get(0).soldOut()).isTrue();
        assertThat(dishes.get(1).soldOut()).isFalse();
    }

    @Test
    @DisplayName("When no dish is visible, the menu is empty and has no categories")
    void noVisibleDishMeansEmptyMenu() {
        visibleDishes();

        MenuView menu = menuService.menu();

        assertThat(menu.empty()).isTrue();
        assertThat(menu.sections()).isEmpty();
    }

    @Test
    @DisplayName("The menu is not empty when at least one dish is visible, even if sold out")
    void soldOutDishStillMakesMenuNotEmpty() {
        visibleDishes(dish("Hawawshi", Category.SANDWICHES, "35.00", 0, true));

        assertThat(menuService.menu().empty()).isFalse();
    }

    @Test
    @DisplayName("Each dish shows its name, description and price as 65.00 AED")
    void dishShowsNameDescriptionAndPrice() {
        MenuItem koshari = dish("Koshari", Category.MAINS, "65.00", 30, true);
        visibleDishes(koshari);

        MenuDishView view = menuService.menu().sections().getFirst().dishes().getFirst();

        assertThat(view.id()).isEqualTo(koshari.getId());
        assertThat(view.name()).isEqualTo("Koshari");
        assertThat(view.description()).isEqualTo("Fake description of Koshari");
        assertThat(view.priceText()).isEqualTo("65.00 AED");
    }

    @Test
    @DisplayName("The menu always shows the current stored price (65.00 AED, then 70.00 AED)")
    void currentPriceIsShown() {
        MenuItem koshari = dish("Koshari", Category.MAINS, "65.00", 30, true);
        visibleDishes(koshari);
        assertThat(menuService.menu().sections().getFirst().dishes().getFirst().priceText())
                .isEqualTo("65.00 AED");

        koshari.setPrice(new BigDecimal("70.00"));

        assertThat(menuService.menu().sections().getFirst().dishes().getFirst().priceText())
                .isEqualTo("70.00 AED");
    }

    @Nested
    @DisplayName("Search and category (F1)")
    class Search {

        @Test
        @DisplayName("Part of a name matches, ignoring capital letters: \"KOSH\" finds Koshari, \"1 dish\"")
        void partOfNameIgnoringCase() {
            visibleDishes(
                    dish("Koshari", Category.MAINS, "65.00", 30, true),
                    dish("Basbousa", Category.DESSERTS, "30.00", 20, true));

            MenuView menu = menuService.menu(menuService.filter("KOSH", null));

            assertThat(shownNames(menu)).containsExactly("Koshari");
            assertThat(menu.shownCount()).isEqualTo(1);
            assertThat(menu.noMatch()).isFalse();
        }

        @Test
        @DisplayName("A word in the description matches (an ingredient)")
        void descriptionMatches() {
            visibleDishes(
                    dish("Koshari", "Rice, lentils and pasta with tomato sauce", Category.MAINS, "65.00", 30, true),
                    dish("Basbousa", "Semolina cake with syrup", Category.DESSERTS, "30.00", 20, true));

            MenuView menu = menuService.menu(menuService.filter("Lentils", null));

            assertThat(shownNames(menu)).containsExactly("Koshari");
        }

        @Test
        @DisplayName("Text across the name and the description does not match by accident")
        void nameAndDescriptionAreSeparatedByASpace() {
            visibleDishes(dish("Koshari", "Rice", Category.MAINS, "65.00", 30, true));

            assertThat(menuService.menu(menuService.filter("kosharirice", null)).noMatch()).isTrue();
            assertThat(shownNames(menuService.menu(menuService.filter("koshari rice", null))))
                    .containsExactly("Koshari");
        }

        @Test
        @DisplayName("A hidden dish never matches (\"fatta\" gives no match)")
        void hiddenNeverMatches() {
            visibleDishes(
                    dish("Koshari", Category.MAINS, "65.00", 30, true),
                    dish("Fatta", Category.MAINS, "70.00", 8, false));

            MenuView menu = menuService.menu(menuService.filter("fatta", null));

            assertThat(menu.sections()).flatExtracting(MenuSection::dishes).extracting(MenuDishView::name)
                    .doesNotContain("Fatta");
            assertThat(menu.shownCount()).isZero();
            assertThat(menu.noMatch()).isTrue();
        }

        @Test
        @DisplayName("A sold-out dish matches and stays sold out (\"hawawshi\")")
        void soldOutMatchesAndStaysSoldOut() {
            visibleDishes(
                    dish("Hawawshi", Category.SANDWICHES, "35.00", 0, true),
                    dish("Koshari", Category.MAINS, "65.00", 30, true));

            MenuView menu = menuService.menu(menuService.filter("hawawshi", null));

            MenuDishView hawawshi = shown(menu).getFirst();
            assertThat(hawawshi.name()).isEqualTo("Hawawshi");
            assertThat(hawawshi.soldOut()).isTrue();
        }

        @Test
        @DisplayName("Search and category apply together: Desserts + \"om\" shows only Om Ali")
        void searchAndCategoryTogether() {
            visibleDishes(
                    dish("Om Ali", Category.DESSERTS, "35.00", 5, true),
                    dish("Basbousa", Category.DESSERTS, "30.00", 20, true),
                    dish("Hamam Mahshi", "Pigeon stuffed with freekeh, from the oven", Category.MAINS, "90.00", 4,
                            true));

            MenuView menu = menuService.menu(menuService.filter("om", "desserts"));

            assertThat(shownNames(menu)).containsExactly("Om Ali");
            assertThat(menu.shownCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("A chosen category shows only its dishes; the other sections are kept but not shown")
        void categoryOnly() {
            visibleDishes(
                    dish("Koshari", Category.MAINS, "65.00", 30, true),
                    dish("Basbousa", Category.DESSERTS, "30.00", 20, true),
                    dish("Karkadeh", Category.DRINKS, "12.00", 50, true));

            MenuView menu = menuService.menu(menuService.filter(null, "desserts"));

            assertThat(menu.sections()).extracting(MenuSection::key)
                    .containsExactly("mains", "desserts", "drinks");
            assertThat(menu.sections()).filteredOn(MenuSection::shown).extracting(MenuSection::name)
                    .containsExactly("Desserts");
            assertThat(menu.shownCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("A section with no matching dish is not shown; its dishes are kept for the page script")
        void sectionWithoutMatchIsNotShown() {
            visibleDishes(
                    dish("Koshari", Category.MAINS, "65.00", 30, true),
                    dish("Karkadeh", "Cold hibiscus juice", Category.DRINKS, "12.00", 50, true));

            MenuView menu = menuService.menu(menuService.filter("juice", null));

            MenuSection mains = menu.sections().getFirst();
            assertThat(mains.name()).isEqualTo("Mains");
            assertThat(mains.shown()).isFalse();
            assertThat(mains.dishes()).extracting(MenuDishView::name).containsExactly("Koshari");
            assertThat(mains.dishes().getFirst().shown()).isFalse();
            assertThat(menu.sections().get(1).shown()).isTrue();
        }

        @Test
        @DisplayName("Nothing matching \"pizza\" sets noMatch, with 0 dishes shown")
        void noMatch() {
            visibleDishes(dish("Koshari", Category.MAINS, "65.00", 30, true));

            MenuView menu = menuService.menu(menuService.filter("pizza", null));

            assertThat(menu.noMatch()).isTrue();
            assertThat(menu.empty()).isFalse();
            assertThat(menu.shownCount()).isZero();
            assertThat(menu.filter().query()).isEqualTo("pizza");
        }

        @Test
        @DisplayName("With no visible dish at all, \"empty\" wins over noMatch")
        void emptyWinsOverNoMatch() {
            visibleDishes(dish("Fatta", Category.MAINS, "70.00", 8, false));

            MenuView menu = menuService.menu(menuService.filter("pizza", null));

            assertThat(menu.empty()).isTrue();
            assertThat(menu.noMatch()).isFalse();
        }

        @Test
        @DisplayName("Without a search every visible dish is shown and counted")
        void noSearchShowsAll() {
            visibleDishes(
                    dish("Koshari", Category.MAINS, "65.00", 30, true),
                    dish("Hawawshi", Category.SANDWICHES, "35.00", 0, true),
                    dish("Fatta", Category.MAINS, "70.00", 8, false));

            MenuView menu = menuService.menu();

            assertThat(menu.shownCount()).isEqualTo(2);
            assertThat(menu.sections()).allMatch(MenuSection::shown);
            assertThat(menu.noMatch()).isFalse();
            assertThat(menu.filter().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("Text over 100 characters is ignored: every dish is shown with the message")
        void tooLongShowsEverything() {
            visibleDishes(
                    dish("Koshari", Category.MAINS, "65.00", 30, true),
                    dish("Basbousa", Category.DESSERTS, "30.00", 20, true));

            MenuView menu = menuService.menu(menuService.filter("x".repeat(101), null));

            assertThat(menu.shownCount()).isEqualTo(2);
            assertThat(menu.filter().error()).isEqualTo("Use up to 100 characters.");
            assertThat(menu.noMatch()).isFalse();
        }

        @Test
        @DisplayName("Special characters are plain text: \"%\" and \"_\" match only themselves")
        void specialCharactersArePlain() {
            visibleDishes(
                    dish("Koshari", Category.MAINS, "65.00", 30, true),
                    dish("Sugarcane Juice", "Fresh 100% cane juice", Category.DRINKS, "15.00", 30, true));

            assertThat(shownNames(menuService.menu(menuService.filter("%", null))))
                    .containsExactly("Sugarcane Juice");
            assertThat(menuService.menu(menuService.filter("_", null)).noMatch()).isTrue();
        }

        @Test
        @DisplayName("Each dish carries its category key and its lower-case search text for the page script")
        void dataForThePageScript() {
            visibleDishes(dish("Koshari", "Rice, Lentils", Category.MAINS, "65.00", 30, true));

            MenuView menu = menuService.menu();
            MenuDishView koshari = menu.sections().getFirst().dishes().getFirst();

            assertThat(koshari.categoryKey()).isEqualTo("mains");
            assertThat(koshari.searchText()).isEqualTo("koshari rice, lentils");
            assertThat(menu.sections().getFirst().key()).isEqualTo("mains");
        }

        private List<MenuDishView> shown(MenuView menu) {
            return menu.sections().stream().flatMap(section -> section.dishes().stream())
                    .filter(MenuDishView::shown).toList();
        }

        private List<String> shownNames(MenuView menu) {
            return shown(menu).stream().map(MenuDishView::name).toList();
        }
    }

    @Nested
    @DisplayName("The cart numbers on each dish card (007, FR-001, FR-002)")
    class CartNumbers {

        private MenuDishView card(MenuView menu, String name) {
            return menu.sections().stream().flatMap(section -> section.dishes().stream())
                    .filter(dish -> dish.name().equals(name)).findFirst().orElseThrow();
        }

        @Test
        @DisplayName("A dish in the cart gets its quantity and how far + may go, copied as given")
        void copiedFromTheCart() {
            MenuItem koshari = dish("Koshari", Category.MAINS, "65.00", 30, true);
            visibleDishes(koshari, dish("Basbousa", Category.DESSERTS, "30.00", 3, true));

            MenuView menu = menuService.menu(menuService.filter(null, null),
                    Map.of(koshari.getId(), new CartQuantity(2, 20)));

            assertThat(card(menu, "Koshari").cartQuantity()).isEqualTo(2);
            assertThat(card(menu, "Koshari").maxQuantity()).isEqualTo(20);
        }

        @Test
        @DisplayName("A dish not in the cart gets 0 and 0, so its card shows + Add")
        void notInTheCart() {
            MenuItem koshari = dish("Koshari", Category.MAINS, "65.00", 30, true);
            visibleDishes(koshari, dish("Basbousa", Category.DESSERTS, "30.00", 3, true));

            MenuView menu = menuService.menu(menuService.filter(null, null),
                    Map.of(koshari.getId(), new CartQuantity(1, 20)));

            assertThat(card(menu, "Basbousa").cartQuantity()).isZero();
            assertThat(card(menu, "Basbousa").maxQuantity()).isZero();
        }

        @Test
        @DisplayName("The menu without cart numbers still works: every card gets 0")
        void withoutCartNumbers() {
            visibleDishes(dish("Koshari", Category.MAINS, "65.00", 30, true));

            MenuView menu = menuService.menu(menuService.filter(null, null));

            assertThat(card(menu, "Koshari").cartQuantity()).isZero();
        }

        @Test
        @DisplayName("Cart numbers stay on a card that a search hides, so it is right when shown again")
        void keptOnHiddenCards() {
            MenuItem koshari = dish("Koshari", Category.MAINS, "65.00", 30, true);
            visibleDishes(koshari, dish("Basbousa", Category.DESSERTS, "30.00", 3, true));

            MenuView menu = menuService.menu(menuService.filter("basb", null),
                    Map.of(koshari.getId(), new CartQuantity(4, 20)));

            assertThat(card(menu, "Koshari").shown()).isFalse();
            assertThat(card(menu, "Koshari").cartQuantity()).isEqualTo(4);
        }
    }

    private void visibleDishes(MenuItem... items) {
        // The repository returns only active dishes, A to Z; the service must not rely on it
        // for hiding, so hidden dishes passed here prove the service filters them too.
        when(repository.findByActiveTrueOrderByNameAsc()).thenReturn(new ArrayList<>(List.of(items)));
    }

    private MenuItem dish(String name, Category category, String price, int stock, boolean active) {
        return dish(name, "Fake description of " + name, category, price, stock, active);
    }

    private MenuItem dish(String name, String description, Category category, String price, int stock,
            boolean active) {
        MenuItem item = new MenuItem(name, description, category, new BigDecimal(price), stock, active);
        ReflectionTestUtils.setField(item, "id", nextId++);
        return item;
    }
}
