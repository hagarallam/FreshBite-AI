package com.freshbite.photo;

import java.io.IOException;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.servlet.http.HttpServletResponse;

/**
 * The public photo address {@code GET /dish-photos/{dishId}?v=} (specs/008 contracts/admin-dish-routes.md
 * "Serving a photo"; research.md R9). With the current version the photo may be kept for a year,
 * because a new photo always gets a new address; otherwise the browser checks again each time. Only
 * the stored JPEG is sent; the id must be 1 to 18 digits.
 */
@Controller
public class DishPhotoController {

    private static final Pattern DISH_ID = Pattern.compile("[0-9]{1,18}");
    private static final String CACHE_FOR_A_YEAR = "public, max-age=31536000, immutable";

    private final DishPhotoService photos;

    public DishPhotoController(DishPhotoService photos) {
        this.photos = photos;
    }

    @GetMapping("/dish-photos/{dishId}")
    public ResponseEntity<byte[]> photo(@PathVariable String dishId,
            @RequestParam(name = "v", required = false) String v, HttpServletResponse response) throws IOException {
        if (!DISH_ID.matcher(dishId).matches()) {
            return notFound(response);
        }
        long id = Long.parseLong(dishId);
        OptionalLong version = photos.version(id);
        Optional<byte[]> jpeg = photos.read(id);
        if (version.isEmpty() || jpeg.isEmpty()) {
            return notFound(response);
        }
        boolean current = String.valueOf(version.getAsLong()).equals(v);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .header(HttpHeaders.CACHE_CONTROL, current ? CACHE_FOR_A_YEAR : "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .body(jpeg.get());
    }

    /** The friendly 404 page (SEC-7). */
    private static ResponseEntity<byte[]> notFound(HttpServletResponse response) throws IOException {
        response.sendError(HttpStatus.NOT_FOUND.value());
        return null;
    }
}
