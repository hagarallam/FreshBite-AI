package com.freshbite.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Locale;
import java.util.TimeZone;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Times are shown in Dubai time (R-7)")
class DubaiTimeTest {

    @Test
    @DisplayName("10:05 UTC on 18 Dec 2026 is shown as '18 Dec 2026, 14:05 Dubai time'")
    void showsDubaiTime() {
        assertThat(DubaiTime.format(Instant.parse("2026-12-18T10:05:00Z"))).isEqualTo("18 Dec 2026, 14:05 Dubai time");
    }

    @Test
    @DisplayName("20:30 UTC is already the next day in Dubai: '19 Dec 2026, 00:30 Dubai time'")
    void crossesMidnight() {
        assertThat(DubaiTime.format(Instant.parse("2026-12-18T20:30:00Z"))).isEqualTo("19 Dec 2026, 00:30 Dubai time");
    }

    @Test
    @DisplayName("The server's own time zone and language never change the text")
    void serverSettingsDoNotMatter() {
        TimeZone zone = TimeZone.getDefault();
        Locale locale = Locale.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            Locale.setDefault(Locale.forLanguageTag("ar-AE"));

            assertThat(DubaiTime.format(Instant.parse("2026-12-18T10:05:00Z"))).isEqualTo("18 Dec 2026, 14:05 Dubai time");
        } finally {
            TimeZone.setDefault(zone);
            Locale.setDefault(locale);
        }
    }
}
