package com.manny.fitness.importer;

import com.manny.fitness.repository.WorkoutRepository;
import com.manny.fitness.service.WorkoutService;
import jakarta.validation.Validator;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

// The import end to end: each test starts the real entry point, HistoryImportApplication, the way the command line
// does, against throwaway schemas on the local test PostgreSQL. The made-up file is history-import/valid.json (3
// workouts, 7 entries, 12 sets), never the real one.
//
// The import has Flyway turned off, so this class prepares the schemas itself with the Flyway API: one on V6 for the
// imports, one stopped at V5 for the version check. The Spring context of this class (the normal app) only supplies a
// connection for that and for reading the results; its own tables go to a third schema. Every schema is dropped at the
// end. The app.auth values are dummy test-only values, not real secrets.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + HistoryImportIntegrationTest.SPRING_SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + HistoryImportIntegrationTest.SPRING_SCHEMA,
        "spring.datasource.hikari.maximum-pool-size=4",
        "app.auth.username=test-user",
        "app.auth.password-hash=not-used-by-this-test",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.auth.token-days=1"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(OutputCaptureExtension.class)
class HistoryImportIntegrationTest {

    static final String SPRING_SCHEMA = "history_import_spring_test";
    private static final String SCHEMA = "history_import_test";
    private static final String V5_SCHEMA = "history_import_v5_test";

    private static final UUID FIRST = UUID.fromString("334806b1-c447-5691-b94e-807439db2e74");
    private static final UUID SECOND = UUID.fromString("ab1221f4-46f5-569c-a7fd-b2db093f9b19");
    private static final UUID LAST = UUID.fromString("877a3d53-196e-5f63-8bf4-b89fb4bb48f6");

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${spring.datasource.url}")
    private String url;

    @TempDir
    Path folder;

    private Path file;
    private String sha256;

    // What one start of the import gave: whether it succeeded, and everything it printed.
    private record Run(boolean succeeded, String output) {
    }

