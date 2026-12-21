package com.manny.fitness.service;

import com.manny.fitness.config.PlanProperties;
import com.manny.fitness.dto.WeeklySummaryResponse;
import com.manny.fitness.dto.WeeklySummaryResponse.CheckIn;
import com.manny.fitness.dto.WeeklySummaryResponse.Climbing;
import com.manny.fitness.dto.WeeklySummaryResponse.LiftDay;
import com.manny.fitness.dto.WeeklySummaryResponse.Sets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Runs the four report queries against a real PostgreSQL. Like ProposalPersistenceTest it builds its own schema and
// drops it afterwards, so it never reads or changes your real data.
// The service uses table names with no schema, so the connection's search_path is pointed at the test schema.
// All dates are fixed. The week under test is Monday 2026-03-02 to Sunday 2026-03-08.
// These weeks are before the real plan start date (2027-01-11), so PLAN_START_DATE is set to an earlier Monday, the
// same way it would be set on a server. WeeklySummaryStartDateTest tests the start date itself.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + WeeklySummaryServiceTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + WeeklySummaryServiceTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + WeeklySummaryServiceTest.SCHEMA,
        "PLAN_START_DATE=2026-01-05"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WeeklySummaryServiceTest {

    static final String SCHEMA = "weekly_summary_test";

    private static final LocalDate WEEK = LocalDate.of(2026, 3, 2);          // Monday
    private static final LocalDate PREVIOUS_WEEK = LocalDate.of(2026, 2, 23); // Monday
    private static final LocalDate NEXT_WEEK = LocalDate.of(2026, 3, 9);      // Monday

    @Autowired
    private WeeklySummaryService service;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void emptyTheTestSchema() {
        jdbc.execute("TRUNCATE " + t("program_days") + ", " + t("workouts") + ", " + t("climb_sessions") + ", "
                + t("weekly_checkins") + " CASCADE");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    // ---------- the whole report ----------

    @Test
    void aMondayReturnsAllFourSections() {
        long monday = programDay(1, "LIFT", "Lift 1: legs + push");
        long wednesday = programDay(3, "LIFT", "Lift 2: pull");
        programDay(4, "CLIMB", "Climb");
        programDay(5, "REST", "Rest");
        plannedExercise(monday, 1, "Hack squat", 3);
        plannedExercise(monday, 2, "Incline press", 3);
        plannedExercise(wednesday, 1, "Row", 4);

        long mondayWorkout = workout(WEEK, monday);
        sets(mondayWorkout, 5);
        long sundayWorkout = workout(LocalDate.of(2026, 3, 8), null); // last day of the week, not linked to the plan
        sets(sundayWorkout, 2);
        // Outside the range: the day before and the day after.
        sets(workout(LocalDate.of(2026, 3, 1), null), 4);
        sets(workout(NEXT_WEEK, null), 3);

        long session = climbSession(LocalDate.of(2026, 3, 5));
        climb(session, 3, 1, true);
        checkIn(PREVIOUS_WEEK, "180.50", "32.50", null);
        checkIn(WEEK, "179.25", "32.00", "Felt strong");

        WeeklySummaryResponse summary = service.getSummary(WEEK);

        assertEquals(WEEK, summary.weekStart());
        assertEquals(LocalDate.of(2026, 3, 8), summary.weekEnd());
        assertEquals(List.of(
                new LiftDay(1, "Lift 1: legs + push", WEEK, WEEK, "done"),
                new LiftDay(3, "Lift 2: pull", LocalDate.of(2026, 3, 4), null, "missed")), summary.lifts());
        assertEquals(10, summary.sets().plannedSets());   // 3 + 3 + 4, the CLIMB and REST days add nothing
        assertEquals(7, summary.sets().doneSets());       // 5 + 2: Sunday counts, the days before and after do not
        assertEquals(new Climbing(1, 1, 1, 1, 3), summary.climbing());
        assertEquals(new CheckIn(WEEK, new BigDecimal("179.25"), new BigDecimal("32.00"), "Felt strong",
                new BigDecimal("-1.25")), summary.checkIn());
    }

    // The default start (2027-01-11) would hide every lift of this week. PLAN_START_DATE moved it, and it shows.
    @Test
    void thePlanStartDateOverrideChangesTheReport() {
        long monday = programDay(1, "LIFT", "Lift 1");
        plannedExercise(monday, 1, "Hack squat", 3);
        sets(workout(WEEK, monday), 2);

        WeeklySummaryResponse overridden = service.getSummary(WEEK);
        WeeklySummaryResponse withDefault = new WeeklySummaryService(jdbcClient,
                new CurrentTraining(new PlanProperties(LocalDate.of(2027, 1, 11)))).getSummary(WEEK);

        assertEquals(LocalDate.of(2026, 1, 5), overridden.planStartDate());
        assertEquals(List.of(new LiftDay(1, "Lift 1", WEEK, WEEK, "done")), overridden.lifts());
        assertEquals(new Sets(3, 2), overridden.sets());
        assertEquals(List.of(), withDefault.lifts());
        assertEquals(new Sets(0, 0), withDefault.sets());
    }

    @Test
    void aWorkoutFromAnotherWeekDoesNotMakeADayDone() {
        long monday = programDay(1, "LIFT", "Lift 1");
        workout(PREVIOUS_WEEK, monday);

        assertEquals(List.of(new LiftDay(1, "Lift 1", WEEK, null, "missed")), service.getSummary(WEEK).lifts());
        assertEquals(List.of(new LiftDay(1, "Lift 1", PREVIOUS_WEEK, PREVIOUS_WEEK, "done")),
                service.getSummary(PREVIOUS_WEEK).lifts());
    }

    @Test
    void anEmptyDatabaseGivesZerosAndNulls() {
        WeeklySummaryResponse summary = service.getSummary(WEEK);

        assertEquals(List.of(), summary.lifts());
        assertEquals(0, summary.sets().plannedSets()); // COALESCE: no plan is 0, not null
        assertEquals(0, summary.sets().doneSets());
        assertEquals(new Climbing(0, 0, 0, 0, null), summary.climbing());
        assertNull(summary.checkIn());
    }

    // ---------- climbing ----------

    @Test
    void aWeekWithNoClimbingSessionsHasZeroCountsAndNoHardestSend() {
        // A session in the next week must not leak into this one.
        climb(climbSession(NEXT_WEEK), 5, 1, true);

        assertEquals(new Climbing(0, 0, 0, 0, null), service.getSummary(WEEK).climbing());
    }

    @Test
    void sessionsAreNotCountedOncePerClimb() {
        long busy = climbSession(LocalDate.of(2026, 3, 3));
        climb(busy, 2, 1, true);
        climb(busy, 3, 2, true);
        climb(busy, 4, 4, false);
        long short_ = climbSession(LocalDate.of(2026, 3, 6));
        climb(short_, 1, 1, true);
        climbSession(LocalDate.of(2026, 3, 7)); // a session with no climbs still counts as a session, adds no climbs
        climb(climbSession(LocalDate.of(2026, 3, 9)), 6, 1, true); // next week

        Climbing climbing = service.getSummary(WEEK).climbing();

        assertEquals(3, climbing.sessions()); // 3 sessions, not 4 (one per climb) and not 5
        assertEquals(4, climbing.climbs());
    }

    @Test
    void sendsAndFlashesAreCountedSeparately() {
        long session = climbSession(LocalDate.of(2026, 3, 4));
        climb(session, 2, 1, true);   // flash
        climb(session, 3, 1, true);   // flash
        climb(session, 4, 3, true);   // send, but not on the first attempt
        climb(session, 5, 5, false);  // attempted, not sent
        climb(session, 4, 1, false);  // one attempt but not sent: not a flash

        Climbing climbing = service.getSummary(WEEK).climbing();

        assertEquals(5, climbing.climbs());
        assertEquals(3, climbing.sends());
        assertEquals(2, climbing.flashes());
    }

    @Test
    void hardestSendIgnoresClimbsThatWereNotSent() {
        long first = climbSession(LocalDate.of(2026, 3, 3));
        climb(first, 2, 1, true);
        climb(first, 4, 2, true);
        climb(first, 8, 6, false); // harder, but not sent
        long second = climbSession(LocalDate.of(2026, 3, 7));
        climb(second, 3, 1, true);

        assertEquals(4, service.getSummary(WEEK).climbing().hardestSend());
    }

    @Test
    void hardestSendIsNullWhenNothingWasSent() {
        climb(climbSession(LocalDate.of(2026, 3, 3)), 5, 4, false);

        Climbing climbing = service.getSummary(WEEK).climbing();

        assertEquals(1, climbing.climbs());
        assertEquals(0, climbing.sends());
        assertNull(climbing.hardestSend());
    }

    @Test
    void aSentVbIsAHardestSendOfMinusOneNotNull() {
        climb(climbSession(LocalDate.of(2026, 3, 3)), -1, 1, true);

        assertEquals(-1, service.getSummary(WEEK).climbing().hardestSend());
    }

    // ---------- weekly check-in ----------

    @Test
    void aWeekWithNoCheckInHasNullCheckInButKeepsTheOtherSections() {
        checkIn(PREVIOUS_WEEK, "180.50", "32.50", null); // a different week's check-in must not be returned
        climb(climbSession(LocalDate.of(2026, 3, 3)), 2, 1, true);

        WeeklySummaryResponse summary = service.getSummary(WEEK);

        assertNull(summary.checkIn());
        assertEquals(1, summary.climbing().sessions());
    }

    @Test
    void weightChangeIsThisWeeksAverageMinusLastWeeks() {
        checkIn(PREVIOUS_WEEK, "180.50", "32.50", null);
        checkIn(WEEK, "179.25", "32.00", "Felt strong");

        CheckIn checkIn = service.getSummary(WEEK).checkIn();

        assertEquals(new BigDecimal("-1.25"), checkIn.weightChange());
        assertEquals(new BigDecimal("179.25"), checkIn.averageWeightLbs());
        assertEquals(new BigDecimal("32.00"), checkIn.waistInches());
        assertEquals("Felt strong", checkIn.notes());
    }

    @Test
    void aGainIsPositive() {
        checkIn(PREVIOUS_WEEK, "180.00", null, null);
        checkIn(WEEK, "181.50", null, null);

        assertEquals(new BigDecimal("1.50"), service.getSummary(WEEK).checkIn().weightChange());
    }

    @Test
    void theFirstCheckInHasNullWeightChange() {
        checkIn(WEEK, "179.25", "32.00", "First week");

        CheckIn checkIn = service.getSummary(WEEK).checkIn();

        assertNull(checkIn.weightChange());
        assertEquals(new BigDecimal("179.25"), checkIn.averageWeightLbs());
    }

    @Test
    void theLagQueryStillSeesThePreviousWeekWhenOtherWeeksExist() {
        // If the requested week were filtered BEFORE LAG ran, the earlier row would be gone and this would be null.
        checkIn(LocalDate.of(2026, 2, 16), "182.00", null, null);
        checkIn(PREVIOUS_WEEK, "180.50", null, null);
        checkIn(WEEK, "179.25", null, null);
        checkIn(NEXT_WEEK, "178.00", null, null);

        assertEquals(new BigDecimal("-1.25"), service.getSummary(WEEK).checkIn().weightChange());
        assertEquals(new BigDecimal("-1.50"), service.getSummary(PREVIOUS_WEEK).checkIn().weightChange());
        assertEquals(new BigDecimal("-1.25"), service.getSummary(NEXT_WEEK).checkIn().weightChange());
    }

    @Test
    void weightChangeIsNullWhenTheWeekBeforeHasNoCheckIn() {
        // The latest earlier check-in is two weeks back, which is not "the previous week".
        checkIn(LocalDate.of(2026, 2, 16), "182.00", null, null);
        checkIn(WEEK, "179.25", null, null);

        assertNull(service.getSummary(WEEK).checkIn().weightChange());
    }

    @Test
    void weightChangeIsNullWhenAWeightWasLeftOut() {
        checkIn(PREVIOUS_WEEK, null, "32.50", null);
        checkIn(WEEK, "179.25", "32.00", null);
        checkIn(NEXT_WEEK, null, "31.50", null);

        assertNull(service.getSummary(WEEK).checkIn().weightChange());      // last week had no weight
        assertNull(service.getSummary(NEXT_WEEK).checkIn().weightChange()); // this week has no weight
        assertNull(service.getSummary(NEXT_WEEK).checkIn().averageWeightLbs());
    }

    // ---------- helpers: plain inserts so each test shows exactly the data it uses ----------

    private static String t(String table) {
        return SCHEMA + "." + table;
    }

    private long programDay(int dayOfWeek, String sessionType, String name) {
        return jdbc.queryForObject("INSERT INTO " + t("program_days") + " (day_of_week, session_type, name) "
                + "VALUES (?, ?, ?) RETURNING id", Long.class, dayOfWeek, sessionType, name);
    }

    private void plannedExercise(long programDayId, int position, String name, int sets) {
        jdbc.update("INSERT INTO " + t("planned_exercises") + " (program_day_id, position, exercise_name, sets, "
                + "rep_min, rep_max, rir_min, rir_max) VALUES (?, ?, ?, ?, 6, 10, 1, 2)",
                programDayId, position, name, sets);
    }

    private long workout(LocalDate date, Long programDayId) {
        return jdbc.queryForObject("INSERT INTO " + t("workouts") + " (workout_date, program_day_id) "
                + "VALUES (?, ?) RETURNING id", Long.class, date, programDayId);
    }

    private void sets(long workoutId, int count) {
        for (int setNumber = 1; setNumber <= count; setNumber++) {
            jdbc.update("INSERT INTO " + t("exercise_sets") + " (workout_id, exercise_name, set_number, reps, "
                    + "weight_lbs) VALUES (?, 'Hack squat', ?, 8, 100)", workoutId, setNumber);
        }
    }

    private long climbSession(LocalDate date) {
        return jdbc.queryForObject("INSERT INTO " + t("climb_sessions") + " (session_date, gym) "
                + "VALUES (?, 'BROOKLINE') RETURNING id", Long.class, date);
    }

    private void climb(long sessionId, int grade, int attempts, boolean sent) {
        jdbc.update("INSERT INTO " + t("climbs") + " (climb_session_id, grade, attempts, sent) VALUES (?, ?, ?, ?)",
                sessionId, grade, attempts, sent);
    }

    private void checkIn(LocalDate weekStart, String weight, String waist, String notes) {
        jdbc.update("INSERT INTO " + t("weekly_checkins") + " (week_start, average_weight_lbs, waist_inches, notes) "
                + "VALUES (?, ?, ?, ?)", weekStart, weight == null ? null : new BigDecimal(weight),
                waist == null ? null : new BigDecimal(waist), notes);
    }
}
