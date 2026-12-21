package com.manny.fitness.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// The plan start date setting, read from the real application.yaml (ConfigDataApplicationContextInitializer loads it)
// with only PlanProperties in the context, so no database is needed. PLAN_START_DATE is passed as a property, which
// fills the ${PLAN_START_DATE:2027-01-11} placeholder the same way the environment variable does on a server.
class PlanPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(PlanProperties.class)
    static class OnlyPlanProperties {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(OnlyPlanProperties.class);

    @Test
    void withoutPlanStartDateThePlanStartsOnMondayJanuary11() {
        assumeTrue(System.getenv("PLAN_START_DATE") == null, "PLAN_START_DATE is set on this machine");

        runner.run(context -> assertEquals(LocalDate.of(2027, 1, 11),
                context.getBean(PlanProperties.class).planStartDate()));
    }

    @Test
    void aValidPlanStartDateIsUsed() {
        runner.withPropertyValues("PLAN_START_DATE=2027-02-03").run(context ->
                assertEquals(LocalDate.of(2027, 2, 3), context.getBean(PlanProperties.class).planStartDate()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"banana", "2027-02-30", "11/01/2027", ""})
    void anInvalidPlanStartDateStopsStartupAndNamesTheVariable(String value) {
        runner.withPropertyValues("PLAN_START_DATE=" + value).run(context -> {
            assertNotNull(context.getStartupFailure(), "the context should not start");
            Throwable cause = firstIllegalArgument(context.getStartupFailure());
            assertInstanceOf(IllegalArgumentException.class, cause);
            assertEquals("PLAN_START_DATE must be a date like 2027-01-11, but was '" + value + "'", cause.getMessage());
        });
    }

    @Test
    void theDateCanOnlyBeMissingByMistake() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new PlanProperties((String) null));
        assertEquals("PLAN_START_DATE must be a date like 2027-01-11, but was missing", ex.getMessage());
        assertThrows(IllegalArgumentException.class, () -> new PlanProperties((LocalDate) null));
        assertEquals(LocalDate.of(2027, 1, 11), new PlanProperties(" 2027-01-11 ").planStartDate());
    }

    // The message I need is in the first IllegalArgumentException under Spring's binding exceptions.
    private static Throwable firstIllegalArgument(Throwable failure) {
        Throwable cause = failure;
        while (!(cause instanceof IllegalArgumentException) && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
