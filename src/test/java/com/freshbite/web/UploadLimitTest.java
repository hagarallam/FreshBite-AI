package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.photo.DishPhotoService;
import com.freshbite.photo.PhotoFolder;
import com.freshbite.support.PhotoFolderTestSupport;
import com.freshbite.support.TestPhotos;

/**
 * Upload sizes over a real connection (specs/008 research.md R6, User Story 3): the size limits are
 * checked before any controller runs, so these go through Tomcat, a real staff login and the
 * {@code _csrf} token in the multipart body. Every answer is friendly: never a 500, a stack trace or
 * the 403 page.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Upload sizes: 10 MB message up to 20 MB, \"Photo too large\" page above 21 MB, never a technical error (F5)")
class UploadLimitTest {

    private static final String STAFF_PASSWORD = "test-staff-password-not-real";
    private static final int MB = 1024 * 1024;
    private static final Pattern TOKEN = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    @LocalServerPort
    private int port;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private DishPhotoService photos;

    @Autowired
    private PhotoFolder folder;

    private MenuItem koshari;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();
        koshari = dishes.save(new MenuItem("Koshari", "Fake description", Category.MAINS, new BigDecimal("65.00"),
                10, true));
    }

    private HttpClient client() {
        return HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(10)).build();
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private String token(HttpClient client, String path) throws Exception {
        String html = client.send(HttpRequest.newBuilder(uri(path)).GET().build(),
                HttpResponse.BodyHandlers.ofString()).body();
        Matcher token = TOKEN.matcher(html);
        assertThat(token.find()).as("CSRF token on " + path).isTrue();
        return token.group(1);
    }

    /** A logged-in staff browser. */
    private HttpClient staff() throws Exception {
        HttpClient client = client();
        String token = token(client, "/admin/login");
        String form = "username=admin&password=" + STAFF_PASSWORD + "&_csrf=" + token;
        HttpResponse<String> login = client.send(HttpRequest.newBuilder(uri("/admin/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isBetween(300, 399);
        assertThat(login.headers().firstValue("Location").orElse("")).endsWith("/admin/orders");
        return client;
    }

    private static Map<String, String> newDish(String token) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("_csrf", token);
        fields.put("name", "Hawawshi with Cheese");
        fields.put("description", "Fake baked bread with meat and cheese");
        fields.put("category", "SANDWICHES");
        fields.put("portion", "SANDWICH");
        fields.put("price", "38.50");
        fields.put("stock", "20");
        fields.put("visible", "on");
        return fields;
    }

    private HttpResponse<String> send(HttpClient client, String path, Map<String, String> fields, byte[] photo)
            throws Exception {
        String boundary = "FakeBoundary" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (Map.Entry<String, String> field : fields.entrySet()) {
            body.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + field.getKey()
                    + "\"\r\n\r\n" + field.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        body.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"big.jpg\""
                + "\r\nContent-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.writeBytes(photo);
        body.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return client.send(HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("Accept", "text/html")                 // as a browser sends a form
                .timeout(Duration.ofSeconds(60))
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    /** A real JPEG start, padded with zero bytes to the given size. */
    private static byte[] photoOf(int bytes) {
        return Arrays.copyOf(TestPhotos.smallJpeg(), bytes);
    }

    private static void noTechnicalDetails(String body) {
        assertThat(body).doesNotContain("Exception").doesNotContain("at org.").doesNotContain("at com.")
                .doesNotContain("Whitelabel");
    }

    @Test
    @DisplayName("A 15 MB photo on the add form: the form again with \"The photo must be 10 MB or smaller.\", no dish added")
    void fifteenMegabytesOnTheAddForm() throws Exception {
        HttpClient staff = staff();

        HttpResponse<String> answer = send(staff, "/admin/dishes/new", newDish(token(staff, "/admin/dishes/new")),
                photoOf(15 * MB));

        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(answer.body()).contains(UserMessages.PHOTO_TOO_LARGE).contains("value=\"Hawawshi with Cheese\"");
        assertThat(dishes.count()).isEqualTo(1);
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("A 15 MB photo on a dish card: Dishes again with the message under that card, nothing stored")
    void fifteenMegabytesOnACard() throws Exception {
        HttpClient staff = staff();

        HttpResponse<String> answer = send(staff, "/admin/dishes/" + koshari.getId() + "/photo",
                Map.of("_csrf", token(staff, "/admin/dishes")), photoOf(15 * MB));

        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(answer.body()).contains("data-field-error=\"photo\">" + UserMessages.PHOTO_TOO_LARGE + "</p>");
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("A file just over 20 MB (the request under 21 MB): a friendly answer with the 10 MB message, never a 500")
    void justOverTwentyMegabytes() throws Exception {
        HttpClient staff = staff();

        HttpResponse<String> answer = send(staff, "/admin/dishes/new", newDish(token(staff, "/admin/dishes/new")),
                photoOf(20 * MB + 100 * 1024));

        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(answer.body()).contains(UserMessages.PHOTO_TOO_LARGE);
        noTechnicalDetails(answer.body());
        assertThat(dishes.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("A 22 MB request from staff: 413 and the \"Photo too large\" page with \"Back to Dishes\", not the 403 page")
    void twentyTwoMegabytesFromStaff() throws Exception {
        HttpClient staff = staff();

        HttpResponse<String> answer = send(staff, "/admin/dishes/new", newDish(token(staff, "/admin/dishes/new")),
                photoOf(22 * MB));

        assertThat(answer.statusCode()).isEqualTo(413);
        assertThat(answer.body()).contains("Photo too large").contains(UserMessages.PHOTO_TOO_LARGE)
                .contains("href=\"/admin/dishes\"").contains("Back to Dishes");
        noTechnicalDetails(answer.body());
        assertThat(dishes.count()).isEqualTo(1);
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("A 22 MB request from a visitor: also 413, and nothing is stored")
    void twentyTwoMegabytesFromAVisitor() throws Exception {
        HttpResponse<String> answer = send(client(), "/admin/dishes/" + koshari.getId() + "/photo",
                Map.of("_csrf", "fake-token"), photoOf(22 * MB));

        assertThat(answer.statusCode()).isEqualTo(413);
        noTechnicalDetails(answer.body());
        assertThat(dishes.count()).isEqualTo(1);
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }
}
