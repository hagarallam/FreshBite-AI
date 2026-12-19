package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * cart.js follows the server's {@code redirect} answer (research.md R5): while a customer must choose a
 * new password, a background cart change gets 409 {@code {"redirect": "/account/new-password"}}.
 */
@DisplayName("cart.js goes where the server's redirect answer says, like checkout.js (F6)")
class CartScriptTest {

    @Test
    @DisplayName("A JSON answer with redirect sends the browser there and the cart is not redrawn")
    void followsRedirect() throws IOException {
        String js = resource("static/js/cart.js");

        assertThat(js).contains("answer.redirect", "window.location.assign(answer.redirect)")
                .doesNotContain("location.hash").doesNotContain("innerHTML");
        int read = js.indexOf("response.json()");
        int follow = js.indexOf("window.location.assign(answer.redirect)");
        assertThat(read).isPositive();
        assertThat(follow).isGreaterThan(read);
    }

    @Test
    @DisplayName("checkout.js already follows the same redirect answer")
    void checkoutAlreadyDoes() throws IOException {
        assertThat(resource("static/js/checkout.js")).contains("window.location.assign(answer.redirect)");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
