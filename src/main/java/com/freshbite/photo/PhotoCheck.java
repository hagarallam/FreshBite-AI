package com.freshbite.photo;

/** The result of checking an upload: the JPEG customers get, or the exact F5 message. */
public sealed interface PhotoCheck {

    /** A real JPG or PNG: {@code jpeg} is the centre square, at most 800 px and 153,600 bytes. */
    record Accepted(byte[] jpeg) implements PhotoCheck {
    }

    /** Not accepted: {@code message} is the F5 message to show under the Photo field. */
    record Refused(String message) implements PhotoCheck {
    }
}
