package com.freshbite.photo;

import static com.freshbite.support.TestPhotos.BLUE;
import static com.freshbite.support.TestPhotos.GREEN;
import static com.freshbite.support.TestPhotos.RED;
import static com.freshbite.support.TestPhotos.near;
import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.freshbite.common.UserMessages;
import com.freshbite.support.TestPhotos;

/**
 * Turning an upload into the photo customers get (specs/008 data-model.md {@code Dish photo} Content,
 * Size check, Kind check and Real picture check; research.md R4, R5; FR-010 to FR-012).
 */
@DisplayName("Dish photos: only real JPG/PNG up to 10 MB; customers get the centre square, at most 800 px and 150 KB, the right way up, with no hidden details")
class DishPhotoProcessorTest {

    private final DishPhotoProcessor processor = new DishPhotoProcessor();

    private BufferedImage accepted(byte[] upload) {
        PhotoCheck check = processor.process(upload);
        assertThat(check).isInstanceOf(PhotoCheck.Accepted.class);
        byte[] jpeg = ((PhotoCheck.Accepted) check).jpeg();
        assertThat(jpeg.length).isLessThanOrEqualTo(DishPhotoProcessor.MAX_OUTPUT_BYTES);
        assertThat(jpeg[0]).isEqualTo((byte) 0xFF);
        assertThat(jpeg[1]).isEqualTo((byte) 0xD8);
        BufferedImage image = TestPhotos.read(jpeg);
        assertThat(image).isNotNull();
        assertThat(image.getWidth()).isEqualTo(image.getHeight());
        return image;
    }

    private String refused(byte[] upload) {
        PhotoCheck check = processor.process(upload);
        assertThat(check).isInstanceOf(PhotoCheck.Refused.class);
        return ((PhotoCheck.Refused) check).message();
    }

    /** Green inside, blue at the top-left, and no red anywhere along the edges. */
    private static void showsTheCentreSquareRightWayUp(BufferedImage photo) {
        int s = photo.getWidth();
        int edge = Math.max(2, s / 40);
        assertThat(near(photo.getRGB(edge, edge), BLUE)).as("blue at the top-left").isTrue();
        assertThat(near(photo.getRGB(s - 1 - edge, s - 1 - edge), GREEN)).as("green at the bottom-right").isTrue();
        assertThat(near(photo.getRGB(s - 1 - edge, edge), GREEN)).as("green at the top-right").isTrue();
        assertThat(near(photo.getRGB(edge, s - 1 - edge), GREEN)).as("green at the bottom-left").isTrue();
        for (int i = edge; i < s - edge; i += Math.max(1, s / 20)) {
            assertThat(near(photo.getRGB(i, s - 1 - edge), RED)).as("no red at the bottom edge").isFalse();
            assertThat(near(photo.getRGB(s - 1 - edge, i), RED)).as("no red at the right edge").isFalse();
        }
    }

    @Test
    @DisplayName("A JPG photo is accepted and comes out as a square JPEG")
    void jpegAccepted() {
        assertThat(accepted(TestPhotos.smallJpeg()).getWidth()).isEqualTo(300);
    }

    @Test
    @DisplayName("A PNG photo is accepted and comes out as a JPEG")
    void pngAccepted() {
        assertThat(accepted(TestPhotos.smallPng()).getWidth()).isEqualTo(300);
    }

    @Test
    @DisplayName("A landscape photo keeps its centre square: the left and right edges are cut off")
    void landscapeCentreSquare() {
        BufferedImage photo = accepted(TestPhotos.jpeg(TestPhotos.marked(600, 400)));

        assertThat(photo.getWidth()).isEqualTo(400);
        showsTheCentreSquareRightWayUp(photo);
    }

    @Test
    @DisplayName("A portrait photo keeps its centre square: the top and bottom are cut off")
    void portraitCentreSquare() {
        BufferedImage photo = accepted(TestPhotos.png(TestPhotos.marked(400, 640)));

        assertThat(photo.getWidth()).isEqualTo(400);
        showsTheCentreSquareRightWayUp(photo);
    }

    @Test
    @DisplayName("A 3000 x 500 panorama keeps its middle 500 x 500")
    void panorama() {
        BufferedImage photo = accepted(TestPhotos.jpeg(TestPhotos.marked(3000, 500)));

        assertThat(photo.getWidth()).isEqualTo(500);
        showsTheCentreSquareRightWayUp(photo);
    }

    @Test
    @DisplayName("A small 300 x 300 photo is never enlarged")
    void neverEnlarged() {
        assertThat(accepted(TestPhotos.jpeg(TestPhotos.marked(300, 300))).getWidth()).isEqualTo(300);
    }

    @Test
    @DisplayName("A big photo is scaled down to 800 x 800")
    void scaledTo800() {
        BufferedImage photo = accepted(TestPhotos.jpeg(TestPhotos.marked(2400, 1800)));

        assertThat(photo.getWidth()).isEqualTo(DishPhotoProcessor.SIDE);
        showsTheCentreSquareRightWayUp(photo);
    }

    @Test
    @DisplayName("A noisy photo that compresses badly still comes out at most 150 KB (153,600 bytes)")
    void noisyPhotoUnder150Kb() {
        byte[] upload = TestPhotos.jpeg(TestPhotos.noisy(1800, 1200, 42), 0.9f);
        assertThat(upload.length).isLessThanOrEqualTo(DishPhotoProcessor.MAX_UPLOAD_BYTES);

        PhotoCheck check = processor.process(upload);

        assertThat(check).isInstanceOf(PhotoCheck.Accepted.class);
        assertThat(((PhotoCheck.Accepted) check).jpeg().length).isLessThanOrEqualTo(153_600);
    }

