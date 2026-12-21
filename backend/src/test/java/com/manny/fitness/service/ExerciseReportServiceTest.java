package com.manny.fitness.service;

import com.manny.fitness.dto.BestSetRow;
import com.manny.fitness.model.WorkoutSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Runs the best-set query (Query E) against a real PostgreSQL in its own schema, like WeeklySummaryServiceTest.
// Every workout here is an APP workout from 2001, so only the all-time scope sees them; the scopes are in ScopeApiTest.
// Weights are compared with BigDecimal.equals on purpose: the column is NUMERIC(6,2), so values read back with
// two decimals ("100.00"), and the test expects exactly that.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + ExerciseReportServiceTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + ExerciseReportServiceTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + ExerciseReportServiceTest.SCHEMA
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ExerciseReportServiceTest {

    static final String SCHEMA = "exercise_report_test";

    private static final LocalDate D1 = LocalDate.of(2001, 3, 1);
    private static final LocalDate D2 = LocalDate.of(2001, 3, 2);
    private static final LocalDate D3 = LocalDate.of(2001, 3, 3);

    @Autowired
    private ExerciseReportService service;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheTestSchema() {
        jdbc.execute("TRUNCATE " + t("workouts") + " CASCADE"); // CASCADE also empties exercise_sets
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void noLoggedSetsGivesAnEmptyList() {
        workout(D1); // a workout with no sets adds nothing

        assertEquals(List.of(), service.bestSets(HistoryScope.ALL_TIME));
    }

    @Test
    void theHeaviestSetWinsEvenWithFewerRepsAndAnEarlierDate() {
        long heavy = workout(D1);
        set(heavy, "Squat", 1, 225, 3);
        long light = workout(D3);
        set(light, "Squat", 1, 185, 12);   // more reps and later, but lighter

        assertEquals(List.of(best("Squat", "225.00", 3, D1)), service.bestSets(HistoryScope.ALL_TIME));
    }

    @Test
    void weightIsComparedAsANumberNotAsText() {
        // As text "95" is bigger than "100". As a number 100 must win.
        long workout = workout(D1);
        set(workout, "Press", 1, 95, 5);
        set(workout, "Press", 2, 100, 5);

        assertEquals(List.of(best("Press", "100.00", 5, D1)), service.bestSets(HistoryScope.ALL_TIME));
    }

    @Test
    void whenWeightsTieTheSetWithMoreRepsWins() {
        long first = workout(D1);
        set(first, "Bench", 1, 135, 5);
        long second = workout(D2);
        set(second, "Bench", 1, 135, 8);
        long third = workout(D3);
        set(third, "Bench", 1, 135, 6);

        assertEquals(List.of(best("Bench", "135.00", 8, D2)), service.bestSets(HistoryScope.ALL_TIME));
    }

    @Test
    void whenWeightAndRepsTieTheLaterWorkoutDateWins() {
        set(workout(D1), "Row", 1, 100, 10);
        set(workout(D3), "Row", 1, 100, 10);
        set(workout(D2), "Row", 1, 100, 10);

        assertEquals(List.of(best("Row", "100.00", 10, D3)), service.bestSets(HistoryScope.ALL_TIME));
    }

    @Test
    void aFullTieStillGivesExactlyOneRow() {
        // Same exercise, weight, reps and date in three different sets. The es.id tie-breaker means the ORDER BY
        // never ties completely, so exactly one set gets number 1.
        long workout = workout(D1);
        set(workout, "Deadlift", 1, 315, 3);
        set(workout, "Deadlift", 2, 315, 3);
        set(workout(D1), "Deadlift", 1, 315, 3);

        assertEquals(List.of(best("Deadlift", "315.00", 3, D1)), service.bestSets(HistoryScope.ALL_TIME));
    }

    @Test
    void withoutAnIdTieBreakerRankListsATiedExerciseTwiceAndRowNumberDoesNot() {
        // This is the difference design-v2.md section 5.2 explains. It runs the query WITHOUT the es.id tie-breaker,
        // because with it nothing ever ties and RANK and ROW_NUMBER give the same output.
        long workout = workout(D1);
        set(workout, "Deadlift", 1, 315, 3);
        set(workout, "Deadlift", 2, 315, 3);   // same weight, reps and date as the set above

        assertEquals(2, bestRowsWith("RANK()"), "RANK gives both tied sets the number 1");
        assertEquals(1, bestRowsWith("ROW_NUMBER()"), "ROW_NUMBER gives only one of them the number 1");
    }

    // The best-set query with a chosen numbering function and no es.id at the end. Returns how many rows have rn = 1.
    private int bestRowsWith(String numberingFunction) {
        return jdbc.queryForList("""
                WITH ranked AS (
                    SELECT es.exercise_name,
                           %s OVER (PARTITION BY es.exercise_name
                                    ORDER BY es.weight_lbs DESC, es.reps DESC, w.workout_date DESC) AS rn
                    FROM %s es
                    JOIN %s w ON w.id = es.workout_id
                )
                SELECT exercise_name FROM ranked WHERE rn = 1
                """.formatted(numberingFunction, t("exercise_sets"), t("workouts")), String.class).size();
    }

    @Test
    void everyExerciseGetsItsOwnRowOrderedByName() {
        long workout = workout(D1);
        set(workout, "Squat", 1, 225, 5);
        set(workout, "Bench", 1, 155, 5);
        set(workout, "Deadlift", 1, 315, 3);
        set(workout(D2), "Bench", 1, 165, 3);

        assertEquals(List.of(
                best("Bench", "165.00", 3, D2),
                best("Deadlift", "315.00", 3, D1),
                best("Squat", "225.00", 5, D1)), service.bestSets(HistoryScope.ALL_TIME));
    }

    @Test
    void decimalWeightsAreKept() {
        set(workout(D1), "Curl", 1, new BigDecimal("32.50"), 10);
        set(workout(D2), "Curl", 1, new BigDecimal("32.25"), 12);

        assertEquals(List.of(best("Curl", "32.50", 10, D1)), service.bestSets(HistoryScope.ALL_TIME));
    }

    // ---------- helpers: plain inserts so each test shows exactly the data it uses ----------

    private static String t(String table) {
        return SCHEMA + "." + table;
    }

    private static BestSetRow best(String exercise, String weight, int reps, LocalDate date) {
        return new BestSetRow(exercise, new BigDecimal(weight), reps, date, WorkoutSource.APP);
    }

    private long workout(LocalDate date) {
        return jdbc.queryForObject("INSERT INTO " + t("workouts") + " (workout_date) VALUES (?) RETURNING id",
                Long.class, date);
    }

    private void set(long workoutId, String exercise, int setNumber, int weight, int reps) {
        set(workoutId, exercise, setNumber, new BigDecimal(weight), reps);
    }

    private void set(long workoutId, String exercise, int setNumber, BigDecimal weight, int reps) {
        jdbc.update("INSERT INTO " + t("exercise_sets") + " (workout_id, exercise_name, set_number, reps, weight_lbs) "
                + "VALUES (?, ?, ?, ?, ?)", workoutId, exercise, setNumber, reps, weight);
    }
}
