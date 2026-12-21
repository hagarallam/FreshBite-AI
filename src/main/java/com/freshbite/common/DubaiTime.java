package com.freshbite.common;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/**
 * Shows a moment in Dubai time (Asia/Dubai, UTC+4), for example {@code 18 Dec 2026, 14:05 Dubai time}
 * (R-7, research.md R13). Fixed English month names, whatever the server's own settings.
 */
public final class DubaiTime {

    public static final ZoneId ZONE = ZoneId.of("Asia/Dubai");

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).withZone(ZONE);

    private DubaiTime() {
    }

    public static String format(Instant moment) {
        Objects.requireNonNull(moment, "moment");
        return FORMAT.format(moment) + " Dubai time";
    }
}
