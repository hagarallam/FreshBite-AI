package com.freshbite.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.support.PhotoFolderTestSupport;
import com.freshbite.support.TestPhotos;

/** The public photo address (specs/008 contracts/admin-dish-routes.md "Serving a photo"; research.md R9). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Photo address: public, cached for a year by version, friendly 404 when there is no photo")
class DishPhotoServeTest {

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
    private byte[] jpeg;
    private long version;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();
        koshari = dish("Koshari", true);
        jpeg = ((PhotoCheck.Accepted) new DishPhotoProcessor().process(TestPhotos.smallJpeg())).jpeg();
        version = photos.save(koshari.getId(), jpeg);
    }

    private MenuItem dish(String name, boolean visible) {
        return dishes.save(new MenuItem(name, "Fake description", Category.MAINS, new BigDecimal("50.00"), 5,
                visible));
    }

    @Test
    @DisplayName("With the right version: the JPEG, cached for a year, no login needed")
    void rightVersion() throws Exception {
        MvcResult result = mockMvc.perform(get("/dish-photos/" + koshari.getId()).param("v", String.valueOf(version)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string("Cache-Control", "public, max-age=31536000, immutable"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn();

        assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(jpeg);
    }

    @Test
    @DisplayName("Without a version or with an old one: the same JPEG, but checked again each time (no-cache)")
    void otherVersion() throws Exception {
        mockMvc.perform(get("/dish-photos/" + koshari.getId()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache"));
        mockMvc.perform(get("/dish-photos/" + koshari.getId()).param("v", String.valueOf(version - 1)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache"));
        mockMvc.perform(get("/dish-photos/" + koshari.getId()).param("v", "abc"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache"));
    }

    @Test
    @DisplayName("A hidden dish's photo is served too (staff see it on Dishes)")
    void hiddenDish() throws Exception {
        MenuItem fatta = dish("Fatta", false);
        photos.save(fatta.getId(), jpeg);

        mockMvc.perform(get("/dish-photos/" + fatta.getId())).andExpect(status().isOk());
    }

    @Test
    @DisplayName("HEAD works like GET, without the body")
    void headRequest() throws Exception {
        mockMvc.perform(head("/dish-photos/" + koshari.getId())).andExpect(status().isOk());
    }

    @Test
    @DisplayName("No uploaded photo, an unknown dish or an id that is not a number: the friendly 404 page")
    void notFound() throws Exception {
        MenuItem fatta = dish("Fatta", true);
        for (String id : new String[] {String.valueOf(fatta.getId()), "999999", "abc", "1.jpg", "12345678901234567890"}) {
            String body = mockMvc.perform(get("/dish-photos/" + id))
                    .andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).doesNotContain("Exception").doesNotContain("at com.");
        }
    }

    @Test
    @DisplayName("A path that tries to leave the folder never gives a file")
    void pathOutsideTheFolder() throws Exception {
        int status = mockMvc.perform(get("/dish-photos/..%2F" + koshari.getId()))
                .andReturn().getResponse().getStatus();

        assertThat(status).isIn(400, 404);
    }

    @Test
    @DisplayName("Anything but GET or HEAD is refused")
    void postRefused() throws Exception {
        int status = mockMvc.perform(post("/dish-photos/" + koshari.getId())).andReturn().getResponse().getStatus();

        assertThat(status).isIn(403, 405);
    }
}
