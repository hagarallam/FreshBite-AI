package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.freshbite.order.CustomerOrder;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

@DisplayName("Stripe Checkout adapter, against a local stand-in for Stripe (F4, research.md R1, R5)")
class StripePaymentGatewayTest {

    private static final String KEY = "sk_test_madeUpForTestsOnly";
    private static final Instant PLACED = Instant.parse("2026-12-18T10:00:00Z");
    private static final String PUBLIC_ID = "6f1c2b0e-8f2a-4c1e-9b7d-3a5e2d1c0b9a";

    /** What the stand-in answers: status code and JSON body per "METHOD path". */
    private final Map<String, Reply> replies = new LinkedHashMap<>();
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private StripePaymentGateway gateway;

    private record Reply(int status, String body, long delayMs) {
    }

    private record Request(String method, String path, Map<String, String> form) {
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", this::handle);
        server.start();
        gateway = new StripePaymentGateway(KEY, "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Nested
    @DisplayName("Opening a payment")
    class Create {

        @Test
        @DisplayName("Asks for card only, in aed, in fils (6500 × 2 + 3000 = 16000), mode=payment, expiring placed + 1860 s")
        void request() {
            replies.put("POST /v1/checkout/sessions", new Reply(200, session("cs_test_1", "unpaid", "open"), 0));

            CheckoutSession session = gateway.createCheckout(order(), "https://freshbite.test");

            assertThat(session).isEqualTo(new CheckoutSession("cs_test_1", "https://checkout.stripe.com/c/pay/cs_test_1"));
            Map<String, String> form = only("POST", "/v1/checkout/sessions").form();
            assertThat(form).containsEntry("mode", "payment")
                    .containsEntry("allowed_payment_method_types[0]", "card")
                    .containsEntry("line_items[0][price_data][currency]", "aed")
                    .containsEntry("line_items[0][price_data][unit_amount]", "6500")
                    .containsEntry("line_items[0][quantity]", "2")
                    .containsEntry("line_items[0][price_data][product_data][name]", "Koshari")
                    .containsEntry("line_items[1][price_data][currency]", "aed")
                    .containsEntry("line_items[1][price_data][unit_amount]", "3000")
                    .containsEntry("line_items[1][quantity]", "1")
                    .containsEntry("line_items[1][price_data][product_data][name]", "Basbousa")
                    // Stripe counts its 30-minute minimum from its own clock; 60 s margin (research.md R5).
                    .containsEntry("expires_at", String.valueOf(PLACED.getEpochSecond() + 1860));
            long fils = 6500L * 2 + 3000L;
            assertThat(fils).isEqualTo(16000);
        }

        @Test
        @DisplayName("Return link with {CHECKOUT_SESSION_ID}, cancel link with the public id, client_reference_id and order number")
        void links() {
            replies.put("POST /v1/checkout/sessions", new Reply(200, session("cs_test_1", "unpaid", "open"), 0));

            gateway.createCheckout(order(), "https://freshbite.test");

            Map<String, String> form = only("POST", "/v1/checkout/sessions").form();
            assertThat(form)
                    .containsEntry("success_url", "https://freshbite.test/payment/return?session_id={CHECKOUT_SESSION_ID}")
                    .containsEntry("cancel_url", "https://freshbite.test/payment/cancel?order=7")
                    .containsEntry("client_reference_id", PUBLIC_ID)
                    .containsEntry("metadata[order_number]", "FB-0007");
        }

        @Test
        @DisplayName("Sends no name, mobile or address of the customer")
        void noPersonalData() {
            replies.put("POST /v1/checkout/sessions", new Reply(200, session("cs_test_1", "unpaid", "open"), 0));

            gateway.createCheckout(order(), "https://freshbite.test");

            String everything = only("POST", "/v1/checkout/sessions").form().toString();
            assertThat(everything).doesNotContain("Mona", "0501234567", "971501234567", "Villa", "Wasl");
            assertThat(only("POST", "/v1/checkout/sessions").form().keySet())
                    .noneMatch(key -> key.startsWith("customer"));
        }

        @Test
        @DisplayName("Stripe answers 500: the payment provider is unavailable")
        void serverError() {
            replies.put("POST /v1/checkout/sessions", new Reply(500, error("api_error"), 0));

            assertThatThrownBy(() -> gateway.createCheckout(order(), "https://freshbite.test"))
                    .isInstanceOf(PaymentUnavailableException.class);
        }

        @Test
        @DisplayName("Nobody listening on the port: the payment provider is unavailable")
        void closedPort() throws IOException {
            int port;
            try (ServerSocket socket = new ServerSocket(0)) {
                port = socket.getLocalPort();
            }
            StripePaymentGateway nowhere = new StripePaymentGateway(KEY, "http://127.0.0.1:" + port);

            assertThatThrownBy(() -> nowhere.createCheckout(order(), "https://freshbite.test"))
                    .isInstanceOf(PaymentUnavailableException.class);
        }

        @Test
        @DisplayName("Stripe waits 3 s before answering: unavailable in under 2.5 s (2 s read timeout, no retries)")
        void slowAnswer() {
            replies.put("POST /v1/checkout/sessions", new Reply(200, session("cs_test_1", "unpaid", "open"), 3000));

            long start = System.nanoTime();
            assertThatThrownBy(() -> gateway.createCheckout(order(), "https://freshbite.test"))
                    .isInstanceOf(PaymentUnavailableException.class);
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;

            assertThat(elapsedMs).isLessThan(2500);
        }
    }

    @Nested
    @DisplayName("Asking about a payment")
    class Status {

        @Test
        @DisplayName("payment_status paid → PAID; open → OPEN; expired → CLOSED; no such session → CLOSED")
        void mapping() {
            replies.put("GET /v1/checkout/sessions/cs_paid", new Reply(200, session("cs_paid", "paid", "complete"), 0));
            replies.put("GET /v1/checkout/sessions/cs_open", new Reply(200, session("cs_open", "unpaid", "open"), 0));
            replies.put("GET /v1/checkout/sessions/cs_gone", new Reply(200, session("cs_gone", "unpaid", "expired"), 0));
            replies.put("GET /v1/checkout/sessions/cs_none", new Reply(404, error("invalid_request_error"), 0));

            assertThat(gateway.status("cs_paid")).isEqualTo(ProviderStatus.PAID);
            assertThat(gateway.status("cs_open")).isEqualTo(ProviderStatus.OPEN);
            assertThat(gateway.status("cs_gone")).isEqualTo(ProviderStatus.CLOSED);
            assertThat(gateway.status("cs_none")).isEqualTo(ProviderStatus.CLOSED);
        }

        @Test
        @DisplayName("Stripe answers 500 while asked: unavailable")
        void serverError() {
            replies.put("GET /v1/checkout/sessions/cs_x", new Reply(500, error("api_error"), 0));

            assertThatThrownBy(() -> gateway.status("cs_x")).isInstanceOf(PaymentUnavailableException.class);
        }
    }

    @Nested
    @DisplayName("Closing a payment page")
    class Expire {

        @Test
        @DisplayName("Closed by Stripe → CLOSED")
        void closed() {
            replies.put("POST /v1/checkout/sessions/cs_open/expire",
                    new Reply(200, session("cs_open", "unpaid", "expired"), 0));

            assertThat(gateway.expire("cs_open")).isEqualTo(ProviderStatus.CLOSED);
        }

        @Test
        @DisplayName("\"Session already complete\" and it is paid → PAID, never cancelled")
        void alreadyComplete() {
            replies.put("POST /v1/checkout/sessions/cs_paid/expire", new Reply(400, error("invalid_request_error"), 0));
            replies.put("GET /v1/checkout/sessions/cs_paid", new Reply(200, session("cs_paid", "paid", "complete"), 0));

            assertThat(gateway.expire("cs_paid")).isEqualTo(ProviderStatus.PAID);
        }

        @Test
        @DisplayName("Stripe answers 500 while closing: unavailable")
        void serverError() {
            replies.put("POST /v1/checkout/sessions/cs_x/expire", new Reply(500, error("api_error"), 0));

            assertThatThrownBy(() -> gateway.expire("cs_x")).isInstanceOf(PaymentUnavailableException.class);
        }
    }

    // ---- the stand-in ----

    private void handle(HttpExchange exchange) throws IOException {
        String key = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().getPath(), decode(body)));
        Reply reply = replies.getOrDefault(key, new Reply(404, error("invalid_request_error"), 0));
        try {
            if (reply.delayMs() > 0) {
                Thread.sleep(reply.delayMs());
            }
            byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(reply.status(), bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        } catch (InterruptedException | IOException e) {
            Thread.currentThread().interrupt();
        } finally {
            exchange.close();
        }
    }

