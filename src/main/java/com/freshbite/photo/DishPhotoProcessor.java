package com.freshbite.photo;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import org.springframework.stereotype.Component;

import com.freshbite.common.UserMessages;

/**
 * Turns an upload into the photo customers get (specs/008 data-model.md {@code Dish photo} Content,
 * Size check, Kind check and Real picture check; research.md R4, R5). In this order:
 * <ol>
 * <li>the size (at most 10,485,760 bytes), then the first bytes (JPEG or PNG), then the width and
 * height from the header (1 to 16,384 px), all before the picture is decoded;</li>
 * <li>only the centre square is decoded, with subsampling for big photos;</li>
 * <li>painted on white (a transparent PNG background becomes white), scaled down in steps to at
 * most 800 px, never enlarged;</li>
 * <li>turned the right way up from the EXIF orientation;</li>
 * <li>written as a new JPEG at quality 0.85 stepping down to 0.50, then at 90% size, until it is
 * at most 153,600 bytes. Nothing of the upload's metadata (EXIF, camera, location) is copied.</li>
 * </ol>
 * The file name and the type the browser claims are never read. Only the JDK is used (SEC-8).
 */
@Component
public class DishPhotoProcessor {

    /** 10 MB, the largest upload accepted (F5). */
    public static final int MAX_UPLOAD_BYTES = 10_485_760;

    /** 150 KB, the largest photo customers download (PERF-1). */
    public static final int MAX_OUTPUT_BYTES = 153_600;

    /** The side of the stored square photo, at most. */
    public static final int SIDE = 800;

    static final int MAX_HEADER_SIDE = 16_384;

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    private static final int[] QUALITIES = {85, 80, 75, 70, 65, 60, 55, 50};
    private static final int MAX_SHRINKS = 20;

    /** True when a file of this many bytes is over the 10 MB limit. */
    public static boolean tooLarge(long bytes) {
        return bytes > MAX_UPLOAD_BYTES;
    }

    public PhotoCheck process(byte[] upload) {
        if (upload != null && tooLarge(upload.length)) {
            return new PhotoCheck.Refused(UserMessages.PHOTO_TOO_LARGE);
        }
        String kind = kindOf(upload);
        if (kind == null) {
            return refusedType();
        }
        try {
            BufferedImage square = decodeCentreSquare(upload, kind);
            if (square == null) {
                return refusedType();
            }
            BufferedImage photo = scaleOnWhite(square, Math.min(SIDE, square.getWidth()));
            if ("jpeg".equals(kind)) {
                photo = orient(photo, ExifOrientation.of(upload));
            }
            return new PhotoCheck.Accepted(smallJpeg(photo));
        } catch (IOException | RuntimeException e) {
            // Not a picture the JDK can read (broken, cut short, an unusual colour type): the
            // same message as any other wrong file; nothing about the file is logged.
            return refusedType();
        }
    }

    private static PhotoCheck refusedType() {
        return new PhotoCheck.Refused(UserMessages.PHOTO_TYPE_INVALID);
    }

    /** "jpeg" or "png" from the first bytes only; null for anything else. */
    private static String kindOf(byte[] upload) {
        if (startsWith(upload, JPEG)) {
            return "jpeg";
        }
        if (startsWith(upload, PNG)) {
            return "png";
        }
        return null;
    }

    private static boolean startsWith(byte[] bytes, byte[] signature) {
        if (bytes == null || bytes.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (bytes[i] != signature[i]) {
                return false;
            }
        }
        return true;
    }

    /** Checks the header size, then decodes only the centre square; null when the size is wrong. */
    private static BufferedImage decodeCentreSquare(byte[] upload, String kind) throws IOException {
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(kind);
        if (!readers.hasNext()) {
            return null;
        }
        ImageReader reader = readers.next();
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload))) {
            reader.setInput(input, true, true);
            int width = reader.getWidth(0);
            int height = reader.getHeight(0);
            if (width < 1 || height < 1 || width > MAX_HEADER_SIDE || height > MAX_HEADER_SIDE) {
                return null;
            }
            int side = Math.min(width, height);
            ImageReadParam param = reader.getDefaultReadParam();
            param.setSourceRegion(new java.awt.Rectangle((width - side) / 2, (height - side) / 2, side, side));
            // Keep about twice the final size, so the last steps can scale down smoothly.
            int step = Math.max(1, side / (SIDE * 2));
            param.setSourceSubsampling(step, step, 0, 0);
            return reader.read(0, param);
        } finally {
            reader.dispose();
        }
    }

    /** Paints the picture on white and scales it down in halves, then to {@code target} px. */
    private static BufferedImage scaleOnWhite(BufferedImage source, int target) {
        int side = Math.min(source.getWidth(), source.getHeight());
        BufferedImage current = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = current.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, side, side);
            g.drawImage(source, 0, 0, side, side, 0, 0, side, side, null);
        } finally {
            g.dispose();
        }
        while (current.getWidth() > target) {
            int next = Math.max(target, current.getWidth() / 2);
            current = resized(current, next);
        }
        return current;
    }

    private static BufferedImage resized(BufferedImage source, int side) {
        BufferedImage result = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = result.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, 0, 0, side, side, null);
        } finally {
            g.dispose();
        }
        return result;
    }

    /** Turns the square the right way up for EXIF orientation 1 to 8. */
    static BufferedImage orient(BufferedImage square, int orientation) {
        if (orientation <= ExifOrientation.NORMAL || orientation > 8) {
            return square;
        }
        int n = square.getWidth();
        int last = n - 1;
        BufferedImage result = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int rgb = switch (orientation) {
                    case 2 -> square.getRGB(last - x, y);
                    case 3 -> square.getRGB(last - x, last - y);
                    case 4 -> square.getRGB(x, last - y);
                    case 5 -> square.getRGB(y, x);
                    case 6 -> square.getRGB(y, last - x);
                    case 7 -> square.getRGB(last - y, last - x);
                    default -> square.getRGB(last - y, x);
                };
                result.setRGB(x, y, rgb);
            }
        }
        return result;
    }

    /** A new JPEG of at most 153,600 bytes, with no metadata from the upload. */
    private static byte[] smallJpeg(BufferedImage photo) throws IOException {
        BufferedImage current = photo;
        for (int shrink = 0; shrink <= MAX_SHRINKS; shrink++) {
            for (int quality : QUALITIES) {
                byte[] jpeg = encode(current, quality / 100f);
                if (jpeg.length <= MAX_OUTPUT_BYTES) {
                    return jpeg;
                }
            }
            current = resized(current, Math.max(1, current.getWidth() * 9 / 10));
        }
        throw new IOException("Photo could not be made small enough");
    }

    private static byte[] encode(BufferedImage image, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream output = new MemoryCacheImageOutputStream(out)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.setOutput(output);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
