package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.photo.DishPhotoService;
import com.freshbite.photo.PhotoFolder;
import com.freshbite.support.PhotoFolderTestSupport;
import com.freshbite.support.TestPhotos;

/** Staff logs name the order or dish, never a password, username or customer data (F5 FR-031, PRI-3; research.md R14). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Staff logs: what changed, never passwords, usernames or customer details (F5)")
class AdminLoggingTest {

    private static final String WRONG_PASSWORD = "Fake-Wrong-Password-77";
    private static final String TYPED_USERNAME = "fake-typed-username";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StaffLoginGuard guard;

    @Autowired
    private AdminOrderService orderService;

    @Autowired
    private AdminMenuService menuService;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private DishPhotoService photos;

    @Autowired
    private PhotoFolder folder;

    private StaffFixtures fx;

    @BeforeEach
    void setUp() {
        guard.reset();
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
    }

    @Test
    @DisplayName("Logins, wrong logins and the lock are logged without the typed username or any password")
    void loginLogs(CapturedOutput output) throws Exception {
        MockHttpSession session = new MockHttpSession();
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/admin/login").session(session).with(csrf())
                    .param("username", TYPED_USERNAME).param("password", WRONG_PASSWORD));
        }
        guard.reset();
        mockMvc.perform(post("/admin/login").session(new MockHttpSession()).with(csrf())
                .param("username", "admin").param("password", AdminLoginTest.PASSWORD));

        assertThat(output.getAll()).contains("Staff login failed")
                .contains("Staff login locked for 15 minutes after 5 wrong logins")
                .contains("Staff login succeeded")
                .doesNotContain(WRONG_PASSWORD).doesNotContain(TYPED_USERNAME)
                .doesNotContain(AdminLoginTest.PASSWORD);
    }

    @Test
    @DisplayName("Status changes and dish edits are logged by order number and dish id, never with customer details")
    void changeLogs(CapturedOutput output) {
        MenuItem koshari = fx.dish("Koshari", "65.00", 5);
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        String n = order.getOrderNumber();

        orderService.advance(n, "PREPARING");
        orderService.cancel(n);
        menuService.update(koshari.getId(), "70.00", "9", "VISIBLE");

        assertThat(output.getAll()).contains("Order " + n + " NEW -> PREPARING by staff")
                .contains("Order " + n + " PREPARING -> CANCELLED by staff")
                .contains("Dish " + koshari.getId() + " updated by staff")
                .doesNotContain(StaffFixtures.NAME).doesNotContain("501234567").doesNotContain(StaffFixtures.ADDRESS);
    }

    @Test
    @DisplayName("Adding a dish, saving and removing a photo are logged by dish id and size, never with the file name, the dish name or image bytes")
    void photoLogs(CapturedOutput output) throws Exception {
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();
        String fileName = "fake-private-phone-name.jpg";

        mockMvc.perform(multipart("/admin/dishes/new")
                        .file(new MockMultipartFile("photo", fileName, "image/jpeg", TestPhotos.smallJpeg()))
                        .param("name", "Mahshi Secret Name").param("description", "Fake stuffed vegetables")
                        .param("category", "MAINS").param("portion", "PLATE").param("price", "45")
                        .param("stock", "6").param("visible", "on")
                        .with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isSeeOther());
        long id = dishes.findAll().get(0).getId();
        long bytes = Files.size(folder.path().resolve(id + ".jpg"));

        mockMvc.perform(multipart("/admin/dishes/" + id + "/photo")
                        .file(new MockMultipartFile("photo", fileName, "image/jpeg", TestPhotos.smallJpeg()))
                        .with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isSeeOther());
        mockMvc.perform(post("/admin/dishes/" + id + "/photo/remove").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isSeeOther());

        assertThat(output.getAll()).contains("Dish " + id + " added by staff")
                .contains("Photo of dish " + id + " saved by staff (" + bytes + " bytes)")
                .contains("Photo of dish " + id + " removed by staff")
                .doesNotContain(fileName).doesNotContain("Mahshi Secret Name").doesNotContain("JFIF");
    }
}
