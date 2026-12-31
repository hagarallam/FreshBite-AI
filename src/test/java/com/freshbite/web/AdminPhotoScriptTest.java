package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * admin.js for dish photos (specs/008 User Story 2, contracts/admin-dish-routes.md). There is no
 * JavaScript runner in this project, so these tests read the script as text and check that the
 * agreed steps are there, in the photo part of the script.
 */
@DisplayName("admin.js: photo preview, upload and remove on the Dishes page, with safe text only (feature 008)")
class AdminPhotoScriptTest {

    private static String js;
    private static String photos;

    @BeforeAll
    static void load() throws IOException {
        try (InputStream in = new ClassPathResource("static/js/admin.js").getInputStream()) {
            js = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
        int start = js.indexOf("// ---------- dish photos (feature 008");
        assertThat(start).as("the photo part of admin.js").isNotNegative();
        int end = js.indexOf("// ----------", start + 20);
        photos = js.substring(start, end);
    }

    @Test
    @DisplayName("The add-form preview is made in the browser, and the old preview is freed when the file changes")
    void preview() {
        assertThat(photos).contains("URL.createObjectURL(file)").contains("URL.revokeObjectURL(shown)")
                .contains("box.hidden = false").contains("box.hidden = true");
        assertThat(js).contains("setUpPhotoPreview();");
    }

    @Test
    @DisplayName("The card upload is sent with postForm (FormData with the _csrf token and the fetch header) and shows \"Uploading…\"")
    void uploadThroughPostForm() {
        assertThat(photos).contains("form.matches('[data-photo-form]')").contains("event.preventDefault();")
                .contains("postForm(form)").contains("setBusy(button)").contains("clearBusy(button)");
        assertThat(js).contains("body: new FormData(form)").contains("'X-Requested-With': 'fetch'");
    }

    @Test
    @DisplayName("After an answer the image, \"Remove photo\" and the message are updated with textContent and src only")
    void cardAfterAnswer() {
        assertThat(photos).contains("image.src = json.photoUrl || image.getAttribute('data-placeholder')")
                .contains("remove.hidden = !json.hasUploadedPhoto")
                .contains("message.textContent = json.message")
                .contains("showFieldErrors(form, json.fieldErrors, ['photo'])");
    }

    @Test
    @DisplayName("The remove dialog shows the server's question \"Remove the photo of [item]?\", focuses No first, and No or Escape go back to the link")
    void removeDialog() {
        assertThat(photos).contains("title.textContent = link.getAttribute('data-remove-question')")
                .contains("dialog.showModal()").contains("no.focus()")
                .contains("dialog.addEventListener('close'").contains("opener.focus()")
                .contains("postForm(form, action)");
        assertThat(js).contains("setUpPhotoDialog();");
    }

    @Test
    @DisplayName("A server error or an answer that is not JSON shows \"Something went wrong. Please try again.\" and keeps the old photo")
    void serverError() {
        assertThat(js).contains("var FALLBACK_ERROR = 'Something went wrong. Please try again.';")
                .contains("if (type.indexOf('application/json') === -1)");
        assertThat(photos.split("message.textContent = FALLBACK_ERROR", -1).length - 1)
                .as("upload and remove both fall back to the message").isGreaterThanOrEqualTo(3);
        assertThat(photos).contains(".catch(function () {");
    }

    @Test
    @DisplayName("Safe code: no innerHTML, no scrolling by itself, no #anchor")
    void safeCode() {
        assertThat(js).doesNotContain("innerHTML").doesNotContain("outerHTML").doesNotContain("insertAdjacentHTML")
                .doesNotContain("scrollIntoView").doesNotContain("location.hash");
    }

    // ---- User Story 3 (T047): the 10 MB check before sending ----

    @Test
    @DisplayName("Before sending, the add form and each card form compare file.size with 10485760 and show the exact 10 MB message")
    void sizeCheckBeforeSending() {
        assertThat(photos).contains("var MAX_PHOTO_BYTES = 10485760;")
                .contains("var PHOTO_TOO_LARGE = 'The photo must be 10 MB or smaller.';")
                .contains("file.size > MAX_PHOTO_BYTES");
        assertThat(photos).contains("photoTooLarge(form)").contains("form.matches('[data-add-dish-form]')");
        assertThat(photos.split("photoTooLarge\\(form\\)", -1).length - 1)
                .as("checked on the add form and on the card form").isGreaterThanOrEqualTo(2);
    }

    @Test
    @DisplayName("Over 10 MB: the message goes under the Photo field, nothing is sent, and focus goes to the field")
    void overTheLimitSendsNothing() {
        assertThat(photos).contains("showFieldErrors(form, { photo: PHOTO_TOO_LARGE }, ['photo'])")
                .contains("input.focus({ preventScroll: true })")
                .contains("event.preventDefault();");
        int check = photos.indexOf("if (photoTooLarge(form))");
        int send = photos.indexOf("postForm(form)");
        assertThat(check).as("the size is checked").isNotNegative();
        assertThat(check).as("before anything is sent").isLessThan(send);
    }

    @Test
    @DisplayName("After a refusal on the add form, the \"Adding…\" busy state is not set, so the button still works")
    void addFormNotBusyAfterRefusal() {
        String addForm = js.substring(js.indexOf("// ---------- add a dish (feature 008)"),
                js.indexOf("// ----------", js.indexOf("// ---------- add a dish (feature 008)") + 20));
        assertThat(addForm).contains("!event.defaultPrevented");
    }
}
