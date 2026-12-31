package com.freshbite.menu;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Finds the sample photo of a dish (UI-11): static/images/dishes/{slug}.webp or .jpg, where the
 * slug is the dish name in lower case with dashes ("Molokhia with Rice" -> molokhia-with-rice).
 * When there is no photo, pages show a branded placeholder for the dish's category instead.
 * Used from templates as {@code @dishPhotos}. Presentation only: no business rule here.
 */
@Component("dishPhotos")
public class DishPhotos {

    private static final String[] EXTENSIONS = {".webp", ".jpg"};

    private final Map<String, String> cache = new ConcurrentHashMap<>();

    /** URL of the dish's photo, or an empty string when it has none. */
    public String url(String dishName) {
        return cache.computeIfAbsent(slug(dishName), DishPhotos::find);
    }

    /**
     * The photo a page shows (specs/008 data-model.md "Which photo a page shows"): the uploaded photo
     * when there is one, else the sample photo, else "" (the page then shows the category placeholder).
     */
    public String resolve(String uploadedUrl, String dishName) {
        return uploadedUrl != null ? uploadedUrl : url(dishName);
    }

    /** URL of the branded placeholder for a category name such as "Mains". */
    public String placeholder(String categoryName) {
        String category = categoryName == null ? "" : categoryName.toLowerCase(Locale.ROOT);
        return switch (category) {
            case "sandwiches", "desserts", "drinks" -> "/images/placeholders/" + category + ".svg";
            default -> "/images/placeholders/mains.svg";
        };
    }

    static String slug(String name) {
        String plain = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    private static String find(String slug) {
        for (String extension : EXTENSIONS) {
            if (!slug.isEmpty() && new ClassPathResource("static/images/dishes/" + slug + extension).exists()) {
                return "/images/dishes/" + slug + extension;
            }
        }
        return "";
    }
}
