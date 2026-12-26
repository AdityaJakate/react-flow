package com.eqomply.rbisimplify.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** One clock for "today", in India's time zone, so a status changes at midnight in India and tests can fix the day. */
@Configuration
public class TimeConfig {
    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Bean
    public Clock clock() {
        return Clock.system(INDIA);
    }
}
