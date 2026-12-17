package com.manny.fitness.service;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.model.SessionType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Proves the rollback against a real PostgreSQL, with nothing faked. Database triggers force the failures.
// It builds its own tables in a separate schema, so it never reads or changes your saved plan,
// and drops that schema afterwards.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + ProgramServiceRollbackTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + ProgramServiceRollbackTest.SCHEMA
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProgramServiceRollbackTest {

    static final String SCHEMA = "program_rollback_test";

    @Autowired
    private ProgramService service;

    @Autowired
    private JdbcTemplate jdbc;

    // Every test starts with an empty plan and no forced failure.
    @BeforeEach
    void emptyTheTestSchema() {
        jdbc.execute("DROP TRIGGER IF EXISTS force_failure ON " + SCHEMA + ".plan_changes");
        jdbc.execute("TRUNCATE " + SCHEMA + ".program_days, " + SCHEMA + ".plan_changes CASCADE");
        jdbc.execute("CREATE OR REPLACE FUNCTION " + SCHEMA + ".force_failure() RETURNS trigger "
                + "AS $$ BEGIN RAISE EXCEPTION 'forced failure'; END $$ LANGUAGE plpgsql");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void failedHistoryInsertLeavesAnExistingDayUnchanged() {
        service.replaceDay(1, request("Original", exercise(1, "Squat")));
        failWhenHistoryIsInserted();

        assertFailsWith("forced failure", 1, request("Changed", exercise(2, "Deadlift")));

        assertStillOriginal();
    }

    @Test
    void failedHistoryInsertDoesNotLeaveANewDayBehind() {
        failWhenHistoryIsInserted();

        assertFailsWith("forced failure", 2, request("Never saved", exercise(1, "Bench")));

        assertEquals(0, count("program_days"));
        assertEquals(0, count("planned_exercises"));
        assertEquals(0, count("plan_changes"));
    }

    // The latest possible failure: the day, the exercises and the history row are all written,
    // and then the commit itself fails.
    @Test
    void failureAtCommitRollsBackDayExercisesAndHistory() {
        service.replaceDay(1, request("Original", exercise(1, "Squat")));
        jdbc.execute("CREATE CONSTRAINT TRIGGER force_failure AFTER INSERT ON " + SCHEMA + ".plan_changes "
                + "DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION " + SCHEMA + ".force_failure()");

        assertFailsWith("forced failure", 1, request("Changed", exercise(2, "Deadlift"), exercise(3, "Row")));

        assertStillOriginal();
    }

    // The old exercises are already deleted when the new ones fail to insert. Two exercises in the same
    // position get this far only because this test skips the controller's validation.
    @Test
    void failureWhileInsertingExercisesKeepsTheOldOnes() {
        service.replaceDay(1, request("Original", exercise(1, "Squat")));

        assertFailsWith("duplicate key", 1, request("Changed", exercise(2, "Deadlift"), exercise(2, "Row")));

        assertStillOriginal();
    }

    private void failWhenHistoryIsInserted() {
        jdbc.execute("CREATE TRIGGER force_failure BEFORE INSERT ON " + SCHEMA + ".plan_changes "
                + "FOR EACH ROW EXECUTE FUNCTION " + SCHEMA + ".force_failure()");
    }

    private void assertFailsWith(String reason, int dayOfWeek, ProgramDayRequest request) {
        RuntimeException failure = assertThrows(RuntimeException.class, () -> service.replaceDay(dayOfWeek, request));
        String cause = NestedExceptionUtils.getMostSpecificCause(failure).getMessage();
        assertTrue(cause.contains(reason), cause);
    }

    // The state left by the one successful save: day "Original" with a Squat, and one history row.
    private void assertStillOriginal() {
        assertEquals("Original", jdbc.queryForObject("SELECT name FROM " + SCHEMA + ".program_days", String.class));
        assertEquals(List.of("Squat"),
                jdbc.queryForList("SELECT exercise_name FROM " + SCHEMA + ".planned_exercises", String.class));
        assertEquals(1, count("plan_changes"));
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + "." + table, Integer.class);
    }

    private ProgramDayRequest request(String name, PlannedExerciseRequest... exercises) {
        return new ProgramDayRequest(SessionType.LIFT, name, null, null, List.of(exercises));
    }

    private PlannedExerciseRequest exercise(int position, String name) {
        return new PlannedExerciseRequest(position, name, 3, 5, 8, 1, 2, null);
    }
}
