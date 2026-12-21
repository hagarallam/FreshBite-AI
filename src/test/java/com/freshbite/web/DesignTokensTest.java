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

    @Test
    @DisplayName("The colours are the green ones in UI-1: deep green, darker green, pale green and the orange badge colour")
    void greenColourTokens() {
        assertThat(tokens).contains("--fb-primary: #166534;", "--fb-primary-dark: #14532D;",
                "--fb-primary-soft: #E8F3EC;", "--fb-accent: #F97316;", "--fb-ink: #1C1917;",
                "--fb-cream: #FFF8F0;", "--fb-surface: #FFFFFF;");
    }

    @Test
    @DisplayName("Text on the green colours and on the orange badge keeps at least 4.5:1 contrast (UI-1)")
    void greenContrast() {
        assertThat(contrast("#FFFFFF", "#166534")).as("white on primary").isGreaterThanOrEqualTo(4.5);
        assertThat(contrast("#FFFFFF", "#14532D")).as("white on primary-dark").isGreaterThanOrEqualTo(4.5);
        assertThat(contrast("#166534", "#FFF8F0")).as("primary on cream").isGreaterThanOrEqualTo(4.5);
        assertThat(contrast("#166534", "#E8F3EC")).as("primary on primary-soft").isGreaterThanOrEqualTo(4.5);
        assertThat(contrast("#1C1917", "#F97316")).as("ink on the orange badge").isGreaterThanOrEqualTo(4.5);
    }

    @Test
    @DisplayName("No token is orange except --fb-accent, the cart-count badge colour (SC-010)")
    void noOrangeTokenExceptTheBadge() {
        Matcher declaration = Pattern.compile("(--fb-[a-z0-9-]+)\\s*:\\s*([^;]+);").matcher(tokens);
        List<String> orange = new ArrayList<>();
        while (declaration.find()) {
            String name = declaration.group(1);
            Matcher colour = Pattern.compile("#([0-9a-fA-F]{6})\\b|rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)")
                    .matcher(declaration.group(2));
            while (colour.find()) {
                int[] rgb = colour.group(1) != null
                        ? new int[] {Integer.parseInt(colour.group(1).substring(0, 2), 16),
                                Integer.parseInt(colour.group(1).substring(2, 4), 16),
                                Integer.parseInt(colour.group(1).substring(4, 6), 16)}
                        : new int[] {Integer.parseInt(colour.group(2)), Integer.parseInt(colour.group(3)),
                                Integer.parseInt(colour.group(4))};
                if (isOrange(rgb) && !name.equals("--fb-accent")) {
                    orange.add(name + " " + colour.group());
                }
            }
        }
        assertThat(orange).as("orange colours outside --fb-accent").isEmpty();
    }

    @Test
    @DisplayName("The orange --fb-accent is used only by the cart-count badge in the header (UI-1)")
    void accentOnlyOnTheCartBadge() {
        Matcher rule = Pattern.compile("([^{}]+)\\{([^{}]*)\\}").matcher(rules);
        List<String> selectors = new ArrayList<>();
        while (rule.find()) {
            if (rule.group(2).contains("var(--fb-accent)")) {
                selectors.add(rule.group(1).strip());
            }
        }
        assertThat(selectors).isNotEmpty().allMatch(selector -> selector.contains(".cart-button__count"));
    }

    /** Clearly orange: a strong colour (chroma at least 25%) with a hue from 15 to 45 degrees. */
    private static boolean isOrange(int[] rgb) {
        int max = Math.max(rgb[0], Math.max(rgb[1], rgb[2]));
        int min = Math.min(rgb[0], Math.min(rgb[1], rgb[2]));
        double chroma = (max - min) / 255.0;
        if (chroma < 0.25 || max != rgb[0]) {
            return false;
        }
        double hue = 60 * (((rgb[1] - rgb[2]) / (double) (max - min)) % 6);
        return hue >= 15 && hue <= 45;
    }

    /** WCAG contrast ratio of two #RRGGBB colours. */
    private static double contrast(String a, String b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(String hex) {
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = Integer.parseInt(hex.substring(1 + 2 * i, 3 + 2 * i), 16) / 255.0;
            c[i] = v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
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
