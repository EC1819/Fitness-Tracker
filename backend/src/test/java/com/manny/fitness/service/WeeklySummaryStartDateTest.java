package com.manny.fitness.service;

import com.manny.fitness.config.PlanProperties;
import com.manny.fitness.dto.WeeklySummaryResponse;
import com.manny.fitness.dto.WeeklySummaryResponse.CheckIn;
import com.manny.fitness.dto.WeeklySummaryResponse.Climbing;
import com.manny.fitness.dto.WeeklySummaryResponse.LiftDay;
import com.manny.fitness.dto.WeeklySummaryResponse.OtherWorkout;
import com.manny.fitness.dto.WeeklySummaryResponse.Sets;
import com.manny.fitness.mcp.ReadTools;
import com.manny.fitness.mcp.ToolResults;
import com.manny.fitness.model.WorkoutSource;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

// The plan start date in the weekly report, on a real PostgreSQL in its own throwaway schema (see
// WeeklySummaryServiceTest). Each test builds the service with the start date it needs, through the same constructor
// Spring uses. get_week is checked against the report for every week, through a real ReadTools on the same data.
//
// The plan used by every test: lifts on Monday (3 + 2 sets), Wednesday (4) and Friday (3), climbing on Thursday,
// rest on Sunday. Weeks: BEFORE is 2027-01-04, START is 2027-01-11 (the real start date), AFTER is 2027-01-18.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + WeeklySummaryStartDateTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + WeeklySummaryStartDateTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + WeeklySummaryStartDateTest.SCHEMA
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WeeklySummaryStartDateTest {

    static final String SCHEMA = "weekly_start_date_test";

    private static final LocalDate BEFORE = LocalDate.of(2027, 1, 4);
    private static final LocalDate START = LocalDate.of(2027, 1, 11);
    private static final LocalDate AFTER = LocalDate.of(2027, 1, 18);
    private static final ZoneId BOSTON = ZoneId.of("America/New_York");

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ProgramService programService;

    @Autowired
    private WorkoutService workoutService;

    @Autowired
    private ClimbSessionService climbSessionService;

    @Autowired
    private ExerciseNoteService noteService;

    @Autowired
    private JsonMapper jsonMapper;

    private long monday;
    private long wednesday;
    private long friday;

    // The rule of the service startingOn built last. readTools gives get_week the same one.
    private CurrentTraining currentTraining;

    @BeforeEach
    void startWithThePlan() {
        jdbc.execute("TRUNCATE " + t("program_days") + ", " + t("workouts") + ", " + t("climb_sessions") + ", "
                + t("weekly_checkins") + " CASCADE");
        monday = programDay(1, "LIFT", "Lift A");
        plannedExercise(monday, 1, "Squat", 3);
        plannedExercise(monday, 2, "Press", 2);
        wednesday = programDay(3, "LIFT", "Lift B");
        plannedExercise(wednesday, 1, "Row", 4);
        programDay(4, "CLIMB", "Climb");
        friday = programDay(5, "LIFT", "Lift C");
        plannedExercise(friday, 1, "Deadlift", 3);
        programDay(7, "REST", "Rest");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    private WeeklySummaryService startingOn(LocalDate planStart) {
        currentTraining = new CurrentTraining(new PlanProperties(planStart));
        return new WeeklySummaryService(jdbcClient, currentTraining);
    }

    // ---------- the report ----------

    @Test
    void aWeekEntirelyBeforeTheStartHasNoLiftsAndNoSets() {
        sets(workout(BEFORE, monday), 3);
        sets(workout(BEFORE.plusDays(2), wednesday), 4);

        WeeklySummaryService service = startingOn(START);
        WeeklySummaryResponse report = service.getSummary(BEFORE);

        assertEquals(List.of(), report.lifts());
        assertEquals(new Sets(0, 0), report.sets());
        assertEquals(START, report.planStartDate());
        assertGetWeekMatches(service, BEFORE);
    }

    @Test
    void aWeekStartingOnTheStartDateIsANormalWeek() {
        sets(workout(START, monday), 4);
        sets(workout(START.plusDays(6), null), 2); // Sunday, not linked to the plan: its sets still count

        WeeklySummaryService service = startingOn(START);
        WeeklySummaryResponse report = service.getSummary(START);

        assertEquals(List.of(
                new LiftDay(1, "Lift A", START, START, "done"),
                new LiftDay(3, "Lift B", START.plusDays(2), null, "missed"),
                new LiftDay(5, "Lift C", START.plusDays(4), null, "missed")), report.lifts());
        assertEquals(new Sets(12, 6), report.sets());
        assertEquals(START, report.planStartDate());
        assertGetWeekMatches(service, START);
    }

    // The plan starts on Wednesday 2027-01-13: Monday isn't listed, and workouts on Monday and Tuesday don't count.
    @Test
    void aMidWeekStartOnlyCountsTheDaysFromTheStartOn() {
        LocalDate wednesdayStart = START.plusDays(2);
        sets(workout(START, monday), 3);
        sets(workout(START.plusDays(1), wednesday), 2); // Tuesday, for Wednesday's lift, but before the start
        sets(workout(START.plusDays(4), friday), 3);

        WeeklySummaryService service = startingOn(wednesdayStart);
        WeeklySummaryResponse report = service.getSummary(START);

        assertEquals(List.of(
                new LiftDay(3, "Lift B", wednesdayStart, null, "missed"),
                new LiftDay(5, "Lift C", START.plusDays(4), START.plusDays(4), "done")), report.lifts());
        assertEquals(new Sets(7, 3), report.sets());
        assertEquals(wednesdayStart, report.planStartDate());
        assertGetWeekMatches(service, START);
    }

    @Test
    void anImportedWorkoutAfterTheStartNeverCounts() {
        sets(importedWorkout(START, monday), 5);
        sets(workout(START.plusDays(2), wednesday), 1);

        WeeklySummaryService service = startingOn(START);
        WeeklySummaryResponse report = service.getSummary(START);

        assertEquals(List.of(
                new LiftDay(1, "Lift A", START, null, "missed"),
                new LiftDay(3, "Lift B", START.plusDays(2), START.plusDays(2), "done"),
                new LiftDay(5, "Lift C", START.plusDays(4), null, "missed")), report.lifts());
        assertEquals(new Sets(12, 1), report.sets());
        assertGetWeekMatches(service, START);
    }

    // The plan starts on Thursday. A Wednesday workout for Friday's lift is app-logged and in the week, but before the
    // start, so Friday stays missed and its sets don't count.
    @Test
    void anAppWorkoutBeforeTheStartNeverCounts() {
        LocalDate thursdayStart = START.plusDays(3);
        sets(workout(START.plusDays(2), friday), 3);

        WeeklySummaryService service = startingOn(thursdayStart);
        WeeklySummaryResponse report = service.getSummary(START);

        assertEquals(List.of(new LiftDay(5, "Lift C", START.plusDays(4), null, "missed")), report.lifts());
        assertEquals(new Sets(3, 0), report.sets());
        assertGetWeekMatches(service, START);
    }

    @Test
    void climbingAndCheckInsDoNotDependOnTheStartDate() {
        long session = climbSession(BEFORE.plusDays(3));
        climb(session, 3, 1, true);
        climb(session, 5, 3, true);
        climb(session, 6, 4, false);
        climb(climbSession(START.plusDays(3)), 4, 2, true);
        checkIn(BEFORE, "180.00", "32.50", "Old week");
        checkIn(START, "179.50", "32.25", "First week");

        for (LocalDate planStart : List.of(LocalDate.of(2000, 1, 3), BEFORE, START, START.plusDays(2), AFTER,
                LocalDate.of(2099, 12, 28))) {
            WeeklySummaryService service = startingOn(planStart);
            WeeklySummaryResponse before = service.getSummary(BEFORE);
            WeeklySummaryResponse start = service.getSummary(START);

            assertEquals(new Climbing(1, 3, 2, 1, 5), before.climbing(), planStart.toString());
            assertEquals(new CheckIn(BEFORE, new BigDecimal("180.00"), new BigDecimal("32.50"), "Old week", null),
                    before.checkIn(), planStart.toString());
            assertEquals(new Climbing(1, 1, 1, 0, 4), start.climbing(), planStart.toString());
            assertEquals(new CheckIn(START, new BigDecimal("179.50"), new BigDecimal("32.25"), "First week",
                    new BigDecimal("-0.50")), start.checkIn(), planStart.toString());
            assertEquals(planStart, start.planStartDate());
            assertGetWeekMatches(service, BEFORE);
            assertGetWeekMatches(service, START);
        }
    }

    // ---------- otherWorkouts ----------

    // The plan starts on Wednesday 2027-01-13, so this one week holds every kind of workout:
    //   Mon  APP, linked to Lift A, before the start      -> listed, countsTowardSets false
    //   Tue  APP, not linked, before the start            -> listed, false
    //   Wed  APP, linked to Lift B, current training      -> NOT listed: it makes Lift B done
    //   Thu  APP, not linked, current training            -> listed, true (its sets are in doneSets)
    //   Fri  IMPORT, linked to Lift C                      -> listed, false; Lift C stays missed
    //   Sat  IMPORT, not linked                            -> listed, false
    // plus workouts in the weeks before and after, which are never listed.
    @Test
    void otherWorkoutsListsExactlyTheWorkoutsThatMakeNoPlanDayDone() {
        LocalDate wednesdayStart = START.plusDays(2);
        long preStartLinked = workout(START, monday);
        sets(preStartLinked, 3);
        long preStartExtra = workout(START.plusDays(1), null);
        sets(preStartExtra, 2);
        sets(workout(START.plusDays(2), wednesday), 4);
        long currentExtra = workout(START.plusDays(3), null);
        namedSets(currentExtra, "Curl", 2);
        namedSets(currentExtra, "Dip", 1);
        long importLinked = importedWorkout(START.plusDays(4), friday);
        sets(importLinked, 5);
        long importExtra = importedWorkout(START.plusDays(5), null);
        sets(importExtra, 1);
        sets(importedWorkout(BEFORE.plusDays(6), null), 2);
        sets(workout(AFTER, null), 2);

        WeeklySummaryService service = startingOn(wednesdayStart);
        WeeklySummaryResponse report = service.getSummary(START);

        assertEquals(List.of(
                new OtherWorkout(preStartLinked, START, WorkoutSource.APP, 1, 3, false),
                new OtherWorkout(preStartExtra, START.plusDays(1), WorkoutSource.APP, 1, 2, false),
                new OtherWorkout(currentExtra, START.plusDays(3), WorkoutSource.APP, 2, 3, true),
                new OtherWorkout(importLinked, START.plusDays(4), WorkoutSource.IMPORT, 1, 5, false),
                new OtherWorkout(importExtra, START.plusDays(5), WorkoutSource.IMPORT, 1, 1, false)),
                report.otherWorkouts());
        assertEquals(List.of(
                new LiftDay(3, "Lift B", wednesdayStart, wednesdayStart, "done"),
                new LiftDay(5, "Lift C", START.plusDays(4), null, "missed")), report.lifts());
        // Done sets: the linked current workout (4) plus only the listed rows with countsTowardSets true (3).
        long countedExtraSets = report.otherWorkouts().stream()
                .filter(OtherWorkout::countsTowardSets).mapToLong(OtherWorkout::setCount).sum();
        assertEquals(3, countedExtraSets);
        assertEquals(new Sets(7, 4 + countedExtraSets), report.sets());
        assertGetWeekMatches(service, START);
    }

    // The same week with and without the imports and the pre-start workouts: lifts and sets are identical.
    @Test
    void importsAndPreStartWorkoutsChangeNoCount() {
        LocalDate wednesdayStart = START.plusDays(2);
        sets(workout(START.plusDays(2), wednesday), 4);
        sets(workout(START.plusDays(3), null), 2);
        WeeklySummaryService service = startingOn(wednesdayStart);
        WeeklySummaryResponse clean = service.getSummary(START);

        sets(workout(START, monday), 3);
        sets(workout(START.plusDays(1), wednesday), 3);
        sets(importedWorkout(START.plusDays(4), friday), 5);
        sets(importedWorkout(START.plusDays(2), wednesday), 6);
        sets(importedWorkout(START.plusDays(6), null), 1);
        WeeklySummaryResponse withHistory = service.getSummary(START);

        assertEquals(clean.lifts(), withHistory.lifts());
        assertEquals(clean.sets(), withHistory.sets());
        assertEquals(1, clean.otherWorkouts().size());
        assertEquals(6, withHistory.otherWorkouts().size());
        assertEquals(1, withHistory.otherWorkouts().stream().filter(OtherWorkout::countsTowardSets).count());
    }

    // A week entirely before the start: nothing counts, so every workout is listed, all with countsTowardSets false.
    @Test
    void beforeTheStartEveryWorkoutIsAnOtherWorkout() {
        long linked = workout(BEFORE, monday);
        sets(linked, 3);
        long imported = importedWorkout(BEFORE.plusDays(2), null);
        long empty = workout(BEFORE.plusDays(4), null); // no sets: 0 exercises, 0 sets

        WeeklySummaryService service = startingOn(START);
        WeeklySummaryResponse report = service.getSummary(BEFORE);

        assertEquals(List.of(
                new OtherWorkout(linked, BEFORE, WorkoutSource.APP, 1, 3, false),
                new OtherWorkout(imported, BEFORE.plusDays(2), WorkoutSource.IMPORT, 0, 0, false),
                new OtherWorkout(empty, BEFORE.plusDays(4), WorkoutSource.APP, 0, 0, false)),
                report.otherWorkouts());
        assertEquals(new Sets(0, 0), report.sets());
        assertGetWeekMatches(service, BEFORE);
    }

    // The week that contains a Monday start date: from the start on, an app workout linked to its day is not listed.
    @Test
    void theStartWeekListsNothingWhenEveryWorkoutCounts() {
        sets(workout(START, monday), 4);
        sets(workout(START.plusDays(4), friday), 3);

        WeeklySummaryService service = startingOn(START);
        WeeklySummaryResponse report = service.getSummary(START);

        assertEquals(List.of(), report.otherWorkouts());
        assertEquals(new Sets(12, 7), report.sets());
        assertGetWeekMatches(service, START);
    }

    // ---------- get_week ----------

    // Today is Thursday 2027-01-14 and the plan started on Wednesday. Wednesday's lift is in the past, so it stays
    // missed. Friday's is still to come, so get_week calls it upcoming. Monday is before the start and isn't there.
    // Everything else is the report as it is.
    @Test
    void getWeekOnlyRelabelsTheListedLiftsStillToCome() {
        LocalDate wednesdayStart = START.plusDays(2);
        WeeklySummaryService service = startingOn(wednesdayStart);
        ReadTools tools = readTools(service, START.plusDays(3));

        JsonNode report = asJson(service.getSummary(START));
        JsonNode week = json(tools.getWeek(null));

        assertEquals(2, week.get("lifts").size());
        assertEquals("missed", week.get("lifts").get(0).get("status").asString());
        assertEquals("upcoming", week.get("lifts").get(1).get("status").asString());
        assertEquals("missed", report.get("lifts").get(1).get("status").asString());
        ((ObjectNode) report.get("lifts").get(1)).put("status", "upcoming");
        assertEquals(report, week);
        assertEquals(wednesdayStart.toString(), week.get("planStartDate").asString());
    }

    // ---------- helpers ----------

    // Today is long after these weeks, so get_week has nothing to relabel and must equal the report field for field.
    private void assertGetWeekMatches(WeeklySummaryService service, LocalDate weekStart) {
        ReadTools tools = readTools(service, LocalDate.of(2027, 6, 1));
        JsonNode report = asJson(service.getSummary(weekStart));

        assertEquals(report, json(tools.getWeek(weekStart.toString())), weekStart.toString());
    }

    // Written and read back, as the tool's answer is, so numbers like -0.50 are read the same way on both sides.
    private JsonNode asJson(WeeklySummaryResponse report) {
        return jsonMapper.readTree(jsonMapper.writeValueAsString(report));
    }

    private ReadTools readTools(WeeklySummaryService service, LocalDate today) {
        Clock clock = Clock.fixed(ZonedDateTime.of(today.atTime(12, 0), BOSTON).toInstant(), BOSTON);
        return new ReadTools(programService, workoutService, climbSessionService, noteService, service,
                new TrainingHistoryService(workoutService, climbSessionService, currentTraining), currentTraining,
                new ToolResults(jsonMapper), jsonMapper, clock);
    }

    private JsonNode json(CallToolResult result) {
        String text = ((TextContent) result.content().get(0)).text();
        assertFalse(result.isError(), text);
        return jsonMapper.readTree(text);
    }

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

    private long importedWorkout(LocalDate date, Long programDayId) {
        return jdbc.queryForObject("INSERT INTO " + t("workouts") + " (workout_date, program_day_id, source, client_id) "
                + "VALUES (?, ?, 'IMPORT', ?) RETURNING id", Long.class, date, programDayId, UUID.randomUUID());
    }

    private void namedSets(long workoutId, String exerciseName, int count) {
        for (int setNumber = 1; setNumber <= count; setNumber++) {
            jdbc.update("INSERT INTO " + t("exercise_sets") + " (workout_id, exercise_name, set_number, reps, "
                    + "weight_lbs) VALUES (?, ?, ?, 8, 100)", workoutId, exerciseName, setNumber);
        }
    }

    private void sets(long workoutId, int count) {
        for (int setNumber = 1; setNumber <= count; setNumber++) {
            jdbc.update("INSERT INTO " + t("exercise_sets") + " (workout_id, exercise_name, set_number, reps, "
                    + "weight_lbs) VALUES (?, 'Squat', ?, 8, 100)", workoutId, setNumber);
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
                + "VALUES (?, ?, ?, ?)", weekStart, new BigDecimal(weight), new BigDecimal(waist), notes);
    }
}
