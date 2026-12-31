package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.photo.DishPhotoProcessor;
import com.freshbite.photo.DishPhotoService;
import com.freshbite.photo.PhotoCheck;
import com.freshbite.photo.PhotoFolder;
import com.freshbite.support.PhotoFolderTestSupport;
import com.freshbite.support.TestPhotos;

/**
 * Which photo each page shows (specs/008 FR-015, data-model.md "Which photo a page shows"): the
 * uploaded photo, else the sample photo, else the category placeholder.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Dish photos on the menu, in search, in the cart and on the staff card: uploaded, else sample, else placeholder")
class DishPhotoDisplayTest {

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
    private MenuItem cheese;
    private byte[] jpeg;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();
        koshari = dishes.save(new MenuItem("Koshari", "Lentils, rice and pasta", Category.MAINS,
                new BigDecimal("65.00"), 10, true));
        cheese = dishes.save(new MenuItem("Hawawshi with Cheese", "Baked bread with meat", Category.SANDWICHES,
                new BigDecimal("38.50"), 10, true, Portion.SANDWICH));
        jpeg = ((PhotoCheck.Accepted) new DishPhotoProcessor().process(TestPhotos.smallJpeg())).jpeg();
    }

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** The src of the menu card photo of one dish. */
    private static String menuPhoto(String html, MenuItem dish) {
        var matcher = Pattern.compile("(?s)<li id=\"dish-" + dish.getId() + "\".*?<img src=\"([^\"]*)\"\\s+alt=\"([^\"]*)\"")
                .matcher(html);
        assertThat(matcher.find()).as("menu card of " + dish.getName()).isTrue();
        assertThat(matcher.group(2)).as("alt text is the dish name").isEqualTo(dish.getName());
        return matcher.group(1);
    }

    @Test
    @DisplayName("Without an upload: Koshari shows its sample photo and the new dish its category placeholder")
    void noUpload() throws Exception {
        String menu = page("/");

        assertThat(menuPhoto(menu, koshari)).isEqualTo("/images/dishes/koshari.jpg");
        assertThat(menuPhoto(menu, cheese)).isEqualTo("/images/placeholders/sandwiches.svg");
    }

    @Test
    @DisplayName("With an upload: the menu card and the search result show the uploaded photo, by its versioned address")
    void uploadedPhotoOnTheMenu() throws Exception {
        long version = photos.save(koshari.getId(), jpeg);
        photos.save(cheese.getId(), jpeg);
        String uploaded = "/dish-photos/" + koshari.getId() + "?v=" + version;

        assertThat(menuPhoto(page("/"), koshari)).isEqualTo(uploaded);
        assertThat(menuPhoto(page("/?q=kosh"), koshari)).isEqualTo(uploaded);
        assertThat(menuPhoto(page("/"), cheese)).startsWith("/dish-photos/" + cheese.getId() + "?v=");
    }

    @Test
    @DisplayName("After the photo is removed, the sample photo or the placeholder is back")
    void removedPhoto() throws Exception {
        photos.save(koshari.getId(), jpeg);
        photos.save(cheese.getId(), jpeg);

        photos.remove(koshari.getId());
        photos.remove(cheese.getId());

        String menu = page("/");
        assertThat(menuPhoto(menu, koshari)).isEqualTo("/images/dishes/koshari.jpg");
        assertThat(menuPhoto(menu, cheese)).isEqualTo("/images/placeholders/sandwiches.svg");
    }

    @Test
    @DisplayName("The cart line shows the uploaded photo as a decorative picture (alt=\"\"), and the new one after a replace")
    void cartLine() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", String.valueOf(cheese.getId())))
                .andExpect(status().is3xxRedirection());

        String before = cart(session);
        assertThat(before).contains("<img class=\"cart-line__thumb\" src=\"/images/placeholders/sandwiches.svg\" alt=\"\"");

        long first = photos.save(cheese.getId(), jpeg);
        assertThat(cart(session)).contains("<img class=\"cart-line__thumb\" src=\"/dish-photos/" + cheese.getId()
                + "?v=" + first + "\" alt=\"\"");

        long second = photos.save(cheese.getId(), jpeg);
        assertThat(cart(session)).contains("src=\"/dish-photos/" + cheese.getId() + "?v=" + second + "\"");
    }

    private String cart(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/cart").session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("The staff card shows the uploaded photo, else the sample, else the placeholder, as a decorative picture")
    void staffCard() throws Exception {
        long version = photos.save(koshari.getId(), jpeg);

        String html = mockMvc.perform(get("/admin/dishes").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html)
                .contains("<img class=\"dish-admin__photo\" src=\"/dish-photos/" + koshari.getId() + "?v=" + version
                        + "\" alt=\"\"")
                .contains("<img class=\"dish-admin__photo\" src=\"/images/placeholders/sandwiches.svg\" alt=\"\"");
    }
}
