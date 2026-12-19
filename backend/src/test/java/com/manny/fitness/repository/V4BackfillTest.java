package com.manny.fitness.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Runs V4 the way it will run on real data: a V3 database that already has sets in it. It builds its own schema, fills
// it with made-up workouts, and then runs the same four checks that are used on the real database.
// Spring only supplies the connection. Its own tables go to a second schema, which is dropped too.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + V4BackfillTest.SPRING_SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + V4BackfillTest.SPRING_SCHEMA,
        "spring.datasource.hikari.maximum-pool-size=4"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class V4BackfillTest {

    static final String SPRING_SCHEMA = "v4_backfill_spring_test";
    private static final String SCHEMA = "v4_backfill_test";

    private static final String FINGERPRINT = """
            SELECT md5(string_agg(ROW(id, workout_id, exercise_name, set_number, reps, weight_lbs, reps_left)::text,
                                  ',' ORDER BY id))
            FROM v4_backfill_test.exercise_sets""";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    private String fingerprintBefore;

    @BeforeAll
    void fillAVersion3DatabaseAndRunV4() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        migrateTo("3");

        // Workout 1: the second exercise comes first in the alphabet, and one comes back at the end.
        long first = workout();
        set(first, "Squat", 1);
        set(first, "Squat", 2);
        set(first, "Bench", 1);
        set(first, "Squat", 3);
        // Workout 2: the same names in another order, and one that differs only in case.
        long second = workout();
        set(second, "Bench", 1);
        set(second, "bench", 1);
        set(second, "Squat", 1);
        // Workout 3 has no sets.
        workout();

        fingerprintBefore = jdbc.queryForObject(FINGERPRINT, String.class);
        migrateTo("4");
    }

    @AfterAll
    void dropSchemas() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        jdbc.execute("DROP SCHEMA IF EXISTS " + SPRING_SCHEMA + " CASCADE");
    }

    private void migrateTo(String version) {
        Flyway.configure().dataSource(dataSource).defaultSchema(SCHEMA).target(version).load().migrate();
    }

    private long workout() {
        return jdbc.queryForObject("INSERT INTO " + SCHEMA
                + ".workouts (workout_date) VALUES ('2001-03-05') RETURNING id", Long.class);
    }

    private void set(long workoutId, String name, int setNumber) {
        jdbc.update("INSERT INTO " + SCHEMA + ".exercise_sets (workout_id, exercise_name, set_number, reps, weight_lbs) "
                + "VALUES (?, ?, ?, 8, 135.5)", workoutId, name, setNumber);
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql.replace("exercise_sets", SCHEMA + ".exercise_sets")
                .replace("workout_exercises", SCHEMA + ".workout_exercises"), Long.class);
    }

    @Test
    void theOriginalSetsAreUnchanged() {
        assertEquals(7, count("SELECT COUNT(*) FROM exercise_sets"));
        assertEquals(fingerprintBefore, jdbc.queryForObject(FINGERPRINT, String.class));
    }

    @Test
    void exercisesAreInTheOrderTheyFirstAppeared() {
        List<String> exercises = jdbc.queryForList("SELECT workout_id || ' ' || position || ' ' || exercise_name FROM "
                + SCHEMA + ".workout_exercises ORDER BY workout_id, position", String.class);

        assertEquals(List.of("1 1 Squat", "1 2 Bench", "2 1 Bench", "2 2 bench", "2 3 Squat"), exercises);
    }

    @Test
    void everySetIsLinkedToItsOwnWorkoutAndName() {
        assertEquals(0, count("SELECT COUNT(*) FROM exercise_sets WHERE workout_exercise_id IS NULL"));
        assertEquals(0, count("SELECT COUNT(*) FROM exercise_sets s JOIN workout_exercises we "
                + "ON we.id = s.workout_exercise_id "
                + "WHERE we.workout_id <> s.workout_id OR we.exercise_name <> s.exercise_name"));
    }

    @Test
    void theOtherColumnsStartEmpty() {
        Map<String, Object> row = jdbc.queryForMap("SELECT COUNT(*) AS total, COUNT(*) FILTER (WHERE status = 'DONE' "
                + "AND tags = '{}' AND note IS NULL AND change_reason IS NULL AND planned_exercise_id IS NULL "
                + "AND planned_exercise_name IS NULL) AS plain FROM " + SCHEMA + ".workout_exercises");

        assertEquals(5L, row.get("total"));
        assertEquals(5L, row.get("plain"));
    }
}
