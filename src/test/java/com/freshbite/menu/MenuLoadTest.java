package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.freshbite.photo.DishPhotoProcessor;
import com.freshbite.photo.DishPhotoService;
import com.freshbite.photo.PhotoCheck;
import com.freshbite.photo.PhotoFolder;
import com.freshbite.support.PhotoFolderTestSupport;
import com.freshbite.support.TestPhotos;

/**
 * PERF-1 / SC-001. Uses the default profile, so the menu holds the sample dishes from data.sql.
 * Plain JDK HttpClient: no extra library. Feature 008: the speed check also runs with a few
 * dishes that have uploaded photos (specs/008 T043).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DisplayName("Menu speed (PERF-1)")
class MenuLoadTest {

    private static final int SHOPPERS = 50;
    private static final Duration LIMIT = Duration.ofSeconds(2);

    @LocalServerPort
    private int port;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private DishPhotoService photos;

    @Autowired
    private PhotoFolder folder;

    @Test
    @DisplayName("With 50 shoppers at once, every menu request answers in under 2 seconds")
    void fiftyShoppersAtOnce() throws Exception {
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            check(client);
        }
    }

    @Test
    @DisplayName("With uploaded photos on a few dishes, 50 shoppers at once still get the menu in under 2 seconds")
    void fiftyShoppersWithUploadedPhotos() throws Exception {
        byte[] jpeg = ((PhotoCheck.Accepted) new DishPhotoProcessor().process(TestPhotos.smallJpeg())).jpeg();
        List<MenuItem> some = dishes.findByActiveTrueOrderByNameAsc().subList(0, 5);
        try {
            for (MenuItem dish : some) {
                photos.save(dish.getId(), jpeg);
            }
            try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
                check(client);
                String menu = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/"))
                        .GET().build(), HttpResponse.BodyHandlers.ofString()).body();
                assertThat(menu).contains("/dish-photos/" + some.get(0).getId() + "?v=");
            }
        } finally {
            PhotoFolderTestSupport.clear(folder.path());
            photos.loadIndex();
        }
    }

    @Test
    @DisplayName("Over a real connection the whole sample menu arrives (26 Add forms), each with a CSRF token")
    void wholePageArrives() throws Exception {
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/?q=a"))
                    .header("Accept", "text/html").timeout(Duration.ofSeconds(30)).GET().build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(200);
            String html = response.body();
            assertThat(html).contains("</html>");
            int forms = html.split("data-cart-form=\"add\"", -1).length - 1;
            assertThat(forms).as("27 visible sample dishes, Hawawshi sold out").isEqualTo(26);
            assertThat(html.split("name=\"_csrf\"", -1).length - 1).isGreaterThanOrEqualTo(forms);
        }
    }

    private void check(HttpClient client) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/"))
                .header("Accept", "text/html")
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();

        // Warm-up: the first request also starts the template engine.
        assertThat(client.send(request, HttpResponse.BodyHandlers.ofString()).body()).contains("Koshari");

        CountDownLatch startTogether = new CountDownLatch(1);
        List<Future<Result>> results = new ArrayList<>();
        try (ExecutorService shoppers = Executors.newFixedThreadPool(SHOPPERS)) {
            for (int i = 0; i < SHOPPERS; i++) {
                results.add(shoppers.submit(() -> {
                    startTogether.await();
                    long start = System.nanoTime();
                    HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                    Duration took = Duration.ofNanos(System.nanoTime() - start);
                    return new Result(response.statusCode(), response.body().contains("Koshari"), took);
                }));
            }
            startTogether.countDown();

            for (Future<Result> future : results) {
                Result result = future.get();
                assertThat(result.status()).isEqualTo(200);
                assertThat(result.showsMenu()).isTrue();
                assertThat(result.took()).isLessThan(LIMIT);
            }
        }
    }

    private record Result(int status, boolean showsMenu, Duration took) {
    }
}
