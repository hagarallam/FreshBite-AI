package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * Order addresses that Spring Security's firewall refuses (a {@code ../} or an encoded dot) get the
 * same "Order not found." 404 page as any other miss (R-8, SEC-4). Checked against a
 * running server with raw HTTP/1.0 requests, because MockMvc does not render error pages and HTTP
 * clients and browsers clean up {@code ../} before sending.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Refused order addresses (../) show the identical \"Order not found.\" 404 page")
class RejectedOrderAddressTest {

    private static final Pattern MAIN = Pattern.compile("(?s)<main\\b.*?</main>");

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
        CustomerOrder order = new CustomerOrder(OrderService.newPublicId(), "Sara Hassan", "+971501234567",
                "Villa 12, Al Wasl Road, Dubai", PaymentMethod.CASH, OrderStatus.NEW,
                Instant.parse("2026-12-18T09:30:00Z"));
        order.addLine(1L, "Koshari", new BigDecimal("65.00"), 2);
        order.addLine(2L, "Basbousa", new BigDecimal("30.00"), 1);
        order.linkToCustomer(sara.getId());
        order = orders.saveAndFlush(order);
        order.assignOrderNumber();
        saras = orders.saveAndFlush(order);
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
}
