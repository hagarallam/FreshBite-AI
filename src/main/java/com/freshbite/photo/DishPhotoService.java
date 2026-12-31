package com.freshbite.photo;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;

/**
 * Keeps the uploaded photos as files {@code {dishId}.jpg} in the {@link PhotoFolder} (specs/008
 * data-model.md {@code Dish photo} File name, Version, Ignored and the photo index; research.md R2,
 * R9, R10):
 * <ul>
 * <li>the file name comes only from the {@code long} dish id, never from the upload;</li>
 * <li>a photo is written to {@code {id}.jpg.tmp} and then moved over {@code {id}.jpg} in one step, so
 * a customer never gets half a photo;</li>
 * <li>the version is the file's last-modified time, set to the later of now and the previous version
 * + 1 ms, so every save gets a new address;</li>
 * <li>the index ({@code dishId -> version}) is built from the folder at start-up and changes only
 * after the file step succeeded. Other files in the folder are ignored.</li>
 * </ul>
 * One lock per dish covers two uploads to the same dish at once.
 */
@Service
public class DishPhotoService {

    private static final Logger log = LoggerFactory.getLogger(DishPhotoService.class);

    private static final Pattern PHOTO_FILE = Pattern.compile("([0-9]{1,18})\\.jpg");
    static final String NOT_WRITABLE = "Photo folder not writable";

    private final PhotoFolder folder;
    private final Clock clock;
    private final Map<Long, Long> index = new ConcurrentHashMap<>();
    private final Map<Long, Object> locks = new ConcurrentHashMap<>();

    public DishPhotoService(PhotoFolder folder, Clock clock) {
        this.folder = folder;
        this.clock = clock;
    }

    /** Builds the index from the {@code {digits}.jpg} files in the folder (at start-up). */
    @PostConstruct
    public void loadIndex() {
        index.clear();
        try (Stream<Path> files = Files.list(folder.path())) {
            files.forEach(file -> {
                Matcher name = PHOTO_FILE.matcher(file.getFileName().toString());
                if (name.matches() && Files.isRegularFile(file)) {
                    try {
                        index.put(Long.parseLong(name.group(1)), Files.getLastModifiedTime(file).toMillis());
                    } catch (IOException e) {
                        log.warn("A photo file could not be read at start-up");
                    }
                }
            });
        } catch (IOException e) {
            throw new PhotoStorageException(NOT_WRITABLE, e);
        }
        log.info("Photo index loaded: {} photos", index.size());
    }

    /** Writes the photo and publishes its new address at once; returns the version. */
    public long save(long dishId, byte[] jpeg) {
        synchronized (lockOf(dishId)) {
            long version = write(dishId, jpeg);
            publish(dishId, version);
            return version;
        }
    }

    /**
     * Writes {@code {id}.jpg} in one step and returns its version, without changing the index (used
     * inside the add-dish transaction, research.md R10). Call {@link #publish} after the commit.
     *
     * @throws PhotoStorageException when the folder can't be written; the old file stays
     */
    public long write(long dishId, byte[] jpeg) {
        synchronized (lockOf(dishId)) {
            Path target = file(dishId);
            Path temp = folder.path().resolve(dishId + ".jpg.tmp");
            try {
                long version = nextVersion(dishId, target);
                Files.write(temp, jpeg);
                Files.setLastModifiedTime(temp, FileTime.fromMillis(version));
                move(temp, target);
                return version;
            } catch (IOException e) {
                deleteQuietly(temp);
                log.error("{}: the photo of dish {} was not saved", NOT_WRITABLE, dishId);
                throw new PhotoStorageException(NOT_WRITABLE, e);
            }
        }
    }

    /** Makes a written photo visible on the pages. */
    public void publish(long dishId, long version) {
        index.put(dishId, version);
    }

    /** Deletes the photo of a dish; false when it had none. */
    public boolean remove(long dishId) {
        synchronized (lockOf(dishId)) {
            boolean had = index.containsKey(dishId);
            try {
                had |= Files.deleteIfExists(file(dishId));
            } catch (IOException e) {
                log.error("{}: the photo of dish {} was not removed", NOT_WRITABLE, dishId);
                throw new PhotoStorageException(NOT_WRITABLE, e);
            }
            index.remove(dishId);
            return had;
        }
    }

    /**
     * Deletes a file left over for this id, for example after the database was restored from an
     * older backup, so a new dish never shows someone else's photo (FR-019).
     */
    public void clearLeftover(long dishId) {
        synchronized (lockOf(dishId)) {
            index.remove(dishId);
            deleteQuietly(file(dishId));
        }
    }

    /** Deletes a file written by a transaction that was rolled back. */
    public void discard(long dishId) {
        clearLeftover(dishId);
    }

    public OptionalLong version(long dishId) {
        Long version = index.get(dishId);
        return version == null ? OptionalLong.empty() : OptionalLong.of(version);
    }

    /** {@code /dish-photos/{id}?v={version}}, or null when the dish has no uploaded photo. */
    public String url(long dishId) {
        Long version = index.get(dishId);
        return version == null ? null : "/dish-photos/" + dishId + "?v=" + version;
    }

    /** The stored JPEG; empty when there is none. */
    public Optional<byte[]> read(long dishId) {
        if (!index.containsKey(dishId)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(file(dishId)));
        } catch (NoSuchFileException e) {
            return Optional.empty();
        } catch (IOException e) {
            log.warn("The photo of dish {} could not be read", dishId);
            return Optional.empty();
        }
    }

    private Path file(long dishId) {
        return folder.path().resolve(dishId + ".jpg");
    }

    private Object lockOf(long dishId) {
        return locks.computeIfAbsent(dishId, id -> new Object());
    }

    /** The later of now and the previous version + 1 ms, so the address always changes. */
    private long nextVersion(long dishId, Path target) throws IOException {
        long previous = index.getOrDefault(dishId, Long.MIN_VALUE);
        if (Files.exists(target)) {
            previous = Math.max(previous, Files.getLastModifiedTime(target).toMillis());
        }
        long now = clock.millis();
        return previous == Long.MIN_VALUE ? now : Math.max(now, previous + 1);
    }

    private static void move(Path temp, Path target) throws IOException {
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("A photo file could not be deleted");
        }
    }
}
