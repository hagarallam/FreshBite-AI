package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import com.freshbite.menu.DishPhotos;

/**
 * Photos and fonts are saved in the project and served by the app itself, never hot-linked
 * (UI-2, UI-11, no CDN).
 */
@DisplayName("Self-hosted photos and font (UI-2, UI-11)")
class SelfHostedAssetsTest {

    private static final Pattern SAMPLE_DISH = Pattern.compile("^\\('((?:[^']|'')+)',", Pattern.MULTILINE);

    private final DishPhotos dishPhotos = new DishPhotos();

    @Test
    @DisplayName("Every sample dish in data.sql has its own JPEG or WebP photo in static/images/dishes (UI-11)")
    void everySampleDishHasAPhoto() throws IOException {
        List<String> dishes = sampleDishNames();

        assertThat(dishes).hasSize(28);
        for (String dish : dishes) {
            assertThat(dishPhotos.url(dish)).as("photo of " + dish).matches("/images/dishes/[a-z0-9-]+\\.(jpg|webp)");
        }
    }

    @Test
    @DisplayName("Each JPEG dish photo is square, 800 x 800, and at most 150 KB (UI-11)")
    void photosAreSmallAndSquare() throws IOException {
        for (String dish : sampleDishNames()) {
            String url = dishPhotos.url(dish);
            ClassPathResource file = new ClassPathResource("static" + url);

            assertThat(file.contentLength()).as(url + " size").isLessThanOrEqualTo(150 * 1024);
            if (url.endsWith(".jpg")) {
                try (InputStream in = file.getInputStream()) {
                    BufferedImage image = ImageIO.read(in);
                    assertThat(image.getWidth()).as(url + " width").isEqualTo(800);
                    assertThat(image.getHeight()).as(url + " height").isEqualTo(800);
                }
            }
        }
    }

    @Test
    @DisplayName("CREDITS.md names the dish, source, author, licence, download date and owner OK date of every photo (UI-11)")
    void everyPhotoIsCredited() throws IOException {
        String credits = text("static/images/dishes/CREDITS.md");

        for (String dish : sampleDishNames()) {
            String fileName = dishPhotos.url(dish).substring("/images/dishes/".length());
            assertThat(credits).as("credit line for " + fileName)
                    .containsPattern("(?m)^\\| " + Pattern.quote(dish) + " \\| `" + Pattern.quote(fileName)
                            + "` \\| https://commons\\.wikimedia\\.org/wiki/File:\\S+ \\| [^|]+ \\| (CC0|CC BY[^|]*|Public domain)"
                            + " \\| \\d{4}-\\d{2}-\\d{2} \\| \\d{4}-\\d{2}-\\d{2} \\|$");
        }
        assertThat(credits).doesNotContain("(none yet)");
    }

    @Test
    @DisplayName("The display font is a WOFF2 file in static/fonts with its licence, loaded from there by @font-face (UI-2)")
    void displayFontIsSelfHosted() throws IOException {
        ClassPathResource font = new ClassPathResource("static/fonts/fraunces-latin.woff2");
        byte[] head = new byte[4];
        try (InputStream in = font.getInputStream()) {
            assertThat(in.read(head)).isEqualTo(4);
        }

        assertThat(new String(head, StandardCharsets.US_ASCII)).isEqualTo("wOF2");
        assertThat(text("static/fonts/OFL.txt")).contains("SIL OPEN FONT LICENSE");
        assertThat(text("static/css/site.css")).containsPattern(
                "@font-face\\s*\\{[^}]*font-family: \"Fraunces\";[^}]*src: url\\(\"\\.\\./fonts/fraunces-latin\\.woff2\"\\) format\\(\"woff2\"\\);");
    }

    @Test
    @DisplayName("No stylesheet, script or page template loads anything from another website (no CDN, no hot-linking)")
    void nothingIsLoadedFromOtherSites() throws IOException {
        Pattern external = Pattern.compile(
                "(?i)(?:\\b(?:src|href|srcset|action)\\s*=\\s*[\"']\\s*(?:https?:)?//|url\\(\\s*[\"']?\\s*(?:https?:)?//|@import|fetch\\(\\s*[\"'](?:https?:)?//)");
        List<String> checked = new ArrayList<>();
        for (String pattern : List.of("static/css/**/*.css", "static/js/**/*.js", "templates/**/*.html")) {
            for (Resource resource : new PathMatchingResourcePatternResolver().getResources("classpath:" + pattern)) {
                String content = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                Matcher matcher = external.matcher(content);
                String found = matcher.find()
                        ? content.substring(matcher.start(), Math.min(content.length(), matcher.end() + 40))
                        : "";
                assertThat(found).as(resource.getFilename() + " loads something from another site").isEmpty();
                checked.add(resource.getFilename());
            }
        }

        assertThat(checked).contains("site.css", "cart.js", "layout.html", "menu.html", "cart.html",
                "checkout.js", "account.js", "checkout.html", "confirmation.html", "login.html", "signup.html",
                "account.html", "fragments.html");
    }

    private static List<String> sampleDishNames() throws IOException {
        List<String> names = new ArrayList<>();
        Matcher matcher = SAMPLE_DISH.matcher(menuItemInsert(text("data.sql")));
        while (matcher.find()) {
            names.add(matcher.group(1).replace("''", "'"));
        }
        return names;
    }

    /** Only the dish rows: from "INSERT INTO menu_item" to the ";" that ends that statement. */
    private static String menuItemInsert(String sql) {
        int start = sql.indexOf("INSERT INTO menu_item");
        assertThat(start).as("menu_item insert in data.sql").isNotNegative();
        int end = sql.indexOf(");", start);
        assertThat(end).as("end of the menu_item insert").isGreaterThan(start);
        return sql.substring(start, end + 2);
    }

    private static String text(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
