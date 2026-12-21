package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * checkout.js and the login rule (US4, research.md R3): a background "Place order" from a browser
 * that is no longer logged in gets 401 with no body, and the script then opens the login page that
 * comes back to checkout. Same approach as {@link CartScriptTest}.
 */
@DisplayName("checkout.js sends a visitor whose order needs a login to the login page and back (US4)")
class CheckoutScriptTest {

    @Test
    @DisplayName("A 401 answer goes to /login?from=/checkout with location.assign, before any other answer is read")
    void unauthorizedGoesToLogin() throws IOException {
        String js = resource("static/js/checkout.js");

        int unauthorized = js.indexOf("response.status === 401");
        int login = js.indexOf("window.location.assign('/login?from=/checkout')");
        int typeCheck = js.indexOf("response.headers.get('Content-Type')");
        assertThat(unauthorized).as("401 check").isPositive();
        assertThat(login).as("login redirect").isGreaterThan(unauthorized);
        assertThat(typeCheck).as("content type read after the 401 check").isGreaterThan(login);
    }

    @Test
    @DisplayName("Every other answer keeps its path: the redirect answer, the empty cart and the plain-form fallback")
    void otherPathsKept() throws IOException {
        String js = resource("static/js/checkout.js");

        assertThat(js).contains("window.location.assign(answer.redirect)", "answer.cartEmpty", "form.submit()",
                "toast(FALLBACK_ERROR)")
                .doesNotContain("location.hash").doesNotContain("innerHTML");
    }

    @Test
    @DisplayName("Field errors are shown for the address only: there are no name or mobile fields any more (US5)")
    void addressFieldOnly() throws IOException {
        String js = resource("static/js/checkout.js");

        assertThat(js).contains("var FIELDS = ['address'];", "answer.fieldErrors", "showFieldError(name, fieldErrors[name])")
                .doesNotContain("'mobile'").doesNotContain("'name',");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
