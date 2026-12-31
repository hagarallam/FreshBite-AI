package com.freshbite.photo;

/**
 * Reads the EXIF orientation (tag 0x0112) of a JPEG, so a phone photo taken sideways is turned the
 * right way up (specs/008 research.md R5). Only the APP1 "Exif" segment before the image data is
 * read, in both byte orders. Anything missing, out of range or broken gives 1 ("as stored").
 */
final class ExifOrientation {

    static final int NORMAL = 1;

    private static final int TAG_ORIENTATION = 0x0112;
    private static final int TYPE_SHORT = 3;

    private ExifOrientation() {
    }

    static int of(byte[] jpeg) {
        try {
            return read(jpeg);
        } catch (RuntimeException e) {
            return NORMAL;                        // a broken block is treated as "no orientation"
        }
    }

    private static int read(byte[] jpeg) {
        if (jpeg == null || jpeg.length < 4 || u8(jpeg, 0) != 0xFF || u8(jpeg, 1) != 0xD8) {
            return NORMAL;
        }
        int at = 2;
        while (at + 4 <= jpeg.length) {
            if (u8(jpeg, at) != 0xFF) {
                return NORMAL;
            }
            int marker = u8(jpeg, at + 1);
            if (marker == 0xD9 || marker == 0xDA) {
                return NORMAL;                    // end of image or start of the picture data
            }
            int length = (u8(jpeg, at + 2) << 8) | u8(jpeg, at + 3);
            int start = at + 4;
            int end = at + 2 + length;
            if (length < 2 || end > jpeg.length) {
                return NORMAL;
            }
            if (marker == 0xE1 && isExif(jpeg, start, end)) {
                return orientation(jpeg, start + 6, end);
            }
            at = end;
        }
        return NORMAL;
    }

    private static boolean isExif(byte[] b, int start, int end) {
        return end - start >= 14 && b[start] == 'E' && b[start + 1] == 'x' && b[start + 2] == 'i'
                && b[start + 3] == 'f' && b[start + 4] == 0 && b[start + 5] == 0;
    }

    /** Looks for the orientation in IFD0 of the TIFF block that starts at {@code tiff}. */
    private static int orientation(byte[] b, int tiff, int end) {
        boolean little;
        if (b[tiff] == 'I' && b[tiff + 1] == 'I') {
            little = true;
        } else if (b[tiff] == 'M' && b[tiff + 1] == 'M') {
            little = false;
        } else {
            return NORMAL;
        }
        if (u16(b, tiff + 2, little) != 42) {
            return NORMAL;
        }
        long ifd = u32(b, tiff + 4, little);
        if (ifd < 8 || tiff + ifd + 2 > end) {
            return NORMAL;
        }
        int at = (int) (tiff + ifd);
        int count = u16(b, at, little);
        at += 2;
        for (int i = 0; i < count && at + 12 <= end; i++, at += 12) {
            if (u16(b, at, little) == TAG_ORIENTATION) {
                if (u16(b, at + 2, little) != TYPE_SHORT) {
                    return NORMAL;
                }
                int value = u16(b, at + 8, little);
                return value >= 1 && value <= 8 ? value : NORMAL;
            }
        }
        return NORMAL;
    }

    private static int u8(byte[] b, int at) {
        return b[at] & 0xFF;
    }

    private static int u16(byte[] b, int at, boolean little) {
        return little ? u8(b, at) | (u8(b, at + 1) << 8) : (u8(b, at) << 8) | u8(b, at + 1);
    }

    private static long u32(byte[] b, int at, boolean little) {
        long value = little
                ? u8(b, at) | (u8(b, at + 1) << 8) | (u8(b, at + 2) << 16) | ((long) u8(b, at + 3) << 24)
                : ((long) u8(b, at) << 24) | (u8(b, at + 1) << 16) | (u8(b, at + 2) << 8) | u8(b, at + 3);
        return value & 0xFFFFFFFFL;
    }
}
