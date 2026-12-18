package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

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

    private void visibleDishes(MenuItem... items) {
        // The repository returns only active dishes, A to Z; the service must not rely on it
        // for hiding, so hidden dishes passed here prove the service filters them too.
        when(repository.findByActiveTrueOrderByNameAsc()).thenReturn(new ArrayList<>(List.of(items)));
    }

    private MenuItem dish(String name, Category category, String price, int stock, boolean active) {
        MenuItem item = new MenuItem(name, "Fake description of " + name, category, new BigDecimal(price),
                stock, active);
        ReflectionTestUtils.setField(item, "id", nextId++);
        return item;
    }
}
