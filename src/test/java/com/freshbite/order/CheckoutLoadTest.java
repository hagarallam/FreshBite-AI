package com.freshbite.order;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.payment.FakeGatewayConfig;
import com.freshbite.payment.FakePaymentGateway;

/** Against a running server, like a browser: cookies, the CSRF token and the one-time token from the pages. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(FakeGatewayConfig.class)
@ActiveProfiles("test")
@DisplayName("Placing an order answers in under 3 seconds (PERF-2, SC-002)")
class CheckoutLoadTest {

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    /** Every browser here logs in as this customer: checkout needs a login (C-4). */
    private static final String EMAIL = "load@example.com";

    private static final Duration LIMIT = Duration.ofSeconds(3);
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final Pattern TOKEN = Pattern.compile("name=\"checkoutToken\" value=\"([^\"]+)\"");

    @LocalServerPort
    private int port;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        if (!accounts.existsByEmail(EMAIL)) {
            new AccountFixtures(accounts, hasher).account(EMAIL);
        }
    }

    @Test
    @DisplayName("One cash order placed end to end (add, checkout, Place order, order page) answers in under 3 s")
    void oneOrder() throws Exception {
        MenuItem koshari = save("Koshari");
        Customer customer = new Customer();
        customer.logIn();
        customer.add(koshari);
        customer.openCheckout();

        long start = System.nanoTime();
        HttpResponse<String> placed = customer.placeOrder();
        HttpResponse<String> orderPage = customer.get(placed.headers().firstValue("Location").orElseThrow());
        Duration took = Duration.ofNanos(System.nanoTime() - start);

        assertThat(placed.statusCode()).isEqualTo(303);
        assertThat(orderPage.statusCode()).isEqualTo(200);
        assertThat(orderPage.body()).contains("65.00 AED");
        assertThat(took).isLessThan(LIMIT);
    }

    @Test
    @DisplayName("One card order (F4, with the test payment provider) answers in under 3 s with 303 to the payment page")
    void oneCardOrder() throws Exception {
        MenuItem koshari = save("Koshari");
        Customer customer = new Customer();
        customer.logIn();
        customer.add(koshari);
        customer.openCheckout();

        long start = System.nanoTime();
        HttpResponse<String> placed = customer.placeOrder("CARD");
        Duration took = Duration.ofNanos(System.nanoTime() - start);

        assertThat(placed.statusCode()).isEqualTo(303);
        assertThat(placed.headers().firstValue("Location").orElseThrow()).startsWith(FakePaymentGateway.REDIRECT_PREFIX);
        assertThat(took).isLessThan(LIMIT);
    }

    @Test
    @DisplayName("The session cookie is HttpOnly and SameSite=Lax, so the provider's return link still finds it (research.md R12)")
    void sessionCookie() throws Exception {
        Customer customer = new Customer();

        // The session a customer checks out in is the one their login starts (new id at login).
        HttpResponse<String> page = customer.logIn();

        String cookie = page.headers().allValues("Set-Cookie").stream()
                .filter(value -> value.startsWith("JSESSIONID=")).findFirst().orElseThrow();
        assertThat(cookie).contains("SameSite=Lax").containsIgnoringCase("HttpOnly");
    }

    @Test
    @DisplayName("20 customers placing cash orders for different dishes at the same time each get an answer in under 3 s")
    void twentyAtOnce() throws Exception {
        List<Customer> customers = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Customer customer = new Customer();
            customer.logIn();
            customer.add(save("Dish " + i));
            customer.openCheckout();
            customers.add(customer);
        }

        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(customers.size());
        try {
            List<Future<Duration>> answers = new ArrayList<>();
            for (Customer customer : customers) {
                answers.add(pool.submit(() -> {
                    go.await();
                    long start = System.nanoTime();
                    HttpResponse<String> placed = customer.placeOrder();
                    assertThat(placed.statusCode()).isEqualTo(303);
                    return Duration.ofNanos(System.nanoTime() - start);
                }));
            }
            go.countDown();
            for (Future<Duration> answer : answers) {
                assertThat(answer.get(30, TimeUnit.SECONDS)).isLessThan(LIMIT);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(orders.count()).isEqualTo(20);
    }

    private MenuItem save(String name) {
        return dishes.save(new MenuItem(name, "Fake description of " + name, Category.MAINS, new BigDecimal("65.00"), 5,
                true));
    }

    /** One browser: its own cookie jar (session), CSRF token and checkout token. */
    private final class Customer {

        private final HttpClient client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        private String csrf;
        private String checkoutToken;

        /** Logs in through the real login form; the server answers 303 back to checkout. */
        HttpResponse<String> logIn() throws Exception {
            csrf = find(CSRF, get("/login?from=/checkout").body());
            HttpResponse<String> loggedIn = post("/login",
                    Map.of("email", EMAIL, "password", AccountFixtures.PASSWORD, "from", "/checkout"));
            assertThat(loggedIn.statusCode()).isEqualTo(303);
            assertThat(loggedIn.headers().firstValue("Location").orElseThrow()).endsWith("/checkout");
            return loggedIn;
        }

        void add(MenuItem dish) throws Exception {
            csrf = find(CSRF, get("/").body());
            HttpResponse<String> added = post("/cart/add", Map.of("dishId", dish.getId().toString()));
            assertThat(added.statusCode()).isEqualTo(303);
        }

        void openCheckout() throws Exception {
            String html = get("/checkout").body();
            csrf = find(CSRF, html);
            checkoutToken = find(TOKEN, html);
        }

        HttpResponse<String> placeOrder() throws Exception {
            return placeOrder("CASH");
        }

        HttpResponse<String> placeOrder(String paymentMethod) throws Exception {
            Map<String, String> form = new LinkedHashMap<>();
            form.put("checkoutToken", checkoutToken);
            form.put("name", "Mona Ahmed");
            form.put("mobile", "0501234567");
            form.put("address", "Villa 12, Al Wasl Road, Dubai");
            form.put("paymentMethod", paymentMethod);
            return post("/checkout", form);
        }

        HttpResponse<String> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(uri(path)).header("Accept", "text/html").GET().build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        private HttpResponse<String> post(String path, Map<String, String> fields) throws Exception {
            Map<String, String> all = new LinkedHashMap<>(fields);
            all.put("_csrf", csrf);
            String body = all.entrySet().stream()
                    .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                    .collect(Collectors.joining("&"));
            return client.send(HttpRequest.newBuilder(uri(path))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .header("Accept", "text/html")
                            .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        private URI uri(String path) {
            return URI.create(path.startsWith("http") ? path : "http://localhost:" + port + path);
        }
    }

    private static String find(Pattern pattern, String html) {
        Matcher matcher = pattern.matcher(html);
        assertThat(matcher.find()).as("%s on the page", pattern).isTrue();
        return matcher.group(1);
    }
}
