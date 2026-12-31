package com.freshbite.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.freshbite.admin.AddDishResult;
import com.freshbite.admin.AdminMenuService;
import com.freshbite.admin.NewDishForm;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.support.MutableClockConfig;
import com.freshbite.support.PhotoFolderTestSupport;
import com.freshbite.support.TestPhotos;

/**
 * Keeping photos as files (specs/008 data-model.md {@code Dish photo} File name, Version, Ignored and
 * the photo index; research.md R2, R9, R10; FR-013, FR-016, FR-019).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Photo files: one JPEG per dish, replaced in one step, found again after a restart, never half-saved")
class DishPhotoServiceTest {

    @MockitoSpyBean
    private DishPhotoService photos;

    @Autowired
    private PhotoFolder folder;

    @Autowired
    private AdminMenuService menuService;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    private final DishPhotoProcessor processor = new DishPhotoProcessor();

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        PhotoFolderTestSupport.clear(folder.path());
        photos.loadIndex();
    }

    @AfterEach
    void resetSpy() {
        reset(photos);
    }

    private byte[] photo(int width, int height) {
        return ((PhotoCheck.Accepted) processor.process(TestPhotos.jpeg(TestPhotos.marked(width, height)))).jpeg();
    }

    private MenuItem dish(String name) {
        return dishes.save(new MenuItem(name, "Fake description", Category.MAINS,
                new java.math.BigDecimal("50.00"), 5, true));
    }

    private static NewDishForm form(String name) {
        return new NewDishForm(name, "Fake description", "MAINS", "PLATE", "50", "5", "on");
    }

    private Path file(long id) {
        return folder.path().resolve(id + ".jpg");
    }

    @Test
    @DisplayName("Saving writes {id}.jpg with no .tmp file left, and the photo gets a versioned address")
    void saveWritesTheFile() throws IOException {
        long id = dish("Koshari").getId();
        byte[] jpeg = photo(400, 300);

        long version = photos.save(id, jpeg);

        assertThat(Files.readAllBytes(file(id))).isEqualTo(jpeg);
        assertThat(PhotoFolderTestSupport.names(folder.path())).containsExactly(id + ".jpg");
        assertThat(photos.version(id)).hasValue(version);
        assertThat(photos.url(id)).isEqualTo("/dish-photos/" + id + "?v=" + version);
        assertThat(Files.getLastModifiedTime(file(id)).toMillis()).isEqualTo(version);
    }

    @Test
    @DisplayName("A second photo replaces the first: one file, the new bytes, a new version")
    void secondSaveReplaces() throws IOException {
        long id = dish("Koshari").getId();
        long first = photos.save(id, photo(400, 300));
        byte[] newer = photo(300, 300);

        long second = photos.save(id, newer);

        assertThat(second).isGreaterThan(first);
        assertThat(Files.readAllBytes(file(id))).isEqualTo(newer);
        assertThat(PhotoFolderTestSupport.names(folder.path())).containsExactly(id + ".jpg");
    }

    @Test
    @DisplayName("Two saves in the same millisecond still get different versions, also after the index is rebuilt")
    void sameMillisecondGetsANewVersion() {
        long id = dish("Koshari").getId();

        long first = photos.save(id, photo(400, 300));
        long second = photos.save(id, photo(300, 300));
        photos.loadIndex();

        assertThat(second).isEqualTo(first + 1);
        assertThat(photos.version(id)).hasValue(second);
    }

    @Test
    @DisplayName("Removing deletes the file and the address; removing again changes nothing")
    void remove() {
        long id = dish("Koshari").getId();
        photos.save(id, photo(400, 300));

        assertThat(photos.remove(id)).isTrue();
        assertThat(file(id)).doesNotExist();
        assertThat(photos.version(id)).isEmpty();
        assertThat(photos.url(id)).isNull();
        assertThat(photos.remove(id)).isFalse();
    }

    @Test
    @DisplayName("At start-up the index is built from {id}.jpg files only; other files in the folder are ignored")
    void indexIsRebuiltFromTheFolder() throws IOException {
        byte[] jpeg = photo(300, 300);
        Files.write(folder.path().resolve("7.jpg"), jpeg);
        Files.write(folder.path().resolve("notes.txt"), new byte[] {1});
        Files.write(folder.path().resolve("5.jpg.tmp"), jpeg);
        Files.write(folder.path().resolve("abc.jpg"), jpeg);
        Files.write(folder.path().resolve("-3.jpg"), jpeg);

        photos.loadIndex();

        assertThat(photos.version(7)).isPresent();
        assertThat(photos.version(5)).isEmpty();
        assertThat(photos.version(3)).isEmpty();
        assertThat(photos.read(7)).hasValue(jpeg);
    }

    @Test
    @DisplayName("A photo file left over from an older database never appears on a newly added dish")
    void leftOverFileIsNotShownOnANewDish() throws IOException {
        long last = dish("Koshari").getId();
        byte[] old = photo(400, 300);
        for (long id = last + 1; id <= last + 3; id++) {
            Files.write(file(id), old);
        }
        photos.loadIndex();

        AddDishResult plain = menuService.add(form("Fatta"), null);
        AddDishResult withPhoto = menuService.add(form("Mahshi"), new MockMultipartFile("photo", "x.jpg",
                "image/jpeg", TestPhotos.jpeg(TestPhotos.marked(300, 300))));

        long plainId = ((AddDishResult.Added) plain).dishId();
        long photoId = ((AddDishResult.Added) withPhoto).dishId();
        assertThat(plainId).isBetween(last + 1, last + 3);
        assertThat(photoId).isBetween(last + 1, last + 3);
        assertThat(file(plainId)).doesNotExist();
        assertThat(photos.url(plainId)).isNull();
        assertThat(Files.readAllBytes(file(photoId))).isNotEqualTo(old);
        assertThat(photos.url(photoId)).isNotNull();
    }

    @Test
    @DisplayName("A dish added with a photo has its file and its address once the dish is saved")
    void addWithPhoto() {
        AddDishResult result = menuService.add(form("Hawawshi with Cheese"), new MockMultipartFile("photo",
                "phone.jpg", "image/jpeg", TestPhotos.jpeg(TestPhotos.marked(600, 400))));

        long id = ((AddDishResult.Added) result).dishId();
        assertThat(file(id)).exists();
        assertThat(photos.url(id)).startsWith("/dish-photos/" + id + "?v=");
    }

    @Test
    @DisplayName("If the photo can't be written, the dish is not saved either")
    void failedWriteSavesNoDish() {
        doThrow(new UncheckedIOException(new IOException("disk full"))).when(photos).write(anyLong(), any());

        assertThatThrownBy(() -> menuService.add(form("Hawawshi with Cheese"), new MockMultipartFile("photo",
                "phone.jpg", "image/jpeg", TestPhotos.smallJpeg())))
                .isInstanceOf(UncheckedIOException.class);

        assertThat(dishes.count()).isZero();
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("If saving the dish fails after the photo was written, the photo file is deleted too")
    void rolledBackAddLeavesNoFile() {
        doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("forced failure after the file was written");
        }).when(photos).write(anyLong(), any());

        assertThatThrownBy(() -> menuService.add(form("Hawawshi with Cheese"), new MockMultipartFile("photo",
                "phone.jpg", "image/jpeg", TestPhotos.smallJpeg())))
                .isInstanceOf(IllegalStateException.class);

        assertThat(dishes.count()).isZero();
        assertThat(PhotoFolderTestSupport.names(folder.path())).isEmpty();
    }

    @Test
    @DisplayName("Two uploads to one dish at the same moment leave one complete JPEG, one of the two")
    void twoUploadsAtOnce() throws Exception {
        long id = dish("Koshari").getId();
        byte[] a = photo(400, 300);
        byte[] b = photo(300, 300);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                CountDownLatch start = new CountDownLatch(1);
                List<Future<Long>> saves = new ArrayList<>();
                for (byte[] jpeg : new byte[][] {a, b}) {
                    saves.add(pool.submit(() -> {
                        start.await();
                        return photos.save(id, jpeg);
                    }));
                }
                start.countDown();
                for (Future<Long> save : saves) {
                    save.get(30, TimeUnit.SECONDS);
                }
                byte[] stored = Files.readAllBytes(file(id));
                assertThat(Arrays.equals(stored, a) || Arrays.equals(stored, b)).isTrue();
                assertThat(TestPhotos.read(stored)).isNotNull();
                assertThat(PhotoFolderTestSupport.names(folder.path())).containsExactly(id + ".jpg");
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
