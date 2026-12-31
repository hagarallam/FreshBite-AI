package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CheckoutForm;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.PlaceOrderResult;
import com.freshbite.photo.DishPhotoService;
import com.freshbite.photo.PhotoFolder;
import com.freshbite.photo.PhotoStorageException;
import com.freshbite.support.PhotoFolderTestSupport;
import com.freshbite.support.TestPhotos;

/** The add-dish page (specs/008 contracts/admin-dish-routes.md "Add a dish"; User Story 1). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Add a dish page: staff add a dish with a plain form, and customers can order it at once (F5)")
class AdminDishAddPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CartService cartService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private StaffFixtures fx;

    @BeforeEach
    void setUp() {
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
        fx.dish("Koshari", "65.00", 12);
        fx.dish("Fatta", "70.00", 4, false, Category.MAINS);
        fx.dish("Shawarma Sandwich", "30.00", 9, true, Category.SANDWICHES);
    }

    private static RequestPostProcessor staff() {
        return user("admin").roles("ADMIN");
    }

    private static RequestPostProcessor customer() {
        return user("sara@example.com").roles("CUSTOMER");
    }

    /** A multipart add-dish request with the given values (no photo). */
    private static MockMultipartHttpServletRequestBuilder addDish(String name, String category, String portion,
            String price, String stock, boolean visible) {
        MockMultipartHttpServletRequestBuilder request = multipart("/admin/dishes/new");
        request.param("name", name)
                .param("description", "Spiced minced meat baked in bread, with melted cheese")
                .param("category", category)
                .param("portion", portion)
                .param("price", price)
                .param("stock", stock);
        if (visible) {
            request.param("visible", "on");
        }
        return request;
    }

    private static MockMultipartHttpServletRequestBuilder hawawshiWithCheese() {
        return addDish("Hawawshi with Cheese", "SANDWICHES", "SANDWICH", "38.50", "20", true);
    }

    private String html(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String page(String path, RequestPostProcessor who) throws Exception {
        return html(mockMvc.perform(get(path).with(who)).andExpect(status().isOk()).andReturn());
    }

    /** The menu card of one dish: from its {@code <li id="dish-N">} to the end of that card. */
    private static String card(String menu, long dishId) {
        int start = menu.indexOf("<li id=\"dish-" + dishId + "\"");
        assertThat(start).as("card of dish " + dishId).isNotNegative();
        return menu.substring(start, menu.indexOf("</li>", start));
    }

    private static String openingTag(String menu, long dishId) {
        String card = card(menu, dishId);
        return card.substring(0, card.indexOf('>') + 1);
    }

    private String visitorPage(String path) throws Exception {
        return html(mockMvc.perform(get(path)).andExpect(status().isOk()).andReturn());
    }

    @Test
    @DisplayName("The empty form has every field with its label above it, \"Show on the menu\" ticked, and no inline styles")
    void emptyForm() throws Exception {
        String html = page("/admin/dishes/new", staff());

        assertThat(html)
                .contains("<h1")
                .contains(">Add a dish</h1>")
                .containsPattern("<form[^>]*action=\"/admin/dishes/new\"[^>]*method=\"post\"[^>]*enctype=\"multipart/form-data\"[^>]*novalidate")
                .contains("<label class=\"field__label\" for=\"dish-name\">Name</label>")
                .containsPattern("<input id=\"dish-name\" name=\"name\" type=\"text\" maxlength=\"200\" autocomplete=\"off\"")
                .contains("<label class=\"field__label\" for=\"dish-description\">Description</label>")
                .containsPattern("<textarea id=\"dish-description\" name=\"description\" rows=\"3\" maxlength=\"600\"")
                .contains("<label class=\"field__label\" for=\"dish-category\">Category</label>")
                .containsPattern("<select id=\"dish-category\" name=\"category\"[^>]*>\\s*<option value=\"\">Choose…</option>\\s*"
                        + "<option value=\"MAINS\">Mains</option>\\s*<option value=\"SANDWICHES\">Sandwiches</option>\\s*"
                        + "<option value=\"DESSERTS\">Desserts</option>\\s*<option value=\"DRINKS\">Drinks</option>")
                .contains("<label class=\"field__label\" for=\"dish-portion\">Portion</label>")
                .containsPattern("<select id=\"dish-portion\" name=\"portion\"[^>]*>\\s*<option value=\"\">Choose…</option>\\s*"
                        + "<option value=\"PLATE\">Plate</option>\\s*<option value=\"SANDWICH\">Sandwich</option>\\s*"
                        + "<option value=\"PIECE\">Piece</option>\\s*<option value=\"GLASS\">Glass</option>\\s*"
                        + "<option value=\"BOWL\">Bowl</option>")
                .contains("<label class=\"field__label\" for=\"dish-price\">Price (AED)</label>")
                .containsPattern("<input id=\"dish-price\" name=\"price\" type=\"text\" inputmode=\"decimal\"")
                .contains("<label class=\"field__label\" for=\"dish-stock\">Stock</label>")
                .containsPattern("<input id=\"dish-stock\" name=\"stock\" type=\"text\" inputmode=\"numeric\"")
                .containsPattern("<input id=\"dish-visible\" name=\"visible\" type=\"checkbox\" value=\"on\" checked")
                .contains("for=\"dish-visible\">Show on the menu</label>")
                .containsPattern("<button class=\"btn btn--primary\" type=\"submit\" data-busy-text=\"Adding…\">Add dish</button>")
                .containsPattern("<a class=\"btn btn--quiet\" href=\"/admin/dishes\">Cancel</a>")
                .doesNotContain("style=\"")
                .doesNotContain("field__error\" role=\"alert\" data-field-error=\"name\">Enter");
    }

    @Test
    @DisplayName("The add form is never stored by the browser (Cache-Control: no-store)")
    void noStore() throws Exception {
        mockMvc.perform(get("/admin/dishes/new").with(staff()))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
    }

    @Test
    @DisplayName("The Dishes page has an \"Add a dish\" button that opens the form")
    void dishesPageHasAddButton() throws Exception {
        assertThat(page("/admin/dishes", staff()))
                .containsPattern("<a class=\"btn btn--primary\" href=\"/admin/dishes/new\">Add a dish</a>");
    }

    @Test
    @DisplayName("A valid dish: 303 back to Dishes without #, \"Hawawshi with Cheese added.\" at the top, the dish in Sandwiches by name")
    void addValidDish() throws Exception {
        MvcResult result = mockMvc.perform(hawawshiWithCheese().with(staff()).with(csrf()))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/admin/dishes"))
                .andReturn();

        String html = html(mockMvc.perform(get("/admin/dishes").with(staff())
                        .flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk()).andReturn());
        assertThat(html)
                .containsPattern("<p class=\"staff-flash\" role=\"status\"[^>]*>Hawawshi with Cheese added.</p>")
                .containsPattern("(?s)>Sandwiches</h2>.*>Hawawshi with Cheese</h3>.*>Shawarma Sandwich</h3>");
        assertThat(dishes.count()).isEqualTo(4);
    }

    @Test
    @DisplayName("The message is shown once: reloading Dishes afterwards shows no message")
    void messageShownOnce() throws Exception {
        mockMvc.perform(hawawshiWithCheese().with(staff()).with(csrf())).andExpect(status().isSeeOther());

        assertThat(page("/admin/dishes", staff())).doesNotContain("added.</p>");
    }

    @Test
    @DisplayName("A new visible dish is on the menu at once, with its price, portion, Add button and category placeholder, and search finds it")
    void newDishOnTheMenu() throws Exception {
        mockMvc.perform(hawawshiWithCheese().with(staff()).with(csrf())).andExpect(status().isSeeOther());

        String menu = visitorPage("/");
        assertThat(menu)
                .containsPattern("(?s)<h3 class=\"dish-card__name\">Hawawshi with Cheese</h3>.*?38.50 AED.*?per sandwich")
                .containsPattern("<img src=\"/images/placeholders/sandwiches.svg\"\\s+alt=\"Hawawshi with Cheese\"");
        MenuItem dish = dishes.findAll().stream().filter(d -> d.getName().equals("Hawawshi with Cheese"))
                .findFirst().orElseThrow();
        assertThat(openingTag(menu, dish.getId())).doesNotContain("hidden");
        assertThat(card(menu, dish.getId())).contains("aria-label=\"Add Hawawshi with Cheese\"");
        String search = visitorPage("/?q=cheese");
        MenuItem koshari = dishes.findAll().stream().filter(d -> d.getName().equals("Koshari")).findFirst().orElseThrow();
        assertThat(openingTag(search, dish.getId())).doesNotContain("hidden");
        assertThat(openingTag(search, koshari.getId())).contains("hidden");
    }

    @Test
    @DisplayName("A new dish with \"Show on the menu\" unticked is not on the menu or in search, and Dishes marks it Hidden")
    void hiddenNewDish() throws Exception {
        mockMvc.perform(addDish("Secret Sandwich", "SANDWICHES", "SANDWICH", "25", "5", false)
                .with(staff()).with(csrf())).andExpect(status().isSeeOther());

        assertThat(visitorPage("/")).doesNotContain("Secret Sandwich");
        assertThat(visitorPage("/?q=secret")).doesNotContain(">Secret Sandwich</h3>");
        MenuItem dish = dishes.findAll().stream().filter(d -> d.getName().equals("Secret Sandwich"))
                .findFirst().orElseThrow();
        assertThat(page("/admin/dishes", staff()))
                .containsPattern("data-dish-id=\"" + dish.getId()
                        + "\"(?s).*?<span class=\"staff-badge\" data-badge-hidden>Hidden</span>");
    }

    @Test
    @DisplayName("A new dish with stock 0 shows \"Sold out\" on the menu with no Add button")
    void soldOutNewDish() throws Exception {
        mockMvc.perform(addDish("Empty Plate", "MAINS", "PLATE", "50", "0", true)
                .with(staff()).with(csrf())).andExpect(status().isSeeOther());

        MenuItem dish = dishes.findAll().stream().filter(d -> d.getName().equals("Empty Plate")).findFirst().orElseThrow();
        String card = card(visitorPage("/"), dish.getId());
        assertThat(card).contains("Sold out").doesNotContain("data-cart-form=\"add\"").doesNotContain("Add Empty Plate");
    }

    @Test
    @DisplayName("A new dish can be ordered: the order line keeps its name and 38.50 AED (R-5)")
    void newDishCanBeOrdered() throws Exception {
        mockMvc.perform(hawawshiWithCheese().with(staff()).with(csrf())).andExpect(status().isSeeOther());
        MenuItem dish = dishes.findAll().stream().filter(d -> d.getName().equals("Hawawshi with Cheese"))
                .findFirst().orElseThrow();
        Cart cart = new Cart();
        cartService.addOne(cart, dish.getId());

        PlaceOrderResult placed = orderService.placeOrder(cart, new CheckoutForm("Flat 4, Dubai", "CASH"), null,
                AccountFixtures.buyer(accounts));

        assertThat(placed).isInstanceOf(PlaceOrderResult.Placed.class);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            CustomerOrder order = orders.findAll().get(0);
            assertThat(order.getLines()).singleElement().satisfies(line -> {
                assertThat(line.getItemName()).isEqualTo("Hawawshi with Cheese");
                assertThat(line.getUnitPrice()).isEqualByComparingTo("38.50");
            });
        });
        assertThat(fx.stock(dish)).isEqualTo(19);
    }

    @Test
    @DisplayName("One wrong field (name \"K\"): the form comes back with the message under Name, and no dish is added")
    void oneWrongField() throws Exception {
        String html = html(mockMvc.perform(addDish("K", "SANDWICHES", "SANDWICH", "38.50", "20", true)
                        .with(staff()).with(csrf()))
                .andExpect(status().isOk()).andReturn());

        assertThat(html)
                .containsPattern("<p id=\"dish-name-error\" class=\"field__error\" role=\"alert\" data-field-error=\"name\">"
                        + "Enter a dish name \\(2 to 80 characters\\).</p>")
                .containsPattern("<input id=\"dish-name\" name=\"name\"[^>]*value=\"K\"[^>]*aria-invalid=\"true\""
                        + "[^>]*aria-describedby=\"dish-name-error\"[^>]*autofocus")
                .containsPattern("<option value=\"SANDWICHES\"\\s+selected")
                .containsPattern("<input id=\"dish-price\"[^>]*value=\"38.50\"");
        assertThat(dishes.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("A name with page code (<b>Kofta</b>) or an apostrophe is saved and shown as plain text")
    void nameIsPlainText() throws Exception {
        mockMvc.perform(addDish("<b>Kofta</b>", "MAINS", "PLATE", "45", "5", true).with(staff()).with(csrf()))
                .andExpect(status().isSeeOther());
        mockMvc.perform(addDish("Sogo' Sandwich", "SANDWICHES", "SANDWICH", "25", "5", true)
                .with(staff()).with(csrf())).andExpect(status().isSeeOther());

        assertThat(page("/admin/dishes", staff())).contains("&lt;b&gt;Kofta&lt;/b&gt;").doesNotContain("<b>Kofta</b>")
                .contains("Sogo&#39; Sandwich");
        assertThat(visitorPage("/")).contains("&lt;b&gt;Kofta&lt;/b&gt;").doesNotContain("<b>Kofta</b>");
    }

    @Test
    @DisplayName("Without the CSRF token the form is refused with 403 and no dish is added (SEC-3)")
    void noCsrf() throws Exception {
        mockMvc.perform(hawawshiWithCheese().with(staff())).andExpect(status().isForbidden());

        assertThat(dishes.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("A visitor is sent to the staff login, for the form and for sending it; no dish is added")
    void visitorGoesToLogin() throws Exception {
        mockMvc.perform(get("/admin/dishes/new")).andExpect(redirectedUrl("/admin/login"));
        mockMvc.perform(hawawshiWithCheese().with(csrf()).session(new MockHttpSession()))
                .andExpect(redirectedUrl("/admin/login"));

        assertThat(dishes.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("A logged-in customer gets 403 for the form and for sending it; no dish is added")
    void customerIsRefused() throws Exception {
        mockMvc.perform(get("/admin/dishes/new").with(customer())).andExpect(status().isForbidden());
        mockMvc.perform(hawawshiWithCheese().with(customer()).with(csrf())).andExpect(status().isForbidden());

        assertThat(dishes.count()).isEqualTo(3);
    }

    // ---- Feature 008 User Story 2: the optional photo on the add form (T026) ----

    @MockitoSpyBean
    private DishPhotoService photos;

    @Autowired
    private PhotoFolder folder;

    @Test
    @DisplayName("The add form has the \"Photo (optional)\" field for JPG or PNG, with its hint and a hidden preview box, and no camera-only setting")
    void photoField() throws Exception {
        String html = page("/admin/dishes/new", staff());

        assertThat(html)
                .contains("<label class=\"field__label\" for=\"dish-photo\">Photo (optional)</label>")
                .containsPattern("<input id=\"dish-photo\" name=\"photo\" type=\"file\" accept=\"image/jpeg,image/png\"")
                .contains("JPG or PNG, up to 10 MB")
                .containsPattern("<div class=\"photo-preview\" data-photo-preview hidden>")
                .doesNotContain("capture");
    }

    @Test
    @DisplayName("Adding a dish with a JPG stores {id}.jpg and the menu card shows the uploaded photo")
    void addWithJpg() throws Exception {
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();

        mockMvc.perform(hawawshiWithCheese().file(new MockMultipartFile("photo", "phone.jpg", "image/jpeg",
                        TestPhotos.smallJpeg())).with(staff()).with(csrf()))
                .andExpect(status().isSeeOther());

        MenuItem added = dishes.findAll().stream().filter(d -> d.getName().equals("Hawawshi with Cheese"))
                .findFirst().orElseThrow();
        assertThat(PhotoFolderTestSupport.names(folder.path())).containsExactly(added.getId() + ".jpg");
        assertThat(card(visitorPage("/"), added.getId())).contains("src=\"/dish-photos/" + added.getId() + "?v=");
    }

    @Test
    @DisplayName("Adding a dish with a PNG stores a JPEG")
    void addWithPng() throws Exception {
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();

        mockMvc.perform(hawawshiWithCheese().file(new MockMultipartFile("photo", "phone.png", "image/png",
                        TestPhotos.smallPng())).with(staff()).with(csrf()))
                .andExpect(status().isSeeOther());

        MenuItem added = dishes.findAll().stream().filter(d -> d.getName().equals("Hawawshi with Cheese"))
                .findFirst().orElseThrow();
        byte[] stored = Files.readAllBytes(folder.path().resolve(added.getId() + ".jpg"));
        assertThat(stored[0]).isEqualTo((byte) 0xFF);
        assertThat(stored[1]).isEqualTo((byte) 0xD8);
        assertThat(TestPhotos.read(stored)).isNotNull();
    }

    @Test
    @DisplayName("Adding a dish with a wrong file: the form again with \"Choose a JPG or PNG photo.\", the typed values kept, nothing saved")
    void addWithWrongFile() throws Exception {
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();

        String html = html(mockMvc.perform(hawawshiWithCheese().file(new MockMultipartFile("photo", "notes.jpg",
                        "image/jpeg", TestPhotos.fake())).with(staff()).with(csrf()))
                .andExpect(status().isOk()).andReturn());

        assertThat(html).contains(UserMessages.PHOTO_TYPE_INVALID).contains("value=\"Hawawshi with Cheese\"")
                .containsPattern("<input id=\"dish-photo\"[^>]*aria-invalid=\"true\"[^>]*autofocus");
        assertThat(dishes.count()).isEqualTo(3);
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("An empty file part (no file chosen) adds the dish with no photo and no message")
    void addWithEmptyFilePart() throws Exception {
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();

        mockMvc.perform(hawawshiWithCheese().file(new MockMultipartFile("photo", "", "application/octet-stream",
                        new byte[0])).with(staff()).with(csrf()))
                .andExpect(status().isSeeOther());

        assertThat(dishes.count()).isEqualTo(4);
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @AfterEach
    void resetSpy() {
        reset(photos);
    }

    // ---- Feature 008 User Story 3: clear messages for mistakes, nothing half-saved (T044) ----

    /** The add form with Hawawshi's values, one field replaced. */
    private static MockMultipartHttpServletRequestBuilder withOneWrong(String field, String value) {
        MockMultipartHttpServletRequestBuilder request = multipart("/admin/dishes/new");
        String[][] values = {
            {"name", "Hawawshi with Cheese"},
            {"description", "Spiced minced meat baked in bread, with melted cheese"},
            {"category", "SANDWICHES"}, {"portion", "SANDWICH"}, {"price", "38.50"}, {"stock", "20"}};
        for (String[] pair : values) {
            request.param(pair[0], pair[0].equals(field) ? value : pair[1]);
        }
        return request.param("visible", "on");
    }

    @ParameterizedTest(name = "{0} = \"{1}\"")
    @CsvSource(delimiter = '|', value = {
        "name|K|Enter a dish name (2 to 80 characters).",
        "name|' koshari '|A dish with this name already exists.",
        "name|Fatta|A dish with this name already exists.",
        "description|''|Enter a description (2 to 300 characters).",
        "category|''|Choose a category.",
        "portion|''|Choose a portion.",
        "price|5.555|Enter a price from 0.01 to 10,000.00 with up to 2 decimals.",
        "stock|20000|Stock must be 0 to 10,000."})
    @DisplayName("Each wrong value (quickstart §4): its exact message under its field, marked and focused, the other values kept, nothing saved")
    void eachWrongValue(String field, String value, String message) throws Exception {
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();

        String html = html(mockMvc.perform(withOneWrong(field, value).file(new MockMultipartFile("photo", "phone.jpg",
                        "image/jpeg", TestPhotos.smallJpeg())).with(staff()).with(csrf()))
                .andExpect(status().isOk()).andReturn());

        assertThat(html)
                .contains("<p id=\"dish-" + field + "-error\" class=\"field__error\" role=\"alert\" data-field-error=\""
                        + field + "\">" + message + "</p>")
                .containsPattern("<(input|textarea|select) id=\"dish-" + field + "\"[^>]*aria-invalid=\"true\""
                        + "[^>]*aria-describedby=\"dish-" + field + "-error\"[^>]*autofocus");
        assertThat(html.split("role=\"alert\" data-field-error=\"[a-z]+\">[^<]", -1).length - 1)
                .as("only this field has a message").isEqualTo(1);
        if (!field.equals("name")) {
            assertThat(html).contains("value=\"Hawawshi with Cheese\"");
        }
        if (!field.equals("price")) {
            assertThat(html).contains("value=\"38.50\"");
        }
        if (!field.equals("category")) {
            assertThat(html).containsPattern("<option value=\"SANDWICHES\"\\s+selected");
        }
        assertThat(html).containsPattern("<input id=\"dish-photo\" name=\"photo\" type=\"file\"[^>]*>")
                .doesNotContainPattern("<input id=\"dish-photo\"[^>]*value=");
        assertThat(dishes.count()).isEqualTo(3);
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("Several wrong fields: every message is shown, and focus is on the first in form order")
    void severalWrongFields() throws Exception {
        String html = html(mockMvc.perform(addDish("K", "SANDWICHES", "", "abc", "-1", true)
                        .with(staff()).with(csrf()))
                .andExpect(status().isOk()).andReturn());

        assertThat(html).contains(UserMessages.DISH_NAME_INVALID).contains(UserMessages.CHOOSE_PORTION)
                .contains(UserMessages.PRICE_INVALID).contains(UserMessages.STOCK_INVALID)
                .containsPattern("<input id=\"dish-name\"[^>]*autofocus");
        assertThat(html.split("\\sautofocus", -1).length - 1).as("one field focused").isEqualTo(1);
        assertThat(dishes.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("Valid fields with a WebP photo: \"Choose a JPG or PNG photo.\", and no dish added")
    void validFieldsWrongPhoto() throws Exception {
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();

        String html = html(mockMvc.perform(hawawshiWithCheese().file(new MockMultipartFile("photo", "photo.webp",
                        "image/webp", TestPhotos.webp())).with(staff()).with(csrf()))
                .andExpect(status().isOk()).andReturn());

        assertThat(html).contains("data-field-error=\"photo\">" + UserMessages.PHOTO_TYPE_INVALID + "</p>");
        assertThat(dishes.count()).isEqualTo(3);
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("A 15 MB photo: \"The photo must be 10 MB or smaller.\", and no dish added")
    void fifteenMegabytePhoto() throws Exception {
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();
        byte[] big = java.util.Arrays.copyOf(TestPhotos.smallJpeg(), 15 * 1024 * 1024);

        String html = html(mockMvc.perform(hawawshiWithCheese().file(new MockMultipartFile("photo", "big.jpg",
                        "image/jpeg", big)).with(staff()).with(csrf()))
                .andExpect(status().isOk()).andReturn());

        assertThat(html).contains("data-field-error=\"photo\">" + UserMessages.PHOTO_TOO_LARGE + "</p>")
                .containsPattern("<input id=\"dish-photo\"[^>]*aria-invalid=\"true\"[^>]*autofocus");
        assertThat(dishes.count()).isEqualTo(3);
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("The photo folder can't be written: the friendly server-error answer with no details, no dish and no file")
    void folderNotWritable() throws Exception {
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();
        doThrow(new PhotoStorageException("Photo folder not writable", null)).when(photos).write(anyLong(), any());

        String body = html(mockMvc.perform(hawawshiWithCheese().file(new MockMultipartFile("photo", "phone.jpg",
                        "image/jpeg", TestPhotos.smallJpeg())).with(staff()).with(csrf()))
                .andExpect(status().isInternalServerError()).andReturn());

        assertThat(body).doesNotContain("Exception").doesNotContain("not writable")
                .doesNotContain(folder.path().toString());
        assertThat(dishes.count()).isEqualTo(3);
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }
}
