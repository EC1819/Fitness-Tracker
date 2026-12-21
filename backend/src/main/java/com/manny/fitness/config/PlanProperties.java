package com.manny.fitness.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

// app.plan-start-date: the first day of the training plan (PLAN_START_DATE, default Monday 2027-01-11). Everything
// before it is history. A workout is "current training" only if its source is APP and its date is on or after this day.
//
// Spring binds the setting through the String constructor (@ConstructorBinding picks it), which parses the date itself.
// That way a wrong value stops the app with a message that names PLAN_START_DATE, the variable I would set, instead of
// Spring's general "failed to convert" error. The rest of the code only sees the LocalDate.
@ConfigurationProperties("app")
public record PlanProperties(LocalDate planStartDate) {

    public PlanProperties {
        if (planStartDate == null) {
            throw new IllegalArgumentException(message(null));
        }
    }

    @ConstructorBinding
    public PlanProperties(String planStartDate) {
        this(parse(planStartDate));
    }

    private static LocalDate parse(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(message(text));
        }
        try {
            return LocalDate.parse(text.strip());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message(text), ex);
        }
    }

    private static String message(String text) {
        return "PLAN_START_DATE must be a date like 2027-01-11, but was " + (text == null ? "missing" : "'" + text + "'");
    }
}