    private Request only(String method, String path) {
        List<Request> matching = requests.stream()
                .filter(r -> r.method().equals(method) && r.path().equals(path)).toList();
        assertThat(matching).hasSize(1);
        return matching.getFirst();
    }

    private static Map<String, String> decode(String body) {
        Map<String, String> form = new LinkedHashMap<>();
        if (body.isEmpty()) {
            return form;
        }
        for (String pair : body.split("&")) {
            int eq = pair.indexOf('=');
            String name = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String value = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            form.put(name, value);
        }
        return form;
    }

    private static String session(String id, String paymentStatus, String status) {
        return """
                {"id":"%s","object":"checkout.session","url":"https://checkout.stripe.com/c/pay/%s",
                 "payment_status":"%s","status":"%s"}""".formatted(id, id, paymentStatus, status);
    }

    private static String error(String type) {
        return """
                {"error":{"type":"%s","message":"made-up test error"}}""".formatted(type);
    }

    private static CustomerOrder order() {
        CustomerOrder order = new CustomerOrder(PUBLIC_ID, "Mona Ahmed", "+971501234567",
                "Villa 12, Al Wasl Road, Dubai", PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, PLACED);
        order.addLine(1L, "Koshari", new BigDecimal("65.00"), 2);
        order.addLine(2L, "Basbousa", new BigDecimal("30.00"), 1);
        ReflectionTestUtils.setField(order, "id", 7L);
        ReflectionTestUtils.setField(order, "orderNumber", "FB-0007");
        return order;
    }
}
