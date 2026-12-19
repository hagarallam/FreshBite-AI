package com.freshbite.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.DisplayName;

/** After logging in or signing up, only a few safe pages are gone back to (research.md R7). */
@DisplayName("Going back after login only to the menu, the cart or checkout (F6)")
class SafeReturnPathTest {

    @ParameterizedTest(name = "\"{0}\" is kept")
    @ValueSource(strings = {"/", "/cart", "/checkout"})
    @DisplayName("The menu, the cart and checkout are kept")
    void kept(String path) {
        assertThat(SafeReturnPath.of(path)).isEqualTo(path);
    }

    @ParameterizedTest(name = "\"{0}\" becomes the menu")
    @NullAndEmptySource
    @ValueSource(strings = {"https://evil.example", "//evil.example", "/\\evil.example", "\\\\evil",
            "/orders/3f2b8c1e-1b2c-4d5e-8f90-123456789abc", "/account?x=1#top", "/cart#x", "/admin/orders",
            "javascript:alert(1)", "/checkout/../admin", " /cart"})
    @DisplayName("Anything else, including other sites, private order links and #anchors, goes to the menu")
    void otherwiseMenu(String path) {
        assertThat(SafeReturnPath.of(path)).isEqualTo("/");
    }
}
