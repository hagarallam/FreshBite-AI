package com.freshbite.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Tests run without {@code FRESHBITE_PHOTO_DIR}, so each Spring test context gets its own new
 * temporary photo folder (research.md R2). Test classes that share a context empty the folder first
 * with {@link #clear(Path)}, so no photo from another class is left behind.
 */
public final class PhotoFolderTestSupport {

    private PhotoFolderTestSupport() {
    }

    /** Deletes every file in the folder (the folder itself stays). */
    public static void clear(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The names of the files in the folder, sorted. */
    public static java.util.List<String> names(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
