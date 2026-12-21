package com.manny.fitness.service;

import com.manny.fitness.exception.InvalidFieldException;
import com.manny.fitness.model.Workout;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The current-training rule in its two forms (SQL for JdbcClient, Java for loaded workouts) must give the same answer,
// on a real PostgreSQL in its own throwaway schema. The plan starts on 2027-01-11.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + CurrentTrainingTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + CurrentTrainingTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + CurrentTrainingTest.SCHEMA,
        "app.plan-start-date=2027-01-11"
})
// @DirtiesContext closes this class's Spring context (and its database connections) when it is done, so the full
// suite stays under PostgreSQL's connection limit, as in WeeklySummaryStartDateTest.
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CurrentTrainingTest {

    static final String SCHEMA = "current_training_test";

    @Autowired
    private CurrentTraining currentTraining;

    @Autowired
    private WorkoutService workoutService;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void theSqlAndTheJavaFormAgreeOnEveryKindOfWorkout() {
        jdbc.execute("TRUNCATE " + SCHEMA + ".workouts CASCADE");
        long appAfter = appWorkout(LocalDate.of(2027, 1, 12));
        long appOnTheStart = appWorkout(LocalDate.of(2027, 1, 11));
        appWorkout(LocalDate.of(2027, 1, 10));                       // the day before: history
        importWorkout(LocalDate.of(2027, 1, 12));                    // IMPORT after the start: history
        importWorkout(LocalDate.of(2026, 10, 1));

        Set<Long> bySql = Set.copyOf(currentTraining.bind(
                        jdbcClient.sql("SELECT w.id FROM workouts w WHERE " + CurrentTraining.SQL_IN_SCOPE),
                        HistoryScope.CURRENT)
                .query(Long.class).list());
        Set<Long> byJava = workoutService.getAllWorkouts().stream()
                .filter(currentTraining::isCurrent).map(Workout::getId).collect(Collectors.toSet());

        assertEquals(Set.of(appAfter, appOnTheStart), bySql);
        assertEquals(bySql, byJava);

        List<Long> allTime = currentTraining.bind(
                        jdbcClient.sql("SELECT w.id FROM workouts w WHERE " + CurrentTraining.SQL_IN_SCOPE),
                        HistoryScope.ALL_TIME)
                .query(Long.class).list();
        assertEquals(5, allTime.size());
    }

    @Test
    void theStartDateComesFromTheSettings() {
        assertEquals(LocalDate.of(2027, 1, 11), currentTraining.planStart());
    }

    @Test
    void scopesAreParsedExactlyAndNoScopeIsAllTime() {
        assertEquals(HistoryScope.ALL_TIME, HistoryScope.parse(null));
        assertEquals(HistoryScope.ALL_TIME, HistoryScope.parse("all-time"));
        assertEquals(HistoryScope.CURRENT, HistoryScope.parse("current"));
        for (String wrong : List.of("", "CURRENT", "all_time", "alltime", " current")) {
            InvalidFieldException ex = assertThrows(InvalidFieldException.class, () -> HistoryScope.parse(wrong));
            assertEquals("scope", ex.getField());
            assertEquals("must be current or all-time", ex.getMessage());
        }
    }

    private long appWorkout(LocalDate date) {
        return jdbc.queryForObject("INSERT INTO " + SCHEMA + ".workouts (workout_date) VALUES (?) RETURNING id",
                Long.class, date);
    }

    private void importWorkout(LocalDate date) {
        jdbc.update("INSERT INTO " + SCHEMA + ".workouts (workout_date, source, client_id) VALUES (?, 'IMPORT', ?)",
                date, UUID.randomUUID());
    }
}
