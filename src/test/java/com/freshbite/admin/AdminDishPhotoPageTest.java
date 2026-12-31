package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.photo.DishPhotoService;
import com.freshbite.photo.PhotoFolder;
import com.freshbite.support.PhotoFolderTestSupport;
import com.freshbite.support.TestPhotos;

/**
 * Photo upload and removal without JavaScript (specs/008 contracts/admin-dish-routes.md, plain path;
 * research.md R8: the cancel-order pattern).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Dish photos without JavaScript: plain forms, a question page, and a message at the top of Dishes (F5)")
class AdminDishPhotoPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DishPhotoService photos;

    @Autowired
    private PhotoFolder folder;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    private MenuItem koshari;
    private MenuItem fatta;

    @BeforeEach
    void setUp() {
        StaffFixtures fx = new StaffFixtures(orders, dishes);
        fx.clear();
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();
        koshari = fx.dish("Koshari", "65.00", 12);
        fatta = fx.dish("Fatta", "70.00", 4);
    }

    private static RequestPostProcessor staff() {
        return user("admin").roles("ADMIN");
    }

    private String html(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String dishesPage() throws Exception {
        return html(mockMvc.perform(get("/admin/dishes").with(staff())).andExpect(status().isOk()).andReturn());
    }

    @Test
    @DisplayName("Each dish card has its photo, a labelled Photo field, \"Upload photo\", and \"Remove photo\" only when uploaded")
    void cardMarkup() throws Exception {
        photos.save(fatta.getId(), TestPhotos.smallJpeg());

        String html = dishesPage();
        long k = koshari.getId();
        long f = fatta.getId();

        assertThat(html)
                .containsPattern("<form class=\"dish-photo\" action=\"/admin/dishes/" + k
                        + "/photo\" method=\"post\" enctype=\"multipart/form-data\" novalidate data-photo-form")
                .contains("<label class=\"field__label\" for=\"photo-" + k + "\">Photo</label>")
                .containsPattern("<input id=\"photo-" + k + "\" name=\"photo\" type=\"file\" accept=\"image/jpeg,image/png\"")
                .containsPattern("<button class=\"btn\" type=\"submit\" data-busy-text=\"Uploading…\">Upload photo</button>")
                .contains("data-photo-message")
                .doesNotContain("style=\"");
        // "Remove photo" is shown only with an uploaded photo; for other dishes it is hidden (the
        // script shows it after an upload), so it is never visible or focusable without a photo.
        assertThat(html)
                .containsPattern("href=\"/admin/dishes/" + f + "/photo/remove\" data-photo-remove"
                        + "\\s+data-remove-question=\"Remove the photo of Fatta\\?\">Remove photo</a>")
                .containsPattern("href=\"/admin/dishes/" + k + "/photo/remove\" data-photo-remove"
                        + "\\s+data-remove-question=\"Remove the photo of Koshari\\?\" hidden(=\"hidden\")?>Remove photo</a>");
    }

    @Test
    @DisplayName("Upload with a plain form: 303 back to Dishes with \"Photo saved.\"")
    void upload() throws Exception {
        MvcResult result = mockMvc.perform(multipart("/admin/dishes/" + koshari.getId() + "/photo")
                        .file(new MockMultipartFile("photo", "phone.png", "image/png", TestPhotos.smallPng()))
                        .with(staff()).with(csrf()))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/admin/dishes"))
                .andExpect(flash().attribute("staffNotice", UserMessages.PHOTO_SAVED))
                .andReturn();

        String html = html(mockMvc.perform(get("/admin/dishes").with(staff()).flashAttrs(result.getFlashMap()))
                .andReturn());
        assertThat(html).containsPattern("<p class=\"staff-flash\" role=\"status\"[^>]*>Photo saved.</p>")
                .contains("src=\"/dish-photos/" + koshari.getId() + "?v=");
    }

    @Test
    @DisplayName("A wrong file with a plain form: Dishes again, the message under that card's Photo field, with focus")
    void wrongFile() throws Exception {
        String html = html(mockMvc.perform(multipart("/admin/dishes/" + koshari.getId() + "/photo")
                        .file(new MockMultipartFile("photo", "notes.jpg", "image/jpeg", TestPhotos.fake()))
                        .with(staff()).with(csrf()))
                .andExpect(status().isOk()).andReturn());
        long k = koshari.getId();

        assertThat(html)
                .containsPattern("<input id=\"photo-" + k + "\" name=\"photo\"[^>]*aria-invalid=\"true\""
                        + "[^>]*aria-describedby=\"photo-error-" + k + "\"[^>]*autofocus")
                .containsPattern("<p id=\"photo-error-" + k + "\" class=\"field__error\" role=\"alert\" data-field-error=\"photo\">"
                        + "Choose a JPG or PNG photo.</p>")
                .doesNotContain("id=\"photo-error-" + fatta.getId() + "\" class=\"field__error\" role=\"alert\" data-field-error=\"photo\">Choose");
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("The remove question page asks \"Remove the photo of Koshari?\" with Yes (a form) and No (back to Dishes)")
    void questionPage() throws Exception {
        photos.save(koshari.getId(), TestPhotos.smallJpeg());

        String html = html(mockMvc.perform(get("/admin/dishes/" + koshari.getId() + "/photo/remove").with(staff()))
                .andExpect(status().isOk()).andReturn());

        assertThat(html)
                .contains(">Remove the photo of Koshari?</h1>")
                .containsPattern("<form action=\"/admin/dishes/" + koshari.getId()
                        + "/photo/remove\" method=\"post\">\\s*<input type=\"hidden\" name=\"_csrf\"")
                .contains(">Yes</button>")
                .contains("<a class=\"btn btn--quiet\" href=\"/admin/dishes\">No</a>");
        assertThat(photos.url(koshari.getId())).isNotNull();
    }

    @Test
    @DisplayName("The question page for a dish without an uploaded photo goes straight back to Dishes")
    void questionWithoutPhoto() throws Exception {
        mockMvc.perform(get("/admin/dishes/" + koshari.getId() + "/photo/remove").with(staff()))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/admin/dishes"));
    }

    @Test
    @DisplayName("Yes on the question page: 303 back to Dishes with \"Photo removed.\", and the sample photo is back")
    void removeWithPlainForm() throws Exception {
        photos.save(koshari.getId(), TestPhotos.smallJpeg());

        mockMvc.perform(post("/admin/dishes/" + koshari.getId() + "/photo/remove").with(staff()).with(csrf()))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/admin/dishes"))
                .andExpect(flash().attribute("staffNotice", UserMessages.PHOTO_REMOVED));

        assertThat(photos.url(koshari.getId())).isNull();
        assertThat(dishesPage()).contains("<img class=\"dish-admin__photo\" src=\"/images/dishes/koshari.jpg\"");
    }

    @Test
    @DisplayName("Removing when there is no uploaded photo: back to Dishes with no message")
    void removeWithoutPhoto() throws Exception {
        mockMvc.perform(post("/admin/dishes/" + koshari.getId() + "/photo/remove").with(staff()).with(csrf()))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/admin/dishes"))
                .andExpect(flash().attributeCount(0));
    }

    @Test
    @DisplayName("An unknown dish gets the friendly 404 page")
    void unknownDish() throws Exception {
        mockMvc.perform(get("/admin/dishes/999999/photo/remove").with(staff())).andExpect(status().isNotFound());
        mockMvc.perform(post("/admin/dishes/999999/photo/remove").with(staff()).with(csrf()))
                .andExpect(status().isNotFound());
    }
}
