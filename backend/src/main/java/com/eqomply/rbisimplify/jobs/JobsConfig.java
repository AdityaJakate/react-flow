package com.eqomply.rbisimplify.jobs;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
class JobsConfig {
    /** One clock for the runner's run times and the scheduler's first-run delay, so tests can fix the time. */
    @Bean
    Clock clock() { return Clock.systemUTC(); }
}
