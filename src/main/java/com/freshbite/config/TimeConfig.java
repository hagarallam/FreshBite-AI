package com.freshbite.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The one clock the application reads the time from (UTC). Order times and the 30-minute rule for
 * unpaid card orders use it, so tests can fix the time (research.md R10, R13).
 */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
