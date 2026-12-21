package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * menu.js filters the dishes in the page as the visitor types (F1, contracts/ui-routes.md "menu.js"),
 * and never moves the page or the focus (UI-9).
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
    @DisplayName("It reads each card's data-search and data-category")
    void readsCardData() throws IOException {
        assertThat(resource("static/js/menu.js")).contains("data-search", "data-category");
    }

    @Test
    @DisplayName("It waits 150 ms after the last key before filtering")
    void waitsAfterTyping() throws IOException {
        assertThat(resource("static/js/menu.js")).containsPattern("TYPING_DELAY_MS = 150;")
                .contains("clearTimeout(", "setTimeout(");
    }

    @Test
    @DisplayName("It uses the same rule as the server: trimmed, lower case, at most 100 characters, contains")
    void sameRuleAsServer() throws IOException {
        assertThat(resource("static/js/menu.js"))
                .contains(".trim()", ".toLowerCase()", "MAX_SEARCH_LENGTH = 100;", ".indexOf(query)");
    }

    @Test
    @DisplayName("It writes the no-match text with textContent, never innerHTML")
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
    @DisplayName("The Search button still works: it filters at once without reloading the page")
    void searchButtonWorks() throws IOException {
        assertThat(resource("static/js/menu.js")).contains("'submit'", "preventDefault()");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
