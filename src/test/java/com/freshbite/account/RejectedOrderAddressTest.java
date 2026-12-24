package com.freshbite.account;

import static com.freshbite.account.AccountOrderFixtures.PLACED;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.Socket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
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
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * Order addresses that Spring Security's firewall refuses (a {@code ../} or an encoded dot) get the
 * same "Order not found." 404 page as any other miss (F7 SC-002, R-8, SEC-4). Checked against a
 * running server with raw HTTP/1.0 requests, because MockMvc does not render error pages and HTTP
 * clients and browsers clean up {@code ../} before sending.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Refused order addresses (../) show the identical \"Order not found.\" 404 page (F7)")
class RejectedOrderAddressTest {

    private static final Pattern MAIN = Pattern.compile("(?s)<main\\b.*?</main>");
    private static final Pattern TITLE = Pattern.compile("(?s)<title>.*?</title>");
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    @LocalServerPort
    private int port;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerPasswordHasher hasher;

    private CustomerAccount sara;
    private CustomerOrder saras;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        accounts.deleteAll();
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
        saras = new AccountOrderFixtures(orders).order(sara.getId(), PaymentMethod.CASH, OrderStatus.NEW, false,
                PLACED, "Sara Hassan", "+971501234567", "Villa 12, Al Wasl Road, Dubai", "Koshari", "65.00", 2,
                "Basbousa", "30.00", 1);
    }

    @Test
    @DisplayName("A logged-in customer gets the same 404 page for ../ on her order address as for an unknown number, with no order data")
    void customerOrderAddress() throws Exception {
        String cookie = logIn();
        Answer reference = raw("/account/orders/FB-9999", cookie);
        assertThat(reference.status()).isEqualTo(404);
        assertThat(reference.body()).contains(UserMessages.ORDER_NOT_FOUND);

        for (String path : new String[] {"/account/orders/../" + saras.getOrderNumber(),
                "/account/orders/%2e%2e/" + saras.getOrderNumber(),
                "/account/orders/" + saras.getOrderNumber() + "/../" + saras.getOrderNumber()}) {
            Answer answer = raw(path, cookie);

            assertThat(answer.status()).as(path).isEqualTo(404);
            assertThat(part(MAIN, answer.body())).as(path).isEqualTo(part(MAIN, reference.body()));
            assertThat(part(TITLE, answer.body())).as(path).isEqualTo(part(TITLE, reference.body()));
            assertThat(answer.body()).as(path).doesNotContain("Koshari", "Basbousa", "Villa 12", "160.00",
                    "Exception", "Whitelabel");
        }
    }

    @Test
    @DisplayName("The private order address gets the same 404 page for ../ as for an unknown link")
    void guestOrderAddress() throws Exception {
        Answer reference = raw("/orders/FB-0012", null);
        assertThat(reference.status()).isEqualTo(404);

        for (String path : new String[] {"/orders/../" + saras.getPublicId(), "/orders/%2e%2e/x"}) {
            Answer answer = raw(path, null);

            assertThat(answer.status()).as(path).isEqualTo(404);
            assertThat(part(MAIN, answer.body())).as(path).isEqualTo(part(MAIN, reference.body()));
            assertThat(answer.body()).as(path).doesNotContain("Koshari", "Villa 12");
        }
    }

    @Test
    @DisplayName("Other refused addresses keep the plain 400 answer, with no technical details")
    void otherAddressesKeep400() throws Exception {
        Answer answer = raw("/cart/../checkout", null);

        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.body()).doesNotContain("Exception", "at com.", "Whitelabel");
    }

    // ---------- helpers ----------

    private record Answer(int status, String body) {
    }

    /** Logs Sara in through the real login form and returns her session cookie. */
    private String logIn() throws Exception {
        CookieManager cookies = new CookieManager();
        HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NEVER).build();
        String loginPage = client.send(HttpRequest.newBuilder(uri("/login")).GET().build(),
                HttpResponse.BodyHandlers.ofString()).body();
        Matcher token = CSRF.matcher(loginPage);
        assertThat(token.find()).as("CSRF token on the login page").isTrue();
        String form = "email=" + encode("sara@example.com") + "&password=" + encode(AccountFixtures.PASSWORD)
                + "&_csrf=" + encode(token.group(1));
        HttpResponse<String> login = client.send(HttpRequest.newBuilder(uri("/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).as("login redirects").isBetween(300, 399);
        HttpCookie session = cookies.getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals("JSESSIONID")).findFirst().orElseThrow();
        return session.getName() + "=" + session.getValue();
    }

    /** Sends the path exactly as written (no clean-up of ../), over HTTP/1.0 so the body is not chunked. */
    private Answer raw(String path, String cookie) throws IOException {
        try (Socket socket = new Socket("localhost", port)) {
            socket.setSoTimeout(10_000);
            StringBuilder request = new StringBuilder("GET ").append(path).append(" HTTP/1.0\r\n")
                    .append("Host: localhost:").append(port).append("\r\n")
                    .append("Accept: text/html\r\n");
            if (cookie != null) {
                request.append("Cookie: ").append(cookie).append("\r\n");
            }
            request.append("\r\n");
            OutputStream out = socket.getOutputStream();
            out.write(request.toString().getBytes(StandardCharsets.US_ASCII));
            out.flush();
            InputStream in = socket.getInputStream();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            in.transferTo(bytes);
            String text = bytes.toString(StandardCharsets.UTF_8);
            int status = Integer.parseInt(text.substring(text.indexOf(' ') + 1, text.indexOf(' ') + 4));
            int start = text.indexOf("\r\n\r\n");
            String body = start < 0 ? "" : text.substring(start + 4);
            // A first visit without a cookie gets ";jsessionid=..." on its links; not what this test is about.
            return new Answer(status, body.replaceAll(";jsessionid=[0-9A-Fa-f]+", ""));
        }
    }

    private static String part(Pattern pattern, String html) {
        Matcher matcher = pattern.matcher(html);
        assertThat(matcher.find()).as(pattern.pattern()).isTrue();
        return matcher.group();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
