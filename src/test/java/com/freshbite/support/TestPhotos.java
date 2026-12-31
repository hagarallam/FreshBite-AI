package com.freshbite.support;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Pictures made inside the tests (specs/008 tasks.md T018): no binary test files are committed.
 *
 * <p>{@link #marked(int, int)} draws a picture whose <b>centre square</b> is green with a blue block in
 * its top-left corner, and everything outside the centre square red. After processing, a correct
 * photo is green, has blue at its top-left and no red at all.
 */
public final class TestPhotos {

    public static final Color RED = new Color(220, 30, 30);
    public static final Color GREEN = new Color(30, 170, 60);
    public static final Color BLUE = new Color(30, 60, 220);

    /** A model name written into the EXIF block, so tests can check it is gone. */
    public static final String CAMERA_MODEL = "FakePhone X1 Pro";

    private TestPhotos() {
    }

    /** Red outside the centre square, green inside it, and a blue block in its top-left corner. */
    public static BufferedImage marked(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(RED);
        g.fillRect(0, 0, width, height);
        int side = Math.min(width, height);
        int left = (width - side) / 2;
        int top = (height - side) / 2;
        g.setColor(GREEN);
        g.fillRect(left, top, side, side);
        g.setColor(BLUE);
        g.fillRect(left, top, side / 4, side / 4);
        g.dispose();
        return image;
    }

    /** A smooth picture that compresses well (big but small on disk). */
    public static BufferedImage smooth(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = image.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(200, 140, 60), width, height, new Color(90, 50, 20)));
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }

    /** Random coloured pixels: the hardest case for a small JPEG. */
    public static BufferedImage noisy(int width, int height, long seed) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(seed);
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                row[x] = random.nextInt(0x1000000);
            }
            image.setRGB(0, y, width, 1, row, 0, width);
        }
        return image;
    }

    /** A PNG picture with a fully transparent background and a small green square in the middle. */
    public static byte[] transparentPng(int side) {
        BufferedImage image = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(GREEN);
        g.fillRect(side * 3 / 8, side * 3 / 8, side / 4, side / 4);
        g.dispose();
        return png(image);
    }

    public static byte[] jpeg(BufferedImage image) {
        return jpeg(image, 0.92f);
    }

    public static byte[] jpeg(BufferedImage image, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    public static byte[] png(BufferedImage image) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** A small valid JPEG (a marked 400 x 300 picture). */
    public static byte[] smallJpeg() {
        return jpeg(marked(400, 300));
    }

    /** A small valid PNG (a marked 300 x 400 picture). */
    public static byte[] smallPng() {
        return png(marked(300, 400));
    }

    /**
     * The JPEG with an EXIF block added right after its start marker: the orientation, a camera model and
     * a GPS block with a latitude (big-endian TIFF, as many phones write it).
     */
    public static byte[] withExif(byte[] jpeg, int orientation) {
        byte[] model = (CAMERA_MODEL + "\0").getBytes(StandardCharsets.US_ASCII);
        // TIFF: header (8) + IFD0 with 3 entries (2 + 3*12 + 4 = 42) + model + GPS IFD (2 + 12 + 4 = 18)
        int ifd0 = 8;
        int modelOffset = ifd0 + 42;
        int gpsOffset = modelOffset + model.length;
        ByteBuffer tiff = ByteBuffer.allocate(gpsOffset + 18);
        tiff.put((byte) 'M').put((byte) 'M').putShort((short) 42).putInt(ifd0);
        tiff.putShort((short) 3);
        tiff.putShort((short) 0x0110).putShort((short) 2).putInt(model.length).putInt(modelOffset); // Model
        tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1)
                .putShort((short) orientation).putShort((short) 0);                                   // Orientation
        tiff.putShort((short) 0x8825).putShort((short) 4).putInt(1).putInt(gpsOffset);                // GPS IFD
        tiff.putInt(0);
        tiff.put(model);
        tiff.putShort((short) 1);
        tiff.putShort((short) 0x0001).putShort((short) 2).putInt(2)
                .put((byte) 'N').put((byte) 0).putShort((short) 0);                                   // GPSLatitudeRef
        tiff.putInt(0);

        byte[] exifHeader = {'E', 'x', 'i', 'f', 0, 0};
        int length = 2 + exifHeader.length + tiff.capacity();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2);                                   // SOI
        out.write(0xFF);
        out.write(0xE1);                                         // APP1
        out.write(length >> 8);
        out.write(length & 0xFF);
        out.writeBytes(exifHeader);
        out.writeBytes(tiff.array());
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    /** Turns a picture a quarter turn clockwise. */
    public static BufferedImage rotateClockwise(BufferedImage source) {
        int w = source.getWidth();
        int h = source.getHeight();
        BufferedImage out = new BufferedImage(h, w, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.setRGB(h - 1 - y, x, source.getRGB(x, y));
            }
        }
        return out;
    }

    public static BufferedImage rotateHalf(BufferedImage source) {
        return rotateClockwise(rotateClockwise(source));
    }

    public static BufferedImage rotateCounterClockwise(BufferedImage source) {
        return rotateClockwise(rotateHalf(source));
    }

    public static byte[] fake() {
        return "This is a text file pretending to be a photo.\n".repeat(20).getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] gif() {
        byte[] bytes = new byte[64];
        System.arraycopy("GIF89a".getBytes(StandardCharsets.US_ASCII), 0, bytes, 0, 6);
        return bytes;
    }

    public static byte[] webp() {
        byte[] bytes = new byte[64];
        System.arraycopy("RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.US_ASCII), 0, bytes, 0, 16);
        return bytes;
    }

    /** The JPEG start marker followed by nonsense: says JPEG, is not a picture. */
    public static byte[] corruptJpeg() {
        byte[] bytes = new byte[2048];
        new Random(7).nextBytes(bytes);
        bytes[0] = (byte) 0xFF;
        bytes[1] = (byte) 0xD8;
        bytes[2] = (byte) 0xFF;
        bytes[3] = (byte) 0xE0;
        return bytes;
    }

    /** A real PNG whose header is changed to claim the given size (it can't be decoded). */
    public static byte[] pngClaiming(int width, int height) {
        byte[] bytes = png(marked(4, 4)).clone();
        // IHDR data starts after the 8-byte signature, the 4-byte length and the 4-byte type.
        ByteBuffer.wrap(bytes, 16, 8).putInt(width).putInt(height);
        return bytes;
    }

    public static BufferedImage read(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** True when the colour is close to the expected one (JPEG changes colours a little). */
    public static boolean near(int rgb, Color expected) {
        Color actual = new Color(rgb);
        return Math.abs(actual.getRed() - expected.getRed()) < 40
                && Math.abs(actual.getGreen() - expected.getGreen()) < 40
                && Math.abs(actual.getBlue() - expected.getBlue()) < 40;
    }

    /** Whether the bytes contain the given ASCII text anywhere. */
    public static boolean contains(byte[] bytes, String text) {
        return new String(bytes, StandardCharsets.ISO_8859_1).contains(text);
    }
}
