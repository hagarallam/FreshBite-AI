package com.freshbite.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

/**
 * Where uploaded photos are kept (specs/008 data-model.md {@code Dish photo} Folder and the
 * start-up rule; FR-016; research.md R2).
 */
@DisplayName("Photo folder: from FRESHBITE_PHOTO_DIR, required in staging and prod, a temporary folder locally")
class PhotoFolderTest {

    @TempDir
    Path temp;

    private static MockEnvironment profiles(String... active) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(active);
        return environment;
    }

    @ParameterizedTest(name = "profiles {0}")
    @ValueSource(strings = {"staging", "prod", "mysql,staging", "mysql,prod"})
    @DisplayName("In staging and prod an empty FRESHBITE_PHOTO_DIR stops the start, with a message naming it")
    void requiredInStagingAndProd(String active) {
        assertThatThrownBy(() -> new PhotoFolder("", profiles(active.split(","))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("FRESHBITE_PHOTO_DIR must be set in the staging and prod profiles");
        assertThatThrownBy(() -> new PhotoFolder("   ", profiles(active.split(","))))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new PhotoFolder(null, profiles(active.split(","))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Locally an empty setting gives a new temporary folder that can be written, deleted when the site stops")
    void temporaryFolderLocally() throws IOException {
        PhotoFolder first = new PhotoFolder("", profiles());
        PhotoFolder second = new PhotoFolder("", profiles("mysql"));
        try {
            assertThat(first.path()).isDirectory().isWritable();
            assertThat(first.path().getFileName().toString()).startsWith("freshbite-photos-");
            assertThat(second.path()).isNotEqualTo(first.path());
            Files.write(first.path().resolve("1.jpg"), new byte[] {1, 2, 3});
        } finally {
            first.close();
            second.close();
        }
        assertThat(first.path()).doesNotExist();
        assertThat(second.path()).doesNotExist();
    }

    @Test
    @DisplayName("A set folder that does not exist yet is created, in any profile, and is never deleted at stop")
    void setFolderIsCreated() {
        Path folder = temp.resolve("data").resolve("photos");

        PhotoFolder photoFolder = new PhotoFolder(folder.toString(), profiles("staging"));
        photoFolder.close();

        assertThat(photoFolder.path()).isEqualTo(folder.toAbsolutePath().normalize());
        assertThat(folder).isDirectory();
    }

    @Test
    @DisplayName("Spaces around the setting are ignored")
    void settingIsTrimmed() {
        Path folder = temp.resolve("photos");

        assertThat(new PhotoFolder("  " + folder + "  ", profiles("prod")).path())
                .isEqualTo(folder.toAbsolutePath().normalize());
    }

    @Test
    @DisplayName("A folder that can't be created or written stops the start with a clear message")
    void notWritable() throws IOException {
        Path file = Files.writeString(temp.resolve("not-a-folder.txt"), "x");

        assertThatThrownBy(() -> new PhotoFolder(file.resolve("photos").toString(), profiles()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Photo folder not writable");
        assertThatThrownBy(() -> new PhotoFolder(file.toString(), profiles()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Photo folder not writable");
    }

    @Test
    @DisplayName("No write-check file is left behind in the folder")
    void noCheckFileLeft() throws IOException {
        new PhotoFolder(temp.toString(), profiles());

        try (var files = Files.list(temp)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    @DisplayName("application.properties reads the folder only from FRESHBITE_PHOTO_DIR and holds no folder path")
    void propertiesFile() throws IOException {
        String properties = Files.readString(Path.of("src", "main", "resources", "application.properties"),
                StandardCharsets.UTF_8);

        assertThat(properties).contains("freshbite.photos.dir=${FRESHBITE_PHOTO_DIR:}")
                .doesNotContain("/data/photos").doesNotContain("C:\\");
    }
}
