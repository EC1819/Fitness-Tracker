package com.manny.fitness.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

// A Clock knows the time and the time zone. LocalDate.now(clock) gives my date, even when the server runs in UTC,
// and a test can pass a clock that always shows the same day.
@Configuration
public class TimeConfig {

    @Bean
    public Clock clock(@Value("${app.time-zone}") ZoneId zone) {
        return Clock.system(zone);
    }
}
