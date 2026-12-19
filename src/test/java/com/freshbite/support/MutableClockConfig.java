package com.freshbite.support;

import java.time.Instant;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Replaces the application's clock with a {@link MutableClock} (starts 2026-12-18 08:00 UTC). The
 * bean is both a {@code Clock} and a {@code MutableClock}, so tests can inject it to move time.
 */
@TestConfiguration
public class MutableClockConfig {

    public static final Instant START = Instant.parse("2026-12-18T08:00:00Z");

    @Bean
    @Primary
    public MutableClock mutableClock() {
        return new MutableClock(START);
    }
}
