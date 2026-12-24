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
import java.time.Instant;
import java.time.LocalDate;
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

import com.freshbite.common.DubaiTime;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * A 366-day report with 10,000 counted orders (about 30,000 lines) and 1,000 orders that do not
 * count, against a running server after a real staff login (F8 FR-034, SC-001, PERF-3;
 * specs/005-sales-reports tasks.md T040). The page and each CSV must answer in under 3 s.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("A 366-day report with 10,000 orders: the page and both CSV files each answer in under 3 s (F8)")
class SalesReportLoadTest {

    private static final Duration LIMIT = Duration.ofSeconds(3);
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final LocalDate FROM = LocalDate.of(2025, 12, 20);
    private static final LocalDate TO = LocalDate.of(2026, 12, 20); // 366 days
    private static final int COUNTED = 10_000;
    private static final int NOT_COUNTED = 1_000;
    private static final String RANGE = "?from=" + FROM + "&to=" + TO;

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
        List<MenuItem> menu = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            menu.add(dishes.save(new MenuItem("Fake dish " + i, "Fake description", Category.MAINS,
                    new BigDecimal("10.00").add(BigDecimal.valueOf(i * 5L)), 50, true)));
        }
        Instant start = FROM.atStartOfDay(DubaiTime.ZONE).toInstant();
        long spreadSeconds = Duration.ofDays(366).toSeconds() - 1;
        int total = COUNTED + NOT_COUNTED;
        List<CustomerOrder> batch = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            Instant placed = start.plusSeconds(spreadSeconds * i / total);
            boolean counted = i % 11 != 0 || i / 11 >= NOT_COUNTED;
            CustomerOrder order = counted ? countedOrder(i, placed) : notCounted(i, placed);
            for (int l = 0; l < 3; l++) {
                MenuItem dish = menu.get((i + l * 5) % menu.size());
                order.addLine(dish.getId(), dish.getName(), dish.getPrice(), 1 + (i + l) % 3);
            }
            batch.add(order);
            if (batch.size() == 500 || i == total - 1) {
                orders.saveAll(batch);
                batch.clear();
            }
        }
    }

    private static CustomerOrder countedOrder(int i, Instant placed) {
        PaymentMethod method = i % 3 == 0 ? PaymentMethod.CARD : PaymentMethod.CASH;
        CustomerOrder order = new CustomerOrder(OrderService.newPublicId(), "Fake Customer", "+971501234567",
                "Fake address, Dubai", method, OrderStatus.NEW, placed);
        if (method == PaymentMethod.CARD) {
            order.markPaid();
        }
        return order;
    }

    private static CustomerOrder notCounted(int i, Instant placed) {
        OrderStatus status = i % 2 == 0 ? OrderStatus.CANCELLED : OrderStatus.AWAITING_PAYMENT;
        PaymentMethod method = status == OrderStatus.AWAITING_PAYMENT ? PaymentMethod.CARD : PaymentMethod.CASH;
        return new CustomerOrder(OrderService.newPublicId(), "Fake Customer", "+971501234567",
                "Fake address, Dubai", method, status, placed);
    }

    @Test
    @DisplayName("After a real login, the 366-day page, the daily CSV and the top-dishes CSV each answer in under 3 s")
    void fastEnough() throws Exception {
        assertThat(orders.count()).isEqualTo(COUNTED + NOT_COUNTED);
        login();
        // A running server has already drawn the page once; this warms up the template, not the data.
        assertThat(send(get("/admin/reports")).statusCode()).isEqualTo(200);

        String page = assertFast("/admin/reports" + RANGE);
        assertThat(page).contains("20 Dec 2025 to 20 Dec 2026").doesNotContain("No sales in this period.");
        assertThat(page).containsPattern("data-report-total>\\s*<th scope=\"row\">Total</th>\\s*<td class=\"report-num\">10000</td>");

        String daily = assertFast("/admin/reports/daily-sales.csv" + RANGE);
        assertThat(daily.split("\r\n")).hasSize(367);
        String top = assertFast("/admin/reports/top-dishes.csv" + RANGE);
        assertThat(top.split("\r\n")).hasSize(11);
    }

    private void login() throws Exception {
        String csrf = find(send(get("/admin/login")).body());
        String form = "username=admin&password=" + URLEncoder.encode(AdminLoginTest.PASSWORD, StandardCharsets.UTF_8)
                + "&_csrf=" + URLEncoder.encode(csrf, StandardCharsets.UTF_8);
        HttpResponse<String> answer = send(HttpRequest.newBuilder(uri("/admin/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build());
        assertThat(answer.statusCode()).isEqualTo(303);
    }

    private String assertFast(String path) throws Exception {
        long start = System.nanoTime();
        HttpResponse<String> answer = send(get(path));
        Duration took = Duration.ofNanos(System.nanoTime() - start);

        System.out.println("F8 load test: " + path + " took " + took.toMillis() + " ms");
        assertThat(answer.statusCode()).as(path).isEqualTo(200);
        assertThat(took).as(path + " took " + took.toMillis() + " ms").isLessThan(LIMIT);
        return answer.body();
    }

    private HttpRequest get(String path) {
        return HttpRequest.newBuilder(uri(path)).GET().build();
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static String find(String html) {
        Matcher matcher = CSRF.matcher(html);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
