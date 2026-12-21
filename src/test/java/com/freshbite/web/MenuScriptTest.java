package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * menu.js filters the dishes in the page when a category chip is chosen (F1, contracts/ui-routes.md
 * "menu.js"), and never moves the page or the focus (UI-9).
 */
@DisplayName("menu.js filters in place and never moves the page (F1, UI-9)")
class MenuScriptTest {

    @Test
    @DisplayName("It never scrolls the page and never moves the focus")
    void neverScrollsOrMovesFocus() throws IOException {
        assertThat(resource("static/js/menu.js"))
                .doesNotContain("scrollTo").doesNotContain("scrollIntoView").doesNotContain("scrollBy")
                .doesNotContain("scrollTop").doesNotContain("location.hash").doesNotContain(".focus(");
    }

    @Test
    @DisplayName("It updates the address with history.replaceState, never pushState")
    void replacesTheAddress() throws IOException {
        assertThat(resource("static/js/menu.js")).contains("history.replaceState").doesNotContain("pushState");
    }

    @Test
    @DisplayName("It reads each card's data-category")
    void readsCardData() throws IOException {
        assertThat(resource("static/js/menu.js")).contains("data-category");
    }

    @Test
    @DisplayName("It uses the same rule as the server: the chosen category, or every dish for \"All\"")
    void sameRuleAsServer() throws IOException {
        assertThat(resource("static/js/menu.js"))
                .contains("!category || card.getAttribute('data-category') === category");
    }

    @Test
    @DisplayName("It writes text with textContent, never innerHTML")
    void textOnly() throws IOException {
        assertThat(resource("static/js/menu.js")).contains("textContent").doesNotContain("innerHTML")
                .doesNotContain("insertAdjacentHTML").doesNotContain("document.write");
    }

    @Test
    @DisplayName("The count it updates is a polite live region")
    void countIsAPoliteLiveRegion() throws IOException {
        assertThat(resource("static/js/menu.js")).contains("data-menu-count");
        assertThat(resource("templates/menu.html"))
                .containsPattern("data-menu-count[^>]*aria-live=\"polite\"|aria-live=\"polite\"[^>]*data-menu-count");
    }

    @Test
    @DisplayName("A chip click filters at once without reloading the page; a new tab keeps the link")
    void chipFiltersInPlace() throws IOException {
        assertThat(resource("static/js/menu.js")).contains("'click'", "preventDefault()", "event.ctrlKey");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
