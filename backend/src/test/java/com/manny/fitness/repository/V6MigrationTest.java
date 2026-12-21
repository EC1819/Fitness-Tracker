package com.manny.fitness.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

// Runs V6 the way it will run on real data (the pattern of V4BackfillTest): a V5 database full of rows in every table
// V6 must not change. Every row is copied out as text before V6, and compared after it. Spring only supplies the
// connection; its own tables go to a second schema, which is dropped too.
// The snapshots are taken in @BeforeAll, right after V6, so the constraint tests below can add rows freely.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + V6MigrationTest.SPRING_SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + V6MigrationTest.SPRING_SCHEMA,
        "spring.datasource.hikari.maximum-pool-size=4"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class V6MigrationTest {

    static final String SPRING_SCHEMA = "v6_migration_spring_test";
    private static final String SCHEMA = "v6_migration_test";

    // The workout columns that existed before V6, in table order.
    private static final String OLD_WORKOUT_COLUMNS =
            "id, workout_date, notes, program_day_id, started_at, finished_at, client_id";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    private Map<String, List<String>> tablesBefore;
    private Map<String, List<String>> tablesAfter;
    private List<String> workoutsBefore;
    private List<String> workoutsAfter;
    private List<String> workoutColumnsBefore;
    private List<String> workoutColumnsAfter;
    private List<String> sourcesAfter;

    @BeforeAll
    void fillAVersion5DatabaseAndRunV6() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        migrateTo("5");
        fill();

        tablesBefore = everyOtherTable();
        workoutsBefore = oldWorkoutColumns();
        workoutColumnsBefore = workoutColumnDefinitions();
        migrateTo("6");
        tablesAfter = everyOtherTable();
        workoutsAfter = oldWorkoutColumns();
        workoutColumnsAfter = workoutColumnDefinitions();
        sourcesAfter = jdbc.queryForList("SELECT source FROM " + t("workouts") + " ORDER BY id", String.class);
    }

    @AfterAll
    void dropSchemas() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        jdbc.execute("DROP SCHEMA IF EXISTS " + SPRING_SCHEMA + " CASCADE");
    }

    private void migrateTo(String version) {
        Flyway.configure().dataSource(dataSource).defaultSchema(SCHEMA).target(version).load().migrate();
    }

    private static String t(String table) {
        return SCHEMA + "." + table;
    }

    // ---------- the V5 data ----------

    private void fill() {
        jdbc.update("INSERT INTO " + t("profile") + " (height_in, sex) VALUES (70.50, 'MALE')");

        // A 7-day program: every weekday, with the optional columns filled on some days.
        String[][] days = {
                {"1", "LIFT", "Lift 1: legs + push", "Marino", "07:00"},
                {"2", "CLIMB", "Climb", "Brookline", "18:30"},
                {"3", "LIFT", "Lift 2: pull", "Marino", null},
                {"4", "REST", "Rest", null, null},
                {"5", "LIFT", "Lift 3: full body", null, "06:45"},
                {"6", "CLIMB", "Climb", "South Boston", null},
                {"7", "REST", "Rest", null, null}};
        Map<Integer, Long> dayIds = new LinkedHashMap<>();
        for (String[] day : days) {
            dayIds.put(Integer.parseInt(day[0]), jdbc.queryForObject("INSERT INTO " + t("program_days")
                    + " (day_of_week, session_type, name, location, start_time) VALUES (?, ?, ?, ?, CAST(? AS time)) "
                    + "RETURNING id", Long.class, Integer.parseInt(day[0]), day[1], day[2], day[3], day[4]));
        }
        long squatSlot = plannedExercise(dayIds.get(1), 1, "Hack squat", 3, "135.00", "{\"Leg press\"}");
        plannedExercise(dayIds.get(1), 2, "Incline press", 3, null, "{}");
        long rowSlot = plannedExercise(dayIds.get(3), 1, "Chest-supported row", 4, "120.50", "{\"Cable row\",\"T-bar row\"}");
        plannedExercise(dayIds.get(5), 1, "Deadlift", 2, "225.00", "{}");

        // Workout 1: the new form, with a client id, times, a swap, a note, tags and sets with and without RIR.
        long first = jdbc.queryForObject("INSERT INTO " + t("workouts") + " (workout_date, notes, program_day_id, "
                + "started_at, finished_at, client_id) VALUES ('2026-11-02', 'Felt strong', ?, "
                + "'2026-11-02T12:00:00Z', '2026-11-02T13:10:00Z', ?) RETURNING id", Long.class,
                dayIds.get(1), UUID.fromString("7d1c2f9e-2a3b-4c5d-8e9f-0a1b2c3d4e5f"));
        long squat = exercise(first, 1, "Leg press", squatSlot, "Hack squat", "DONE", "EQUIPMENT_BUSY",
                "Machine taken", "{felt_strong,belt}");
        set(first, squat, "Leg press", 1, 10, "270.00", 2);
        set(first, squat, "Leg press", 2, 9, "270.00", null);
        long press = exercise(first, 2, "Incline press", null, null, "SKIPPED", "PAIN", null, "{pain:shoulder}");
        assertTrue(press > 0);

        // Workout 2: the old flat form, no client id, not linked to the plan, no times.
        long second = jdbc.queryForObject("INSERT INTO " + t("workouts") + " (workout_date) VALUES ('2026-10-30') "
                + "RETURNING id", Long.class);
        long bench = exercise(second, 1, "Bench", null, null, "DONE", null, null, "{}");
        set(second, bench, "Bench", 1, 8, "135.50", null);
        set(second, bench, "Bench", 2, 8, "135.50", 1);

        // Workout 3: a client id and a planned slot, linked to Wednesday.
        long third = jdbc.queryForObject("INSERT INTO " + t("workouts") + " (workout_date, program_day_id, client_id) "
                + "VALUES ('2026-11-04', ?, ?) RETURNING id", Long.class, dayIds.get(3),
                UUID.fromString("0e4b8a61-3c2d-4f1e-9b8a-7c6d5e4f3a2b"));
        long row = exercise(third, 1, "Chest-supported row", rowSlot, "Chest-supported row", "DONE", null,
                "Seat 4", "{straps}");
        set(third, row, "Chest-supported row", 1, 12, "120.50", 0);

        // Workout 4: no sets at all, notes only.
        jdbc.update("INSERT INTO " + t("workouts") + " (workout_date, notes) VALUES ('2026-11-06', 'Only a note')");

        // 16 plan changes: ME and CLAUDE, each proposed, approved and rejected, some for a deleted day.
        String[] statuses = {"PROPOSED", "APPROVED", "REJECTED", "APPROVED"};
        for (int i = 0; i < 16; i++) {
            String status = statuses[(i / 2) % statuses.length];
            String by = i % 2 == 0 ? "ME" : "CLAUDE";
            int dayOfWeek = i % 7 + 1;
            Long dayId = i % 5 == 4 ? null : dayIds.get(dayOfWeek);
            String previous = i % 3 == 0 ? null : "{\"name\": \"Old " + i + "\", \"exercises\": []}";
            jdbc.update("INSERT INTO " + t("plan_changes") + " (program_day_id, status, proposed_by, previous_plan, "
                    + "new_plan, change_reason, created_at, decided_at, day_of_week, version) "
                    + "VALUES (?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?, CAST(? AS timestamptz), "
                    + "CAST(? AS timestamptz), ?, ?)",
                    dayId, status, by, previous,
                    "{\"name\": \"New " + i + "\", \"sessionType\": \"LIFT\", \"exercises\": [{\"sets\": " + (i + 1) + "}]}",
                    i % 4 == 0 ? null : "Reason " + i,
                    "2026-11-" + String.format("%02d", i + 1) + "T10:00:00Z",
                    status.equals("PROPOSED") ? null : "2026-11-" + String.format("%02d", i + 2) + "T09:00:00Z",
                    dayOfWeek, i % 3);
        }

        // Other tables, so "every other table is unchanged" covers them too.
        long session = jdbc.queryForObject("INSERT INTO " + t("climb_sessions") + " (session_date, gym, "
                + "duration_minutes, notes) VALUES ('2026-11-03', 'BROOKLINE', 90, 'Crimpy') RETURNING id", Long.class);
        jdbc.update("INSERT INTO " + t("climbs") + " (climb_session_id, grade, attempts, sent) VALUES (?, 4, 3, true)",
                session);
        jdbc.update("INSERT INTO " + t("weekly_checkins") + " (week_start, average_weight_lbs, waist_inches, notes, "
                + "created_at, updated_at) VALUES ('2026-11-02', 180.25, 32.50, 'Week 1', "
                + "'2026-11-08T20:00:00Z', '2026-11-08T20:05:00Z')");
        jdbc.update("INSERT INTO " + t("body_measurements") + " (measurement_date, body_weight_lbs, neck_in, waist_in) "
                + "VALUES ('2026-11-01', 181.00, 15.50, 32.75)");
        jdbc.update("INSERT INTO " + t("exercise_pinned_notes") + " (exercise_key, exercise_name, note, updated_at) "
                + "VALUES ('hack squat', 'Hack squat', 'Feet high', '2026-11-01T12:00:00Z')");

        // OAuth rows with made-up values. Nothing here is a real client, token or secret.
        jdbc.update("INSERT INTO " + t("oauth2_registered_client") + " (id, client_id, client_id_issued_at, "
                + "client_name, client_authentication_methods, authorization_grant_types, redirect_uris, scopes, "
                + "client_settings, token_settings) VALUES ('reg-1', 'client-abc', '2026-11-01T00:00:00Z', 'Claude', "
                + "'none', 'authorization_code,refresh_token', 'https://claude.ai/api/mcp/auth_callback', 'fitness', "
                + "'{\"settings.client.require-proof-key\":true}', '{\"settings.token.reuse-refresh-tokens\":false}')");
        jdbc.update("INSERT INTO " + t("oauth2_authorization") + " (id, registered_client_id, principal_name, "
                + "authorization_grant_type, authorized_scopes, attributes, access_token_value, access_token_issued_at, "
                + "access_token_expires_at, access_token_type, access_token_scopes, refresh_token_value) VALUES "
                + "('auth-1', 'reg-1', 'test-user', 'authorization_code', 'fitness', '{}', 'made-up-access-token', "
                + "'2026-11-01T00:00:00Z', '2026-11-01T01:00:00Z', 'Bearer', 'fitness', 'made-up-refresh-token')");
        jdbc.update("INSERT INTO " + t("oauth2_authorization_consent") + " (registered_client_id, principal_name, "
                + "authorities) VALUES ('reg-1', 'test-user', 'SCOPE_fitness')");
    }

    private long plannedExercise(long dayId, int position, String name, int sets, String startWeight,
                                 String alternatives) {
        return jdbc.queryForObject("INSERT INTO " + t("planned_exercises") + " (program_day_id, position, "
                + "exercise_name, sets, rep_min, rep_max, rir_min, rir_max, start_weight_lbs, alternatives) "
                + "VALUES (?, ?, ?, ?, 6, 10, 1, 2, CAST(? AS numeric), CAST(? AS text[])) RETURNING id", Long.class,
                dayId, position, name, sets, startWeight, alternatives);
    }

    private long exercise(long workoutId, int position, String name, Long slot, String slotName, String status,
                          String reason, String note, String tags) {
        return jdbc.queryForObject("INSERT INTO " + t("workout_exercises") + " (workout_id, position, exercise_name, "
                + "planned_exercise_id, planned_exercise_name, status, change_reason, note, tags) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS text[])) RETURNING id", Long.class,
                workoutId, position, name, slot, slotName, status, reason, note, tags);
    }

    private void set(long workoutId, long exerciseId, String name, int setNumber, int reps, String weight,
                     Integer repsLeft) {
        jdbc.update("INSERT INTO " + t("exercise_sets") + " (workout_id, workout_exercise_id, exercise_name, "
                + "set_number, reps, weight_lbs, reps_left) VALUES (?, ?, ?, ?, ?, CAST(? AS numeric), ?)",
                workoutId, exerciseId, name, setNumber, reps, weight, repsLeft);
    }

    // ---------- snapshots ----------

    // Every row of every table except workouts (compared column by column below) and Flyway's own history,
    // each row as its full text, in a fixed order.
    private Map<String, List<String>> everyOtherTable() {
        List<String> tables = jdbc.queryForList("SELECT table_name FROM information_schema.tables "
                + "WHERE table_schema = ? AND table_type = 'BASE TABLE' "
                + "AND table_name NOT IN ('workouts', 'flyway_schema_history') ORDER BY table_name", String.class, SCHEMA);
        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (String table : tables) {
            rows.put(table, jdbc.queryForList("SELECT r::text FROM " + t(table) + " r ORDER BY r::text", String.class));
        }
        return rows;
    }

    private List<String> oldWorkoutColumns() {
        return jdbc.queryForList("SELECT ROW(" + OLD_WORKOUT_COLUMNS + ")::text FROM " + t("workouts") + " ORDER BY id",
                String.class);
    }

    private List<String> workoutColumnDefinitions() {
        return jdbc.queryForList("SELECT column_name || ' ' || data_type || ' ' || is_nullable || ' ' "
                + "|| COALESCE(column_default, '-') FROM information_schema.columns "
                + "WHERE table_schema = ? AND table_name = 'workouts' ORDER BY ordinal_position", String.class, SCHEMA);
    }

    // ---------- V6 changed only what it should ----------

    @Test
    void v1ToV6AreAllApplied() {
        // type 'SQL' leaves out the row Flyway adds when it creates the schema itself.
        List<String> history = jdbc.queryForList("SELECT version || ' ' || success FROM " + t("flyway_schema_history")
                + " WHERE type = 'SQL' ORDER BY installed_rank", String.class);

        assertEquals(List.of("1 true", "2 true", "3 true", "4 true", "5 true", "6 true"), history);
    }

    // Read right after V6, before the constraint tests add rows of their own.
    @Test
    void everyExistingWorkoutIsApp() {
        assertEquals(List.of("APP", "APP", "APP", "APP"), sourcesAfter);
    }

    @Test
    void everyOldWorkoutFieldIsUnchanged() {
        assertEquals(4, workoutsBefore.size());
        assertEquals(workoutsBefore, workoutsAfter);
    }

    // The old columns keep their type, nullability and default. The only new column is source, at the end.
    @Test
    void theOnlyNewWorkoutColumnIsSource() {
        assertEquals(workoutColumnsBefore, workoutColumnsAfter.subList(0, workoutColumnsAfter.size() - 1));
        assertEquals("source character varying NO 'APP'::character varying",
                workoutColumnsAfter.get(workoutColumnsAfter.size() - 1));
    }

    @Test
    void everyOtherTableIsIdentical() {
        assertEquals(tablesBefore.keySet(), tablesAfter.keySet());
        assertEquals(tablesBefore, tablesAfter);
    }

    // Guards against a snapshot that is empty by mistake: these counts are the rows fill() made.
    @Test
    void theSnapshotsHoldTheRowsThatWereInserted() {
        assertEquals(1, tablesAfter.get("profile").size());
        assertEquals(7, tablesAfter.get("program_days").size());
        assertEquals(4, tablesAfter.get("planned_exercises").size());
        assertEquals(16, tablesAfter.get("plan_changes").size());
        assertEquals(4, tablesAfter.get("workout_exercises").size());
        assertEquals(5, tablesAfter.get("exercise_sets").size());
        assertEquals(1, tablesAfter.get("oauth2_registered_client").size());
        assertEquals(1, tablesAfter.get("oauth2_authorization").size());
        assertEquals(1, tablesAfter.get("oauth2_authorization_consent").size());
        assertEquals(List.of("CLAUDE APPROVED 4", "CLAUDE PROPOSED 2", "CLAUDE REJECTED 2", "ME APPROVED 4",
                "ME PROPOSED 2", "ME REJECTED 2"), jdbc.queryForList("SELECT proposed_by || ' ' || status || ' ' "
                + "|| COUNT(*) FROM " + t("plan_changes") + " GROUP BY proposed_by, status ORDER BY 1", String.class));
    }

    // ---------- the new constraints ----------

    @Test
    void anUnknownSourceIsRefused() {
        assertViolates("workouts_source_valid", "23514", () -> jdbc.update("INSERT INTO " + t("workouts")
                + " (workout_date, source, client_id) VALUES ('2026-11-09', 'OTHER', ?)", UUID.randomUUID()));
    }

    @Test
    void anImportWithoutAClientIdIsRefused() {
        assertViolates("workouts_import_has_client_id", "23514", () -> jdbc.update("INSERT INTO " + t("workouts")
                + " (workout_date, source) VALUES ('2026-11-09', 'IMPORT')"));
    }

    @Test
    void aClientIdCanOnlyBeUsedOnce() {
        UUID clientId = UUID.randomUUID();
        jdbc.update("INSERT INTO " + t("workouts") + " (workout_date, client_id) VALUES ('2026-11-09', ?)", clientId);

        assertViolates("workouts_client_id_key", "23505", () -> jdbc.update("INSERT INTO " + t("workouts")
                + " (workout_date, source, client_id) VALUES ('2026-11-10', 'IMPORT', ?)", clientId));
    }

    @Test
    void manyWorkoutsCanHaveNoClientId() {
        int before = jdbc.queryForObject("SELECT COUNT(*) FROM " + t("workouts") + " WHERE client_id IS NULL",
                Integer.class);
        jdbc.update("INSERT INTO " + t("workouts") + " (workout_date) VALUES ('2026-11-11')");
        jdbc.update("INSERT INTO " + t("workouts") + " (workout_date, source) VALUES ('2026-11-12', 'APP')");

        assertEquals(before + 2, jdbc.queryForObject("SELECT COUNT(*) FROM " + t("workouts")
                + " WHERE client_id IS NULL", Integer.class));
    }

    @Test
    void anImportWithAClientIdIsAllowed() {
        UUID clientId = UUID.randomUUID();
        jdbc.update("INSERT INTO " + t("workouts") + " (workout_date, source, client_id) VALUES ('2026-11-13', "
                + "'IMPORT', ?)", clientId);

        assertEquals("IMPORT", jdbc.queryForObject("SELECT source FROM " + t("workouts") + " WHERE client_id = ?",
                String.class, clientId));
    }

    private static void assertViolates(String constraint, String sqlState, Runnable insert) {
        DataIntegrityViolationException ex = assertThrows(DataIntegrityViolationException.class, insert::run);
        Throwable cause = ex;
        while (cause != null && !(cause instanceof SQLException)) {
            cause = cause.getCause();
        }
        assertNotNull(cause, "no SQLException under " + ex);
        assertEquals(sqlState, ((SQLException) cause).getSQLState());
        assertTrue(cause.getMessage().contains("\"" + constraint + "\""), cause.getMessage());
    }
}
