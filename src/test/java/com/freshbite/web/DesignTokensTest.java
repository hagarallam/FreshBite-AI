package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * UI-1 to UI-3: colours, type, spacing and motion come only from the design tokens defined once at
 * the top of static/css/site.css. Everything after that first {@code :root} block must use them.
 */
@DisplayName("Design tokens are the only source of colours, sizes and spacing (UI-1 to UI-3)")
class DesignTokensTest {

    private static final Pattern DECLARATION = Pattern.compile("([a-z-]+)\\s*:\\s*([^;{}]+);");
    private static final Pattern COLOUR = Pattern.compile("#[0-9a-fA-F]{3,8}\\b|\\b(rgba?|hsla?)\\(");

    private static String rules;
    private static String tokens;

    @BeforeAll
    static void readStylesheet() throws IOException {
        String css;
        try (InputStream in = new ClassPathResource("static/css/site.css").getInputStream()) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        css = css.replaceAll("(?s)/\\*.*?\\*/", "");
        int rootEnd = css.indexOf('}', css.indexOf(":root"));
        tokens = css.substring(0, rootEnd);
        rules = css.substring(rootEnd + 1);
    }

    @Test
    @DisplayName("No colour is written out after the token block: every colour is a var(--fb-...)")
    void coloursOnlyFromTokens() {
        Matcher colour = COLOUR.matcher(rules);
        List<String> found = new ArrayList<>();
        while (colour.find()) {
            found.add(colour.group());
        }
        assertThat(found).as("colour literals outside :root").isEmpty();
    }

    @Test
    @DisplayName("Every font size is a type token (var(--fb-text-...))")
    void fontSizesOnlyFromTokens() {
        for (String value : valuesOf("font-size")) {
            assertThat(value).as("font-size").matches("var\\(--fb-text-[a-z]+\\)|inherit");
        }
    }

    @Test
    @DisplayName("Every padding, margin and gap uses the spacing scale tokens (or 0 / auto)")
    void spacingOnlyFromTokens() {
        List<String> properties = List.of("padding", "padding-top", "padding-bottom", "padding-left",
                "padding-right", "margin", "margin-top", "margin-bottom", "margin-left", "margin-right", "gap");
        for (String property : properties) {
            for (String value : valuesOf(property)) {
                String rest = value.replaceAll("var\\(--fb-space-\\d\\)", "")
                        .replaceAll("calc\\(|\\)|\\*|-1|\\b0\\b|auto", "")
                        .strip();
                assertThat(rest).as("%s: %s", property, value).isEmpty();
            }
        }
    }

    @Test
    @DisplayName("Every transition and animation time is a motion token (150 to 400 ms)")
    void durationsOnlyFromTokens() {
        List<String> found = new ArrayList<>();
        Matcher time = Pattern.compile("(?<![\\w.-])(\\d+(?:\\.\\d+)?)m?s\\b").matcher(rules);
        while (time.find()) {
            found.add(time.group());
        }
        // The only literal times allowed are the near-zero ones that switch motion off (UI-9).
        assertThat(found).as("times outside :root").allMatch(t -> t.equals("0.01ms"));
        assertThat(tokens).contains("--fb-fast: 150ms;", "--fb-medium: 250ms;", "--fb-pulse: 380ms;",
                "--fb-fade-out: 200ms;");
    }

    @Test
    @DisplayName("The page title is 28 px on phones and 40 px from 1024 px (UI-2)")
    void pageTitleSizes() {
        assertThat(tokens).contains("--fb-text-hero: 1.75rem;");
        assertThat(rules).containsPattern("@media \\(min-width: 1024px\\) \\{\\s*:root \\{\\s*--fb-text-hero: 2\\.5rem;");
        assertThat(rules).containsPattern("h1 \\{\\s*font-size: var\\(--fb-text-hero\\);");
    }

    @Test
    @DisplayName("Body text is 16 px with line height 1.5, and prices use bold tabular figures (UI-2)")
    void bodyTextAndPrices() {
        assertThat(tokens).contains("--fb-text-md: 1rem;");
        assertThat(rules).containsPattern("body \\{[^}]*font-size: var\\(--fb-text-md\\);[^}]*line-height: 1\\.5;");
        assertThat(rules).containsPattern("\\.price \\{[^}]*font-weight: [7-9]00;[^}]*font-variant-numeric: tabular-nums;");
    }

    @Test
    @DisplayName("The new checkout and status colours are named tokens, each used at least once")
    void checkoutTokensDefinedAndUsed() {
        assertThat(tokens).contains("--fb-accent-soft:", "--fb-info-soft:");
        assertThat(rules).contains("var(--fb-accent-soft)", "var(--fb-info-soft)");
    }

    private static List<String> valuesOf(String property) {
        List<String> values = new ArrayList<>();
        Matcher declaration = DECLARATION.matcher(rules);
        while (declaration.find()) {
            if (declaration.group(1).equals(property)) {
                values.add(declaration.group(2).strip());
            }
        }
        return values;
    }
}
