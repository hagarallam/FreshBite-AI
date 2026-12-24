package com.freshbite.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.PropertiesPropertySourceLoader;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Lab 6.4: the app listens on the port the cloud provider gives in PORT, and on 8080 without it. */
@DisplayName("The port: PORT from the provider, 8080 when it is not set")
class PortSettingTest {

    private static PropertySourcesPropertyResolver applicationProperties(MockPropertySource extra) throws IOException {
        MutablePropertySources sources = new MutablePropertySources();
        sources.addFirst(extra);
        new PropertiesPropertySourceLoader().load("application", new ClassPathResource("application.properties"))
                .forEach(sources::addLast);
        return new PropertySourcesPropertyResolver(sources);
    }

    @Test
    @DisplayName("Without PORT the server port is 8080")
    void defaultPort() throws IOException {
        assertThat(applicationProperties(new MockPropertySource()).getProperty("server.port")).isEqualTo("8080");
    }

    @Test
    @DisplayName("With PORT=5000 the server port is 5000")
    void portFromEnvironment() throws IOException {
        assertThat(applicationProperties(new MockPropertySource().withProperty("PORT", "5000"))
                .getProperty("server.port")).isEqualTo("5000");
    }

    /** A real server started with PORT set to a free port listens exactly there. */
    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
    @ActiveProfiles("test")
    @DisplayName("A running server")
    class RunningServer {

        private static final int FREE_PORT = freePort();

        @DynamicPropertySource
        static void port(DynamicPropertyRegistry registry) {
            registry.add("PORT", () -> FREE_PORT);
        }

        @LocalServerPort
        private int port;

        @Test
        @DisplayName("listens on the port given in PORT, and its health check answers there")
        void listensOnPort() throws Exception {
            assertThat(port).isEqualTo(FREE_PORT);

            HttpResponse<String> response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                    URI.create("http://localhost:" + FREE_PORT + "/actuator/health")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
        }

        private static int freePort() {
            try (ServerSocket socket = new ServerSocket(0)) {
                return socket.getLocalPort();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
