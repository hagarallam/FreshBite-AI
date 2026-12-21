package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * cart.js on the dish card (007). There is no JavaScript runner in this project (research.md R8), so
 * these tests read the script as text and check that the agreed steps are there.
 */
@DisplayName("cart.js: quantity buttons on the dish card (007)")
class CardStepperScriptTest {

    private static String js;

    @BeforeAll
    static void load() throws IOException {
        try (InputStream in = new ClassPathResource("static/js/cart.js").getInputStream()) {
            js = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    @Nested
    @DisplayName("Add turns into the quantity control (User Story 1)")
    class AfterAdd {

        @Test
        @DisplayName("\"Added ✓\" and its timer are gone (C-2)")
        void addedTickGone() {
            assertThat(js).doesNotContain("Added ✓").doesNotContain("ADDED_MS")
                    .doesNotContain("addedTimers").doesNotContain("is-added");
        }

        @Test
        @DisplayName("\"Adding…\" and the guard against a second press while waiting are still there")
        void waitingGuardKept() {
            assertThat(js).contains("'Adding…'", "button.getAttribute('aria-disabled') === 'true'");
        }

        @Test
        @DisplayName("A successful add hides the Add form, shows the card's quantity control with 1 and focuses its + without scrolling")
        void successShowsStepper() {
            String add = section("function handleAdd", "// ---------- cart page");
            int ok = add.indexOf("if (answer.ok)");
            assertThat(ok).isPositive();
            String success = add.substring(ok, add.indexOf("} else {", ok));
            assertThat(success).contains("showCardStepper(", "updateHeader(answer.summary)",
                    "toast(answer.confirmation, false, true)");

            String show = section("function showCardStepper", "\n    }\n");
            assertThat(show).contains("form.hidden = true", "stepper.hidden = false",
                    "[data-card-stepper]", "focus({ preventScroll: true })");
        }

        @Test
        @DisplayName("The page never scrolls by itself and text is never written as HTML")
        void noScrollNoHtml() {
            assertThat(js).doesNotContain("scrollIntoView").doesNotContain("innerHTML")
                    .doesNotContain("location.hash");
            assertThat(js.split("\\.focus\\(", -1).length - 1)
                    .as("every focus() call keeps the page still")
                    .isEqualTo(js.split("\\.focus\\(\\{ preventScroll: true \\}\\)", -1).length - 1);
        }

        @Test
        @DisplayName("The cart page's +/− click handler leaves the dish card's buttons alone")
        void cartPageStepperIgnoresCard() {
            String click = section("document.addEventListener('click'", "});");
            assertThat(click).contains("closest('[data-card-stepper]')");
        }
    }

    @Nested
    @DisplayName("+ and − on the card (User Story 2, research R2)")
    class Steps {

        @Test
        @DisplayName("A card-step form is sent in the background and each tap is queued as +1 or −1")
        void tapsAreQueued() {
            assertThat(js).contains("kind === 'card-step'", "handleCardStep(form)");
            String tap = section("function handleCardStep", "\n    }\n");
            assertThat(tap).contains("parseInt(form.getAttribute('data-step'), 10)", "state.queue.push(step)",
                    "sendNextStep(stepper)");
        }

        @Test
        @DisplayName("Only one request per card is on its way, and it sends the whole quantity (confirmed ± 1), never \"+1\"")
        void oneAtATimeWholeQuantity() {
            String next = section("function sendNextStep", "\n    }\n");
            assertThat(next).contains("if (state.sending !== 0 || state.queue.length === 0)",
                    "state.queue.shift()", "var target = state.confirmed + step",
                    "body.set('quantity', String(target))");
            assertThat(js).doesNotContain("'+1'").doesNotContain("\"+1\"");
        }

        @Test
        @DisplayName("At 0 it removes the dish, and from 0 it adds (update only changes a dish already in the cart)")
        void removeAtZeroAddFromZero() {
            assertThat(js).contains("add: '/cart/add'", "update: '/cart/update'", "remove: '/cart/remove'");
            String next = section("function sendNextStep", "\n    }\n");
            assertThat(next).contains("if (state.confirmed === 0)", "CART_URLS.add",
                    "else if (target <= 0)", "CART_URLS.remove", "CART_URLS.update");
        }

        @Test
        @DisplayName("A refusal empties the queue, shows the F2 message under the card and the quantity really in the cart")
        void refusal() {
            String next = section("function sendNextStep", "\n    }\n");
            int ok = next.indexOf("if (answer.ok)");
            String refused = next.substring(next.indexOf("} else {", ok), next.indexOf(".catch("));
            assertThat(refused).contains("state.queue = []", "drawCard(stepper, state.confirmed, state.max)",
                    "showInlineAlert(card, stepper.closest('.dish-card__footer'), answer.message)");
            assertThat(next).contains("state.confirmed = answer.line ? answer.line.quantity : 0");
        }

        @Test
        @DisplayName("A network error, or an answer that is not JSON (a 403 after the session ran out), empties the queue and opens the error toast")
        void networkError() {
            assertThat(js).contains("type.indexOf('application/json') === -1", "throw new Error(");
            String next = section("function sendNextStep", "\n    }\n");
            String failed = next.substring(next.indexOf(".catch("));
            assertThat(failed).contains("state.queue = []", "drawCard(stepper, state.confirmed, state.max)",
                    "toast(FALLBACK_ERROR, true, false)");
        }

        @Test
        @DisplayName("+ is ignored at or above the most allowed and greyed with aria-disabled (it keeps focus)")
        void greyedPlus() {
            String tap = section("function handleCardStep", "\n    }\n");
            assertThat(tap).contains("if (step > 0 && shown >= state.max)");
            String render = section("function renderCardStepper", "\n    }\n");
            assertThat(render).contains("plus.disabled = false", "plus.setAttribute('aria-disabled', 'true')");
            assertThat(js).contains("function initCardSteppers");
        }

        @Test
        @DisplayName("+ and − open no toast when they work; only Add's confirmation does")
        void noToastOnSteps() {
            String next = section("function sendNextStep", "\n    }\n");
            int from = next.indexOf("if (answer.ok)");
            assertThat(from).isPositive();
            String ok = next.substring(from, next.indexOf("} else {", from));
            assertThat(ok).doesNotContain("toast(");
        }

        @Test
        @DisplayName("When the pressed button disappears, focus goes to the control that took its place, without scrolling")
        void focusFollowsTheSwap() {
            String draw = section("function drawCard", "\n    }\n");
            assertThat(draw).contains("hadFocus", "focus({ preventScroll: true })");
        }
    }

    @Nested
    @DisplayName("Screen readers (User Story 3)")
    class ScreenReaders {

        @Test
        @DisplayName("After each saved + or − the script writes \"[item] in cart: [n]\" once into the announcement region, as plain text")
        void announcesEachSavedChange() {
            String announce = section("function announce", "\n    }\n");
            assertThat(announce).contains("document.querySelector('[data-cart-announce]')",
                    "region.textContent = stepper.getAttribute('data-dish-name') + ' in cart: ' + quantity");

            String next = section("function sendNextStep", "\n    }\n");
            int from = next.indexOf("if (answer.ok)");
            String ok = next.substring(from, next.indexOf("} else {", from));
            assertThat(ok.split("announce\\(", -1)).as("one announcement per saved change").hasSize(2);
            assertThat(ok).contains("announce(stepper, state.confirmed)");
        }
    }

    /** The script from the first marker up to the next end marker after it. */
    private static String section(String start, String end) {
        int from = js.indexOf(start);
        assertThat(from).as("%s is in cart.js", start).isNotNegative();
        int to = js.indexOf(end, from + start.length());
        assertThat(to).as("%s ends", start).isPositive();
        return js.substring(from, to + end.length());
    }
}
