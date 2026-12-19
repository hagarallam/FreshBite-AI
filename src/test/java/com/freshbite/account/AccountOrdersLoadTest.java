package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * "My orders" with 10,000 orders in the shop, 1,000 of them Sara's, against a running server and a
 * real login through the form (plan.md Performance Goals: each answer in under 1 s).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("With 10,000 orders, My orders and an order page answer in under 1 s (F7)")
class AccountOrdersLoadTest {

    private static final Duration LIMIT = Duration.ofSeconds(1);
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final String LOAD_NAME = "Load Customer";
    private static final int ALL = 10_000;
    private static final int SARAS = 1_000;

    @LocalServerPort
    private int port;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private JdbcTemplate jdbc;

    private CustomerAccount sara;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @BeforeEach
    void setUp() {
        removeLoadOrders();
        accounts.deleteAll();
        AccountFixtures people = new AccountFixtures(accounts, hasher);
        sara = people.account("sara@example.com");
        CustomerAccount other = people.account("omar@example.com");

        OffsetDateTime start = AccountOrderFixtures.PLACED.atOffset(ZoneOffset.UTC);
        List<Object[]> rows = new ArrayList<>(ALL);
        for (int i = 0; i < ALL; i++) {
            Long owner = i % 10 == 0 ? sara.getId() : (i % 10 < 5 ? other.getId() : null);
            rows.add(new Object[] {UUID.randomUUID().toString(), owner, LOAD_NAME, "+971501234567",
                "Fake address, Dubai", "NEW", "CASH", false, "65.00", start.plusSeconds(i)});
        }
        jdbc.batchUpdate("insert into customer_order (public_id, customer_id, customer_name, mobile, address,"
                + " status, payment_method, paid, total, created_at) values (?, ?, ?, ?, ?, ?, ?, ?, cast(? as decimal(9,2)), ?)",
                rows);
        jdbc.update("update customer_order set order_number = concat('FB-', case when id < 10000"
                + " then lpad(cast(id as varchar(20)), 4, '0') else cast(id as varchar(20)) end)"
                + " where customer_name = ?", LOAD_NAME);
        jdbc.update("insert into order_line (order_id, menu_item_id, item_name, unit_price, quantity)"
                + " select id, 1, 'Koshari', 65.00, 1 from customer_order where customer_name = ?", LOAD_NAME);

        assertThat(jdbc.queryForObject("select count(*) from customer_order where customer_id = ?", Long.class,
                sara.getId())).isEqualTo(SARAS);
    }

    @AfterEach
    void removeLoadOrders() {
        jdbc.update("delete from order_line where order_id in"
                + " (select id from customer_order where customer_name = ?)", LOAD_NAME);
        jdbc.update("delete from customer_order where customer_name = ?", LOAD_NAME);
    }

    @Test
    @DisplayName("Page 1, the last page (100) and one of her orders each answer in under 1 s after a real login")
    void fastEnough() throws Exception {
        String oldest = jdbc.queryForObject("select order_number from customer_order where customer_id = ?"
                + " order by created_at, id fetch first 1 rows only", String.class, sara.getId());
        login();

        assertFast("/account/orders", "Page 1 of 100");
        assertFast("/account/orders?page=100", "Page 100 of 100");
        assertFast("/account/orders/" + oldest, "Order " + oldest);
    }

    private void login() throws Exception {
        String csrf = find(CSRF, send(get("/login")).body());
        String form = "email=" + URLEncoder.encode(sara.getEmail(), StandardCharsets.UTF_8)
                + "&password=" + URLEncoder.encode(AccountFixtures.PASSWORD, StandardCharsets.UTF_8)
                + "&_csrf=" + URLEncoder.encode(csrf, StandardCharsets.UTF_8);
        HttpResponse<String> answer = send(HttpRequest.newBuilder(uri("/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build());
        assertThat(answer.statusCode()).isEqualTo(303);
    }

    private void assertFast(String path, String pageText) throws Exception {
        long start = System.nanoTime();
        HttpResponse<String> answer = send(get(path));
        Duration took = Duration.ofNanos(System.nanoTime() - start);

        assertThat(answer.statusCode()).as(path).isEqualTo(200);
        assertThat(answer.body()).as(path).contains(pageText);
        assertThat(took).as(path + " took " + took.toMillis() + " ms").isLessThan(LIMIT);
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

    private static String find(Pattern pattern, String html) {
        Matcher matcher = pattern.matcher(html);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