    @ParameterizedTest(name = "EXIF orientation {0}")
    @ValueSource(ints = {3, 6, 8})
    @DisplayName("A phone photo saved sideways or upside down (EXIF orientation 3, 6, 8) comes out the right way up")
    void orientation(int orientation) {
        BufferedImage display = TestPhotos.marked(600, 400);
        BufferedImage stored = switch (orientation) {
            case 3 -> TestPhotos.rotateHalf(display);
            case 6 -> TestPhotos.rotateCounterClockwise(display);
            default -> TestPhotos.rotateClockwise(display);
        };

        BufferedImage photo = accepted(TestPhotos.withExif(TestPhotos.jpeg(stored), orientation));

        assertThat(photo.getWidth()).isEqualTo(400);
        showsTheCentreSquareRightWayUp(photo);
    }

    @Test
    @DisplayName("Orientation 1 (normal) is left as it is")
    void orientationNormal() {
        showsTheCentreSquareRightWayUp(accepted(TestPhotos.withExif(TestPhotos.jpeg(TestPhotos.marked(600, 400)), 1)));
    }

    @Test
    @DisplayName("The photo customers get has no EXIF block, no camera model and no location")
    void noHiddenDetails() {
        byte[] upload = TestPhotos.withExif(TestPhotos.jpeg(TestPhotos.marked(600, 400)), 6);
        assertThat(TestPhotos.contains(upload, "Exif")).isTrue();
        assertThat(TestPhotos.contains(upload, TestPhotos.CAMERA_MODEL)).isTrue();

        byte[] jpeg = ((PhotoCheck.Accepted) processor.process(upload)).jpeg();

        assertThat(TestPhotos.contains(jpeg, "Exif")).isFalse();
        assertThat(TestPhotos.contains(jpeg, TestPhotos.CAMERA_MODEL)).isFalse();
        assertThat(TestPhotos.contains(jpeg, "MM\0*")).isFalse();
    }

    @Test
    @DisplayName("A transparent PNG background comes out white, not black")
    void transparencyIsWhite() {
        BufferedImage photo = accepted(TestPhotos.transparentPng(400));

        assertThat(near(photo.getRGB(10, 10), Color.WHITE)).isTrue();
        assertThat(near(photo.getRGB(200, 200), GREEN)).isTrue();
    }

    @Test
    @DisplayName("A photo of exactly 10 MB (10,485,760 bytes) is accepted")
    void exactlyTenMegabytes() {
        byte[] upload = padded(TestPhotos.smallJpeg(), DishPhotoProcessor.MAX_UPLOAD_BYTES);

        assertThat(upload.length).isEqualTo(10_485_760);
        accepted(upload);
    }

    @Test
    @DisplayName("A photo of 10,485,761 bytes gets \"The photo must be 10 MB or smaller.\"")
    void overTenMegabytes() {
        byte[] upload = padded(TestPhotos.smallJpeg(), DishPhotoProcessor.MAX_UPLOAD_BYTES + 1);

        assertThat(refused(upload)).isEqualTo(UserMessages.PHOTO_TOO_LARGE);
        assertThat(DishPhotoProcessor.tooLarge(10_485_761L)).isTrue();
        assertThat(DishPhotoProcessor.tooLarge(10_485_760L)).isFalse();
    }

    @Test
    @DisplayName("A text file, a GIF, a WebP, an empty file or no file gets \"Choose a JPG or PNG photo.\"")
    void notAPhoto() {
        assertThat(refused(TestPhotos.fake())).isEqualTo(UserMessages.PHOTO_TYPE_INVALID);
        assertThat(refused(TestPhotos.gif())).isEqualTo(UserMessages.PHOTO_TYPE_INVALID);
        assertThat(refused(TestPhotos.webp())).isEqualTo(UserMessages.PHOTO_TYPE_INVALID);
        assertThat(refused(new byte[0])).isEqualTo(UserMessages.PHOTO_TYPE_INVALID);
        assertThat(refused(null)).isEqualTo(UserMessages.PHOTO_TYPE_INVALID);
    }

    @Test
    @DisplayName("A file that starts like a JPEG but is not a picture is refused without an error")
    void corruptJpeg() {
        assertThat(refused(TestPhotos.corruptJpeg())).isEqualTo(UserMessages.PHOTO_TYPE_INVALID);
        assertThat(refused(Arrays.copyOf(TestPhotos.smallPng(), 40))).isEqualTo(UserMessages.PHOTO_TYPE_INVALID);
    }

    @ParameterizedTest(name = "{0} x {1}")
    @org.junit.jupiter.params.provider.CsvSource({"0,10", "10,0", "20000,20000", "16385,100"})
    @DisplayName("A picture whose header says 0 px or more than 16,384 px is refused before it is decoded")
    void dimensionsOutOfRange(int width, int height) {
        assertThat(refused(TestPhotos.pngClaiming(width, height))).isEqualTo(UserMessages.PHOTO_TYPE_INVALID);
    }

    @Test
    @DisplayName("A large 8000 x 6000 phone photo is processed in under 3 seconds (a guard, not a benchmark)")
    void largePhotoIsQuick() {
        byte[] upload = TestPhotos.jpeg(TestPhotos.smooth(8000, 6000), 0.9f);
        assertThat(upload.length).isLessThanOrEqualTo(DishPhotoProcessor.MAX_UPLOAD_BYTES);

        long start = System.nanoTime();
        BufferedImage photo = accepted(upload);
        long millis = (System.nanoTime() - start) / 1_000_000;

        assertThat(photo.getWidth()).isEqualTo(800);
        assertThat(millis).isLessThan(3000);
    }

    /** The JPEG followed by zero bytes up to the given length (decoders stop at the end marker). */
    private static byte[] padded(byte[] jpeg, int length) {
        return Arrays.copyOf(jpeg, length);
    }
}
