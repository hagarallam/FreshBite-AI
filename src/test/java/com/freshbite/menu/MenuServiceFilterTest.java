package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.freshbite.common.UserMessages;

/**
 * The search and category rules of F1 (data-model.md "MenuFilter"): they live only in
 * {@link MenuService#filter(String, String)}.
 */
@DisplayName("Menu search text and category (F1)")
class MenuServiceFilterTest {

    private final MenuService menuService = new MenuService(mock(MenuItemRepository.class));

    @Nested
    @DisplayName("Search text")
    class SearchText {

        @Test
        @DisplayName("Spaces before and after the text are removed")
        void trimmed() {
            MenuFilter filter = menuService.filter("  kosh  ", null);

            assertThat(filter.query()).isEqualTo("kosh");
            assertThat(filter.error()).isNull();
        }

        @Test
        @DisplayName("The text is shown again in the box as it was typed")
        void typedKept() {
            assertThat(menuService.filter("  Kosh ", null).typed()).isEqualTo("  Kosh ");
        }

        @ParameterizedTest(name = "[{index}] \"{0}\"")
        @NullAndEmptySource
        @ValueSource(strings = {" ", "     ", "\t"})
        @DisplayName("No text, or only spaces, counts as empty: every dish is shown")
        void onlySpacesIsEmpty(String q) {
            MenuFilter filter = menuService.filter(q, null);

            assertThat(filter.query()).isEmpty();
            assertThat(filter.error()).isNull();
            assertThat(filter.isEmpty()).isTrue();
        }

        @Test
        @DisplayName("Exactly 100 characters are accepted")
        void hundredAccepted() {
            String text = "k".repeat(100);

            MenuFilter filter = menuService.filter(text, null);

            assertThat(filter.query()).isEqualTo(text);
            assertThat(filter.error()).isNull();
        }

        @Test
        @DisplayName("100 characters with spaces around them are accepted (the limit counts after trimming)")
        void hundredAfterTrimming() {
            assertThat(menuService.filter("  " + "k".repeat(100) + "  ", null).error()).isNull();
        }

        @Test
        @DisplayName("101 characters give \"Use up to 100 characters.\" and the search is left empty")
        void hundredAndOneRefused() {
            String text = "k".repeat(101);

            MenuFilter filter = menuService.filter(text, "desserts");

            assertThat(filter.error()).isEqualTo("Use up to 100 characters.").isEqualTo(UserMessages.SEARCH_TOO_LONG);
            assertThat(filter.query()).isEmpty();
            assertThat(filter.typed()).isEqualTo(text);
            assertThat(filter.category()).isEqualTo(Category.DESSERTS);
        }

        @ParameterizedTest(name = "[{index}] {0}")
        @ValueSource(strings = {"%", "_", "'", "<script>alert(1)</script>", "50% off", "a_b", "O'Brien"})
        @DisplayName("Special characters stay plain text")
        void specialCharactersArePlainText(String q) {
            MenuFilter filter = menuService.filter(q, null);

            assertThat(filter.query()).isEqualTo(q);
            assertThat(filter.error()).isNull();
        }
    }

    @Nested
    @DisplayName("Category")
    class CategoryChoice {

        @ParameterizedTest(name = "[{index}] {0} -> {1}")
        @CsvSource({"mains, MAINS", "sandwiches, SANDWICHES", "desserts, DESSERTS", "drinks, DRINKS"})
        @DisplayName("Each category key chooses its category")
        void knownKeys(String key, Category expected) {
            MenuFilter filter = menuService.filter(null, key);

            assertThat(filter.category()).isEqualTo(expected);
            assertThat(filter.categoryKey()).isEqualTo(key);
            assertThat(filter.isEmpty()).isFalse();
        }

        @ParameterizedTest(name = "[{index}] \"{0}\"")
        @NullAndEmptySource
        @ValueSource(strings = {"PIZZA", "MAINS ", "MAINS", "Mains", "pizza", " mains", "0", "<script>"})
        @DisplayName("Anything else is \"All\", with no message")
        void unknownIsAll(String key) {
            MenuFilter filter = menuService.filter(null, key);

            assertThat(filter.category()).isNull();
            assertThat(filter.categoryKey()).isEmpty();
            assertThat(filter.error()).isNull();
        }

        @Test
        @DisplayName("Search text and category apply together")
        void together() {
            MenuFilter filter = menuService.filter("om", "desserts");

            assertThat(filter.query()).isEqualTo("om");
            assertThat(filter.category()).isEqualTo(Category.DESSERTS);
        }
    }
}
