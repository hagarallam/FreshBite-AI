package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The category rule of F1 (data-model.md "MenuFilter"): it lives only in
 * {@link MenuService#filter(String)}.
 */
@DisplayName("Menu category (F1)")
class MenuServiceFilterTest {

    private final MenuService menuService = new MenuService(mock(MenuItemRepository.class));

    @Nested
    @DisplayName("Category")
    class CategoryChoice {

        @ParameterizedTest(name = "[{index}] {0} -> {1}")
        @CsvSource({"mains, MAINS", "sandwiches, SANDWICHES", "desserts, DESSERTS", "drinks, DRINKS"})
        @DisplayName("Each category key chooses its category")
        void knownKeys(String key, Category expected) {
            MenuFilter filter = menuService.filter(key);

            assertThat(filter.category()).isEqualTo(expected);
            assertThat(filter.categoryKey()).isEqualTo(key);
            assertThat(filter.isEmpty()).isFalse();
        }

        @ParameterizedTest(name = "[{index}] \"{0}\"")
        @NullAndEmptySource
        @ValueSource(strings = {"PIZZA", "MAINS ", "MAINS", "Mains", "pizza", " mains", "0", "<script>"})
        @DisplayName("Anything else is \"All\", with no message")
        void unknownIsAll(String key) {
            MenuFilter filter = menuService.filter(key);

            assertThat(filter.category()).isNull();
            assertThat(filter.categoryKey()).isEmpty();
            assertThat(filter.isEmpty()).isTrue();
        }
    }
}
