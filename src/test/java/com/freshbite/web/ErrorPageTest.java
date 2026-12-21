package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * Error pages are checked against a running server: MockMvc does not render the server's error
 * pages (tasks.md T011).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Error pages are friendly and never show technical details (SEC-7, FR-020)")
class ErrorPageTest {

    private static final String[] TECHNICAL_TEXT = {"Exception", "at com.", "SQL", "Whitelabel"};

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    @Test
    @DisplayName("A page that does not exist shows the friendly 'Page not found' page")
    void notFoundPage() throws Exception {
        HttpResponse<String> response = get("/test-errors/404");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body())
                .contains("Page not found")
                .contains("We couldn't find that page.")
                .contains("Back to the menu");
        assertFriendly(response.body());
    }

    @Test
    @DisplayName("An unexpected error shows the friendly 'Something went wrong' page")
    void serverErrorPage() throws Exception {
        HttpResponse<String> response = get("/test-errors/500");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body())
                .contains("Something went wrong")
                .contains("Please try again in a moment.")
                .contains("Back to the menu");
        assertFriendly(response.body());
    }

    @Test
    @DisplayName("An address that does not exist shows the friendly 'Page not found' page, never 200")
    void unknownAddressIsNotFound() throws Exception {
        HttpResponse<String> response = get("/secret");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("Page not found");
        assertFriendly(response.body());
    }

    @Test
    @DisplayName("Every error page has a friendly picture, a pill 'Back to the menu' button and a target for the skip link")
    void errorPagesAreStyled() throws Exception {
        for (String path : new String[] {"/test-errors/404", "/test-errors/500", "/secret"}) {
            String body = get(path).body();

            assertThat(body).as(path)
                    .contains("<main id=\"main\" class=\"error-page\">")
                    .contains("src=\"/images/placeholders/error-plate.svg\" alt=\"\"")
                    .contains("<a class=\"btn btn--primary\" href=\"/\">Back to the menu</a>")
                    .doesNotContain("class=\"button\"");
        }
    }

    private void assertFriendly(String body) {
        assertThat(body).doesNotContain(TECHNICAL_TEXT);
        assertThat(body).contains("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">");
        assertThat(body).contains("<html lang=\"en\">");
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "text/html")
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    /** Test-only pages that throw, reachable only in this test. Nothing in src/main changes. */
    @TestConfiguration
    static class ErrorTriggerConfig {

        @Bean
        ErrorTriggerController errorTriggerController() {
            return new ErrorTriggerController();
        }
    }

    @Controller
    static class ErrorTriggerController {

        @GetMapping("/test-errors/404")
        String notFound() {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        @GetMapping("/test-errors/500")
        String serverError() {
            throw new IllegalStateException("test failure with SQL select * from menu_item");
        }
    }
}