    @BeforeAll
    void prepareSchemas() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        jdbc.execute("DROP SCHEMA IF EXISTS " + V5_SCHEMA + " CASCADE");
        Flyway.configure().dataSource(dataSource).defaultSchema(SCHEMA).target("6").load().migrate();
        Flyway.configure().dataSource(dataSource).defaultSchema(V5_SCHEMA).target("5").load().migrate();
    }

    @AfterAll
    void dropSchemas() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        jdbc.execute("DROP SCHEMA IF EXISTS " + V5_SCHEMA + " CASCADE");
        jdbc.execute("DROP SCHEMA IF EXISTS " + SPRING_SCHEMA + " CASCADE");
    }

    @BeforeEach
    void startEmpty() throws IOException {
        jdbc.execute("DROP TRIGGER IF EXISTS refuse_last_workout ON " + t("workouts"));
        jdbc.execute("DROP FUNCTION IF EXISTS " + SCHEMA + ".refuse_last_workout()");
        jdbc.execute("TRUNCATE " + t("workouts") + " CASCADE");
        byte[] bytes = ImportFixtures.valid();
        file = folder.resolve("history-import.json");
        Files.write(file, bytes);
        sha256 = ImportFileChecker.sha256(bytes);
    }

    private static String t(String table) {
        return SCHEMA + "." + table;
    }

    private String target() {
        return JdbcTarget.parse(url).describe();
    }

    private List<String> args(String schema, boolean commit, String confirmTarget) {
        List<String> args = new ArrayList<>(List.of(
                "--spring.jpa.properties.hibernate.default_schema=" + schema,
                "--spring.datasource.hikari.connection-init-sql=SET search_path TO " + schema,
                "--spring.datasource.hikari.maximum-pool-size=2",
                "--app.import.file=" + file,
                "--app.import.expected-sha256=" + sha256,
                "--app.import.confirm-target=" + confirmTarget));
        if (commit) {
            args.add("--app.import.commit=true");
        }
        return args;
    }

    // Starts the import like main() does, without System.exit, and returns what happened. The output is read from the
    // part captured during this run only.
    private Run run(CapturedOutput output, List<String> args) {
        int before = output.getOut().length();
        boolean succeeded;
        try (ConfigurableApplicationContext ignored = HistoryImportApplication.application().run(args.toArray(String[]::new))) {
            succeeded = true;
        } catch (RuntimeException ex) {
            succeeded = false;
        }
        return new Run(succeeded, output.getOut().substring(before));
    }

    private Run dryRun(CapturedOutput output) {
        return run(output, args(SCHEMA, false, target()));
    }

    private Run commit(CapturedOutput output) {
        return run(output, args(SCHEMA, true, target()));
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + t(table), Integer.class);
    }

    private void assertEmpty() {
        assertEquals(0, count("workouts"));
        assertEquals(0, count("workout_exercises"));
        assertEquals(0, count("exercise_sets"));
    }

    private static void assertNoPrivateText(String output) {
        for (String text : ImportFixtures.PRIVATE_TEXT) {
            assertFalse(output.contains(text), "the output must not print \"" + text + "\"");
        }
    }

    // Everything in the import runs in one transaction that importWorkout joins, so a dry run inserts all 3 workouts
    // (the report calls them NEW) and then leaves nothing behind.
    @Test
    void aDryRunReportsEverythingAndLeavesNothing(CapturedOutput output) {
        Run run = dryRun(output);

        assertTrue(run.succeeded(), run.output());
        assertTrue(run.output().contains("Target:  " + target()), run.output());
        assertTrue(run.output().contains("SHA-256: OK " + sha256), run.output());
        assertTrue(run.output().contains("Mode:    DRY RUN"), run.output());
        assertTrue(run.output().contains("2026-01-05  synthetic-test:2026-01-05:push"), run.output());
        assertTrue(run.output().contains("3 workouts (3 new, 0 already imported), 7 exercise entries, 12 sets, "
                + "2026-01-05 to 2026-01-09"), run.output());
        assertTrue(run.output().contains("post-insert checks passed"), run.output());
        assertTrue(run.output().contains("Result:  DRY RUN, ROLLED BACK"), run.output());
        assertEmpty();
        assertNoPrivateText(output.getAll());
    }

    // Every value of the file, as saved. Each row is turned into one line of text so the whole table can be compared.
    @Test
    void aCommitInsertsExactlyTheFilesRows(CapturedOutput output) {
        Run run = commit(output);

        assertTrue(run.succeeded(), run.output());
        assertTrue(run.output().contains("Result:  COMMITTED"), run.output());
        assertEquals(List.of(
                FIRST + " IMPORT 2026-01-05 2026-01-05T23:00:00Z null Synthetic workout one. null",
                SECOND + " IMPORT 2026-01-07 2026-01-08T00:00:00Z 2026-01-08T01:15:00Z null null",
                LAST + " IMPORT 2026-01-09 null null Synthetic workout three. null"
        ), jdbc.queryForList("SELECT client_id || ' ' || source || ' ' || workout_date || ' ' "
                + "|| COALESCE(to_char(started_at AT TIME ZONE 'UTC', 'YYYY-MM-DD\"T\"HH24:MI:SS\"Z\"'), 'null') || ' ' "
                + "|| COALESCE(to_char(finished_at AT TIME ZONE 'UTC', 'YYYY-MM-DD\"T\"HH24:MI:SS\"Z\"'), 'null') || ' ' "
                + "|| COALESCE(notes, 'null') || ' ' || COALESCE(program_day_id::text, 'null') "
                + "FROM " + t("workouts") + " ORDER BY workout_date", String.class));

        assertEquals(List.of(
                "2026-01-05 1 Bench press DONE null null null null {}",
                "2026-01-05 2 Incline press (per side) DONE null Incline dumbbell press \u2014 test plan null null {}",
                "2026-01-05 3 Hanging knee raise DONE null null null null {}",
                "2026-01-07 1 Hammer curl (per arm) DONE null null null null {}",
                "2026-01-07 2 Pulldown, both arms DONE null null null "
                        + "Recorded as 40x8. The log doesn't say whether 40 is per side or total. {}",
                "2026-01-09 1 Seated dumbbell press (per hand) DONE null null null null {}",
                "2026-01-09 2 Back squat DONE null Paused squat \u2014 test plan null Synthetic note. {}"
        ), jdbc.queryForList("SELECT w.workout_date || ' ' || we.position || ' ' || we.exercise_name || ' ' "
                + "|| we.status || ' ' || COALESCE(we.planned_exercise_id::text, 'null') || ' ' "
                + "|| COALESCE(we.planned_exercise_name, 'null') || ' ' || COALESCE(we.change_reason, 'null') || ' ' "
                + "|| COALESCE(we.note, 'null') || ' ' || we.tags::text "
                + "FROM " + t("workout_exercises") + " we JOIN " + t("workouts") + " w ON w.id = we.workout_id "
                + "ORDER BY w.workout_date, we.position", String.class));

        // Each set: its exercise's position, the name copied onto the set, set number, weight, reps and reps left.
        assertEquals(List.of(
                "2026-01-05 1 Bench press 1 135.00 8 null",
                "2026-01-05 1 Bench press 2 155.00 5 2",
                "2026-01-05 2 Incline press (per side) 1 45.00 10 null",
                "2026-01-05 3 Hanging knee raise 1 0.00 12 null",
                "2026-01-05 3 Hanging knee raise 2 0.00 10 null",
                "2026-01-07 1 Hammer curl (per arm) 1 25.00 10 null",
                "2026-01-07 1 Hammer curl (per arm) 2 27.50 8 null",
                "2026-01-07 2 Pulldown, both arms 1 40.00 8 null",
                "2026-01-09 1 Seated dumbbell press (per hand) 1 30.00 10 null",
                "2026-01-09 2 Back squat 1 185.00 5 null",
                "2026-01-09 2 Back squat 2 185.00 5 null",
                "2026-01-09 2 Back squat 3 205.00 3 1"
        ), jdbc.queryForList("SELECT w.workout_date || ' ' || we.position || ' ' || s.exercise_name || ' ' "
                + "|| s.set_number || ' ' || s.weight_lbs || ' ' || s.reps || ' ' || COALESCE(s.reps_left::text, 'null') "
                + "FROM " + t("exercise_sets") + " s JOIN " + t("workouts") + " w ON w.id = s.workout_id "
                + "JOIN " + t("workout_exercises") + " we ON we.id = s.workout_exercise_id "
                + "ORDER BY w.workout_date, we.position, s.set_number", String.class));
        assertNoPrivateText(output.getAll());
    }

    // Safe to run twice: the second commit finds every clientId and inserts nothing.
    @Test
    void aSecondCommitFindsEverythingAlreadyImported(CapturedOutput output) {
        assertTrue(commit(output).succeeded());
        List<Long> idsBefore = jdbc.queryForList("SELECT id FROM " + t("workouts") + " ORDER BY id", Long.class);

        Run second = commit(output);

        assertTrue(second.succeeded(), second.output());
        assertTrue(second.output().contains("3 workouts (0 new, 3 already imported)"), second.output());
        assertEquals(3, second.output().split("ALREADY IMPORTED", -1).length - 1, second.output());
        assertTrue(second.output().contains("Result:  COMMITTED"), second.output());
        assertEquals(idsBefore, jdbc.queryForList("SELECT id FROM " + t("workouts") + " ORDER BY id", Long.class));
        assertEquals(7, count("workout_exercises"));
        assertEquals(12, count("exercise_sets"));
    }

    // Every invalid value is already refused by the file checks, before any insert (ImportFileCheckerTest). To fail
    // after the first two workouts were inserted, a test-only trigger makes the database refuse the last one.
    @Test
    void aFailurePartwayThroughLeavesNothing(CapturedOutput output) {
        jdbc.execute("CREATE FUNCTION " + SCHEMA + ".refuse_last_workout() RETURNS trigger AS $$ BEGIN "
                + "IF NEW.workout_date = DATE '2026-01-09' THEN RAISE EXCEPTION 'forced failure'; END IF; "
                + "RETURN NEW; END $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER refuse_last_workout BEFORE INSERT ON " + t("workouts")
                + " FOR EACH ROW EXECUTE FUNCTION " + SCHEMA + ".refuse_last_workout()");

        Run run = commit(output);

        assertFalse(run.succeeded(), run.output());
        assertTrue(run.output().contains("2026-01-07  synthetic-test:2026-01-07:pull"), run.output());
        assertTrue(run.output().contains("at workout synthetic-test:2026-01-09:legs: database error, SQLState P0001"),
                run.output());
        assertTrue(run.output().contains("Result:  FAILED, ROLLED BACK"), run.output());
        assertEmpty();
        assertNoPrivateText(output.getAll());
    }

    // An app workout that already has one of the file's clientIds isn't imported over: the post-insert checks fail,
    // and the two workouts inserted in this run are rolled back.
    @Test
    void aClientIdHeldByAnAppWorkoutFailsThePostInsertChecks(CapturedOutput output) {
        jdbc.update("INSERT INTO " + t("workouts") + " (workout_date, client_id, source) VALUES ('2026-01-09', ?, 'APP')",
                LAST);

        Run run = commit(output);

        assertFalse(run.succeeded(), run.output());
        assertTrue(run.output().contains("expected 3 IMPORT workouts with the file's clientIds, found 3 workouts of "
                + "which 2 are IMPORT"), run.output());
        assertTrue(run.output().contains("Result:  FAILED, ROLLED BACK"), run.output());
        assertEquals(List.of("APP"), jdbc.queryForList("SELECT source FROM " + t("workouts"), String.class));
    }

    @Test
    void aConfirmTargetMismatchRefusesToRun(CapturedOutput output) {
        Run run = run(output, args(SCHEMA, true, "localhost:5432/fitness"));

        assertFalse(run.succeeded(), run.output());
        assertTrue(run.output().contains("must match exactly"), run.output());
        assertTrue(run.output().contains("Result:  REFUSED"), run.output());
        assertEmpty();
    }

    @Test
    void aDatabaseOnlyOnV5IsRefused(CapturedOutput output) {
        Run run = run(output, args(V5_SCHEMA, true, target()));

        assertFalse(run.succeeded(), run.output());
        assertTrue(run.output().contains("database is not on V6, deploy the app first"), run.output());
        assertTrue(run.output().contains("Result:  REFUSED"), run.output());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM " + V5_SCHEMA + ".workouts", Integer.class));
    }

    // A failed migration in Flyway's history also means "not on V6", even with version 6 recorded.
    @Test
    void aFailedMigrationInTheHistoryIsRefused(CapturedOutput output) {
        jdbc.update("INSERT INTO " + t("flyway_schema_history") + " (installed_rank, version, description, type, script, "
                + "installed_by, execution_time, success) VALUES (99, '7', 'broken', 'SQL', 'V7__broken.sql', 'test', 0, false)");
        try {
            Run run = commit(output);

            assertFalse(run.succeeded(), run.output());
            assertTrue(run.output().contains("Flyway's history has a failed migration"), run.output());
            assertEmpty();
        } finally {
            jdbc.update("DELETE FROM " + t("flyway_schema_history") + " WHERE installed_rank = 99");
        }
    }

    // A JDBC URL can hold a user and password, so nothing may print it: only host:port/database. The marker stands in
    // for a secret in the URL's query string, which confirm-target ignores.
    @Test
    void theOutputNeverPrintsTheDatabaseUrl(CapturedOutput output) {
        String marker = "url-marker-not-printed";
        List<String> args = args(SCHEMA, false, target());
        args.add("--spring.datasource.url=" + url + (url.contains("?") ? "&" : "?") + "ApplicationName=" + marker);

        Run run = run(output, args);

        assertTrue(run.succeeded(), run.output());
        assertTrue(run.output().contains("Target:  " + target()), run.output());
        assertFalse(output.getAll().contains(marker), "the output printed the database URL");
        assertEmpty();
    }

    // The import's own context: no web server and no login or OAuth beans, but WorkoutService with everything it
    // needs (repositories from repository/, entities from model/, the Validator and transactions).
    @Test
    void theImportContextHasWhatItNeedsAndNothingElse(CapturedOutput output) {
        try (ConfigurableApplicationContext context = HistoryImportApplication.application()
                .run(args(SCHEMA, false, target()).toArray(String[]::new))) {
            assertFalse(context instanceof WebApplicationContext);
            assertNotNull(context.getBean(WorkoutService.class));
            assertNotNull(context.getBean(WorkoutRepository.class));
            assertNotNull(context.getBean(Validator.class));
            assertNotNull(context.getBean(HistoryImportRunner.class));
            assertTrue(context.getBeansOfType(SecurityFilterChain.class).isEmpty());
            assertEquals(Map.of(), context.getBeansWithAnnotation(org.springframework.web.bind.annotation.RestController.class));
            assertEquals(List.of(HistoryImportApplication.PROFILE), List.of(context.getEnvironment().getActiveProfiles()));
            assertEquals("false", context.getEnvironment().getProperty("spring.flyway.enabled"));
            assertEquals("false", context.getEnvironment().getProperty("spring.jpa.show-sql"));
        }
        assertEmpty();
        assertNoPrivateText(output.getAll());
    }
}
