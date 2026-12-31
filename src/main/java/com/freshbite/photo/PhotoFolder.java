package com.freshbite.photo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/**
 * The folder that holds the uploaded dish photos (specs/008 data-model.md {@code Dish photo} Folder;
 * research.md R2). It comes only from {@code FRESHBITE_PHOTO_DIR}:
 * <ul>
 * <li>staging and prod refuse to start without it, so photos are never written to a disk that is
 * thrown away at the next deploy;</li>
 * <li>locally, when it is empty, a new temporary folder is used and deleted when the site stops;</li>
 * <li>the folder is created when missing and must be writable, or the site does not start.</li>
 * </ul>
 */
@Component
public class PhotoFolder {

    private static final Logger log = LoggerFactory.getLogger(PhotoFolder.class);

    static final String MISSING = "FRESHBITE_PHOTO_DIR must be set in the staging and prod profiles";
    static final String NOT_WRITABLE = "Photo folder not writable";

    private final Path path;
    private final boolean temporary;

    public PhotoFolder(@Value("${freshbite.photos.dir:}") String setting, Environment environment) {
        String dir = setting == null ? "" : setting.strip();
        if (dir.isEmpty()) {
            if (environment.acceptsProfiles(Profiles.of("staging | prod"))) {
                throw new IllegalStateException(MISSING);
            }
            try {
                this.path = Files.createTempDirectory("freshbite-photos-").toAbsolutePath().normalize();
            } catch (IOException e) {
                throw new IllegalStateException(NOT_WRITABLE, e);
            }
            this.temporary = true;
        } else {
            this.path = resolve(dir);
            this.temporary = false;
        }
        checkWritable(path);
        log.info("Photo folder: {}{}", path, temporary ? " (temporary, deleted when the site stops)" : "");
    }

    /** The folder, absolute and normalised. */
    public Path path() {
        return path;
    }

    /** Deletes the folder only when it is the local temporary one. */
    @PreDestroy
    public void close() {
        if (!temporary || !Files.exists(path)) {
            return;
        }
        try (Stream<Path> files = Files.walk(path)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException e) {
                    log.warn("Could not delete a temporary photo file");
                }
            });
        } catch (IOException e) {
            log.warn("Could not delete the temporary photo folder");
        }
    }

    private static Path resolve(String dir) {
        Path folder;
        try {
            folder = Path.of(dir).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            throw new IllegalStateException(NOT_WRITABLE + ": the setting is not a valid folder", e);
        }
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            throw new IllegalStateException(NOT_WRITABLE + ": " + folder, e);
        }
        return folder;
    }

    /** Writes and deletes a small file, so a read-only volume stops the start, not the first upload. */
    private static void checkWritable(Path folder) {
        if (!Files.isDirectory(folder)) {
            throw new IllegalStateException(NOT_WRITABLE + ": " + folder);
        }
        try {
            Path probe = Files.createTempFile(folder, ".write-check-", ".tmp");
            Files.delete(probe);
        } catch (IOException e) {
            throw new IllegalStateException(NOT_WRITABLE + ": " + folder, e);
        }
    }
}
