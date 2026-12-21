package com.freshbite.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.DisplayName;

/** After logging in or signing up, only a few safe pages are gone back to (research.md R7). */
@DisplayName("Going back after login only to the menu or the cart (F6)")
class SafeReturnPathTest {

    @ParameterizedTest(name = "\"{0}\" is kept")
    @ValueSource(strings = {"/", "/cart"})
    @DisplayName("The menu and the cart are kept")
    void kept(String path) {
        assertThat(SafeReturnPath.of(path)).isEqualTo(path);
    }

    @ParameterizedTest(name = "\"{0}\" becomes the menu")
    @NullAndEmptySource
    @ValueSource(strings = {"https://evil.example", "//evil.example", "/\\evil.example", "\\\\evil",
            "/checkout", "/account?x=1#top", "/cart#x", "/admin/orders",
            "javascript:alert(1)", "/checkout/../admin", " /cart"})
    @DisplayName("Anything else, including other sites and #anchors, goes to the menu")
    void otherwiseMenu(String path) {
        assertThat(SafeReturnPath.of(path)).isEqualTo("/");
    }
}
