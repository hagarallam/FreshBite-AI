package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * The staff list with 2,000 orders, against a running server and a real login through the form
 * (plan.md Performance Goals: each answer in under 1 s).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("With 2,000 orders, the first page, the last page and the new-orders check each answer in under 1 s (F5)")
class AdminOrderListLoadTest {

    private static final Duration LIMIT = Duration.ofSeconds(1);
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    @LocalServerPort
    private int port;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private StaffLoginGuard guard;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @BeforeEach
    void setUp() {
        guard.reset();
        orders.deleteAll();
        dishes.deleteAll();
        MenuItem koshari = dishes.save(new MenuItem("Koshari", "Fake description", Category.MAINS,
                new BigDecimal("65.00"), 50, true));
        for (int batch = 0; batch < 10; batch++) {
            List<CustomerOrder> saved = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                CustomerOrder order = new CustomerOrder(OrderService.newPublicId(), "Fake Customer", "+971501234567",
                        "Fake address, Dubai", PaymentMethod.CASH, OrderStatus.NEW,
                        StaffFixtures.T0.plusSeconds(batch * 200L + i));
                order.addLine(koshari.getId(), "Koshari", new BigDecimal("65.00"), 1);
                saved.add(order);
            }
            saved = orders.saveAll(saved);
            saved.forEach(CustomerOrder::assignOrderNumber);
            orders.saveAll(saved);
        }
    }

    @Test
    @DisplayName("Page 1, the last page (100) and the check each answer in under 1 s after a real login")
    void fastEnough() throws Exception {
        login();

        assertFast("/admin/orders", false);
        assertFast("/admin/orders?page=100", false);
        assertFast("/admin/orders/check?seen=2000", true);
    }

    private void login() throws Exception {
        String csrf = find(CSRF, send(get("/admin/login", false)).body());
        String form = "username=admin&password=" + URLEncoder.encode(AdminLoginTest.PASSWORD, StandardCharsets.UTF_8)
                + "&_csrf=" + URLEncoder.encode(csrf, StandardCharsets.UTF_8);
        HttpResponse<String> answer = send(HttpRequest.newBuilder(uri("/admin/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build());
        assertThat(answer.statusCode()).isEqualTo(303);
        assertThat(answer.headers().firstValue("Location")).contains("/admin/orders");
    }

    private void assertFast(String path, boolean fetch) throws Exception {
        long start = System.nanoTime();
        HttpResponse<String> answer = send(get(path, fetch));
        Duration took = Duration.ofNanos(System.nanoTime() - start);

        assertThat(answer.statusCode()).as(path).isEqualTo(200);
        assertThat(took).as(path + " took " + took.toMillis() + " ms").isLessThan(LIMIT);
        if (!fetch) {
            assertThat(answer.body()).as(path).contains("Page ").contains(" of 100");
        }
    }

    private HttpRequest get(String path, boolean fetch) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).GET();
        if (fetch) {
            builder.header("X-Requested-With", "fetch");
        }
        return builder.build();
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static String find(Pattern pattern, String html) {
        Matcher matcher = pattern.matcher(html);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
