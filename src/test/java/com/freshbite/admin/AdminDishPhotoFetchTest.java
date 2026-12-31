package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.photo.DishPhotoService;
import com.freshbite.photo.PhotoFolder;
import com.freshbite.photo.PhotoStorageException;
import com.freshbite.support.PhotoFolderTestSupport;
import com.freshbite.support.TestPhotos;

/**
 * Photo upload and removal from a dish card with JavaScript on (specs/008 contracts/admin-dish-routes.md
 * "Upload or replace a photo" and "Remove a photo", fetch path; User Story 2).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Dish photos in the background: JSON answers for upload and remove, refusals change nothing (F5)")
class AdminDishPhotoFetchTest {

    private static final String FETCH = "X-Requested-With";

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private DishPhotoService photos;

    @Autowired
    private PhotoFolder folder;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    private MenuItem koshari;
    private MenuItem cheese;

    @BeforeEach
    void setUp() {
        new StaffFixtures(orders, dishes).clear();
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();
        StaffFixtures fx = new StaffFixtures(orders, dishes);
        koshari = fx.dish("Koshari", "65.00", 12);
        cheese = fx.dish("Hawawshi with Cheese", "38.50", 5, true, Category.SANDWICHES);
    }

    @AfterEach
    void resetSpy() {
        reset(photos);
    }

    private static RequestPostProcessor staff() {
        return user("admin").roles("ADMIN");
    }

    private static MockMultipartHttpServletRequestBuilder upload(long dishId, byte[] bytes) {
        MockMultipartHttpServletRequestBuilder request = multipart("/admin/dishes/" + dishId + "/photo");
        if (bytes != null) {
            request.file(new MockMultipartFile("photo", "phone.jpg", "image/jpeg", bytes));
        }
        return request;
    }

    @Test
    @DisplayName("Upload: 200 with the new photo address and \"Photo saved.\"; the file is stored")
    void uploadSaves() throws Exception {
        mockMvc.perform(upload(koshari.getId(), TestPhotos.smallJpeg()).with(staff()).with(csrf()).header(FETCH, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.dishId").value(koshari.getId()))
                .andExpect(jsonPath("$.photoUrl").value(org.hamcrest.Matchers.startsWith(
                        "/dish-photos/" + koshari.getId() + "?v=")))
                .andExpect(jsonPath("$.hasUploadedPhoto").value(true))
                .andExpect(jsonPath("$.message").value(UserMessages.PHOTO_SAVED));

        assertThat(folder.path().resolve(koshari.getId() + ".jpg")).exists();
        assertThat(photos.url(koshari.getId())).isNotNull();
    }

    @Test
    @DisplayName("A text file, a WebP or no file: 422 with the photo message, and nothing changes")
    void wrongFile() throws Exception {
        long version = photos.save(koshari.getId(), ((com.freshbite.photo.PhotoCheck.Accepted)
                new com.freshbite.photo.DishPhotoProcessor().process(TestPhotos.smallJpeg())).jpeg());
        byte[] before = Files.readAllBytes(folder.path().resolve(koshari.getId() + ".jpg"));

        for (byte[] bytes : new byte[][] {TestPhotos.fake(), TestPhotos.webp(), null, new byte[0]}) {
            mockMvc.perform(upload(koshari.getId(), bytes).with(staff()).with(csrf()).header(FETCH, "fetch"))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.ok").value(false))
                    .andExpect(jsonPath("$.dishId").value(koshari.getId()))
                    .andExpect(jsonPath("$.fieldErrors.photo").value(UserMessages.PHOTO_TYPE_INVALID));
        }

        assertThat(Files.readAllBytes(folder.path().resolve(koshari.getId() + ".jpg"))).isEqualTo(before);
        assertThat(photos.version(koshari.getId())).hasValue(version);
    }

    @Test
    @DisplayName("Remove: 200 with \"Photo removed.\" and the Koshari sample photo, or \"\" for a dish without a sample")
    void remove() throws Exception {
        photos.save(koshari.getId(), TestPhotos.smallJpeg());
        photos.save(cheese.getId(), TestPhotos.smallJpeg());

        mockMvc.perform(post("/admin/dishes/" + koshari.getId() + "/photo/remove").with(staff()).with(csrf())
                        .header(FETCH, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.photoUrl").value("/images/dishes/koshari.jpg"))
                .andExpect(jsonPath("$.hasUploadedPhoto").value(false))
                .andExpect(jsonPath("$.message").value(UserMessages.PHOTO_REMOVED));
        mockMvc.perform(post("/admin/dishes/" + cheese.getId() + "/photo/remove").with(staff()).with(csrf())
                        .header(FETCH, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoUrl").value(""))
                .andExpect(jsonPath("$.message").value(UserMessages.PHOTO_REMOVED));

        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("Removing when there is no uploaded photo: 200, hasUploadedPhoto false, and no message")
    void removeWithoutPhoto() throws Exception {
        mockMvc.perform(post("/admin/dishes/" + koshari.getId() + "/photo/remove").with(staff()).with(csrf())
                        .header(FETCH, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.hasUploadedPhoto").value(false))
                .andExpect(jsonPath("$.message").doesNotExist());
    }

    @Test
    @DisplayName("An unknown dish: 404 {\"ok\":false} for upload and remove")
    void unknownDish() throws Exception {
        mockMvc.perform(upload(999_999, TestPhotos.smallJpeg()).with(staff()).with(csrf()).header(FETCH, "fetch"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.ok").value(false));
        mockMvc.perform(post("/admin/dishes/abc/photo/remove").with(staff()).with(csrf()).header(FETCH, "fetch"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.ok").value(false));
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("The photo folder can't be written: a server error with no details; the old photo and its address stay")
    void folderNotWritable() throws Exception {
        long version = photos.save(koshari.getId(), TestPhotos.smallJpeg());
        doThrow(new PhotoStorageException("Photo folder not writable", null)).when(photos).write(anyLong(), any());

        String body = mockMvc.perform(upload(koshari.getId(), TestPhotos.smallJpeg()).with(staff()).with(csrf())
                        .header(FETCH, "fetch"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).doesNotContain("not writable").doesNotContain(folder.path().toString())
                .doesNotContain("Exception");
        assertThat(photos.version(koshari.getId())).hasValue(version);
        assertThat(folder.path().resolve(koshari.getId() + ".jpg")).exists();
    }

    @Test
    @DisplayName("Visitors and customers can't upload or remove; without the CSRF token staff get 403; nothing is written")
    void notAllowed() throws Exception {
        mockMvc.perform(upload(koshari.getId(), TestPhotos.smallJpeg()).with(csrf()).header(FETCH, "fetch"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(upload(koshari.getId(), TestPhotos.smallJpeg()).with(user("sara@example.com").roles("CUSTOMER"))
                        .with(csrf()).header(FETCH, "fetch"))
                .andExpect(status().isForbidden());
        mockMvc.perform(upload(koshari.getId(), TestPhotos.smallJpeg()).with(staff()).header(FETCH, "fetch"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/dishes/" + koshari.getId() + "/photo/remove").with(csrf()).header(FETCH, "fetch"))
                .andExpect(status().isUnauthorized());

        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }
}
