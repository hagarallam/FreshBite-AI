package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * Every sample dish has its own square photo with credits (UI-11, research.md R5). Images are read
 * with the JDK's javax.imageio, so no library is added.
 */
@DisplayName("Sample dish photos and their credits (UI-11)")
class SamplePhotosTest {

    private static final int MAX_BYTES = 150 * 1024;
    private static final int SIZE = 800;
    private static final Pattern DISH_ROW = Pattern.compile("^\\('((?:[^']|'')+)',", Pattern.MULTILINE);
    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private static List<String> dishes;
    private static Map<String, String[]> credits;

    @BeforeAll
    static void load() throws IOException {
        String sql = text("data.sql");
        int start = sql.indexOf("INSERT INTO menu_item");
        String menuInsert = sql.substring(start, sql.indexOf(";\n", start) < 0 ? sql.indexOf(";", start)
                : sql.indexOf(";\n", start));
        dishes = new ArrayList<>();
        Matcher row = DISH_ROW.matcher(menuInsert);
        while (row.find()) {
            dishes.add(row.group(1).replace("''", "'"));
        }

        credits = new HashMap<>();
        for (String line : text("static/images/dishes/CREDITS.md").split("\\R")) {
            String[] cells = line.split("\\|", -1);
            if (cells.length >= 9 && cells[2].strip().matches("`[a-z0-9-]+\\.(jpg|webp)`")) {
                String file = cells[2].strip().replace("`", "");
                String[] values = new String[cells.length];
                for (int i = 0; i < cells.length; i++) {
                    values[i] = cells[i].strip();
                }
                credits.put(file, values);
            }
        }
    }

    @Test
    @DisplayName("data.sql lists the 28 sample dishes")
    void allDishesRead() {
        assertThat(dishes).hasSize(28).contains("Koshari", "Basbousa", "Fatta", "Hawawshi", "Sogo' Sandwich");
    }

    @Test
    @DisplayName("Every sample dish has a photo in static/images/dishes/, named after the dish")
    void everyDishHasAPhoto() {
        for (String dish : dishes) {
            assertThat(photoFile(dish)).as("photo for %s", dish).isNotNull();
        }
    }

    @Test
    @DisplayName("Every photo is at most 150 KB and exactly 800 x 800 px")
    void photoSizeAndShape() throws IOException {
        for (String dish : dishes) {
            String file = photoFile(dish);
            ClassPathResource photo = new ClassPathResource("static/images/dishes/" + file);
            assertThat(photo.contentLength()).as("%s bytes", file).isLessThanOrEqualTo(MAX_BYTES);
            BufferedImage image;
            try (InputStream in = photo.getInputStream()) {
                image = ImageIO.read(in);
            }
            assertThat(image).as("%s can be read", file).isNotNull();
            assertThat(image.getWidth()).as("%s width", file).isEqualTo(SIZE);
            assertThat(image.getHeight()).as("%s height", file).isEqualTo(SIZE);
        }
    }

    @Test
    @DisplayName("CREDITS.md has a row for every photo: dish, source page, author, licence, download date and the owner's OK date")
    void creditsForEveryPhoto() {
        for (String dish : dishes) {
            String file = photoFile(dish);
            String[] row = credits.get(file);
            assertThat(row).as("CREDITS.md row for %s", file).isNotNull();
            assertThat(row[1]).as("dish of %s", file).isEqualTo(dish);
            assertThat(row[3]).as("source of %s", file).startsWith("https://");
            assertThat(row[4]).as("author of %s", file).isNotBlank();
            assertThat(row[5]).as("licence of %s", file).isNotBlank();
            assertThat(row[6]).as("download date of %s", file).matches(DATE);
            assertThat(row[7]).as("owner OK date of %s", file).matches(DATE);
        }
    }

    @Test
    @DisplayName("The menu finds each dish's own photo, never the placeholder")
    void menuUsesThePhotos() {
        DishPhotos photos = new DishPhotos();
        for (String dish : dishes) {
            assertThat(photos.url(dish)).as(dish).isEqualTo("/images/dishes/" + photoFile(dish));
        }
    }

    /** The dish's photo file name (slug + .webp or .jpg), or null when there is none. */
    private static String photoFile(String dish) {
        String slug = DishPhotos.slug(dish);
        for (String extension : new String[] {".webp", ".jpg"}) {
            if (new ClassPathResource("static/images/dishes/" + slug + extension).exists()) {
                return slug + extension;
            }
        }
        return null;
    }

    private static String text(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }
}
