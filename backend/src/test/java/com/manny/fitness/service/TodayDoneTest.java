package com.manny.fitness.service;

import com.manny.fitness.mcp.ReadTools;
import com.manny.fitness.mcp.ToolResults;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// "Is today's session done?" in get_today and GET /api/program/today, on a real PostgreSQL in its own throwaway schema.
// A lift day only counts as done when a current-training workout (APP, on or after the plan start date) on that date
// is linked to it: never an IMPORT workout, never an app workout from before the start. Climbing is unchanged.
// The plan starts on Monday 2027-01-11. The plan: Lift A on Monday, Climb on Thursday, Rest on Sunday.
// Both answers are checked in every test, so they can't disagree. The app.auth values are dummy test-only values.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + TodayDoneTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + TodayDoneTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + TodayDoneTest.SCHEMA,
        "app.auth.username=test-user",
        "app.auth.password-hash=not-used-by-this-test",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.auth.token-days=1",
        "app.plan-start-date=2027-01-11"
})
// @DirtiesContext closes this class's Spring context (and its database connections) when it is done, so the full
// suite stays under PostgreSQL's connection limit, as in WeeklySummaryStartDateTest.
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TodayDoneTest {

    static final String SCHEMA = "today_done_test";

    private static final LocalDate START_MONDAY = LocalDate.of(2027, 1, 11);
    private static final LocalDate LATER_MONDAY = LocalDate.of(2027, 1, 18);
    private static final LocalDate MONDAY_BEFORE = LocalDate.of(2027, 1, 4);
    private static final ZoneId BOSTON = ZoneId.of("America/New_York");

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private TokenService tokenService;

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
    private WeeklySummaryService summaryService;

    @Autowired
    private TrainingHistoryService history;

    @Autowired
    private CurrentTraining currentTraining;

    @Autowired
    private JsonMapper jsonMapper;

    private MockMvc mockMvc;
    private long liftDay;

    @BeforeAll
    void buildMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @BeforeEach
    void startWithThePlan() {
        jdbc.execute("TRUNCATE " + t("program_days") + ", " + t("workouts") + ", " + t("climb_sessions") + " CASCADE");
        liftDay = programDay(1, "LIFT", "Lift A");
        jdbc.update("INSERT INTO " + t("planned_exercises") + " (program_day_id, position, exercise_name, sets, "
                + "rep_min, rep_max, rir_min, rir_max) VALUES (?, 1, 'Squat', 3, 6, 10, 1, 2)", liftDay);
        programDay(4, "CLIMB", "Climb");
        programDay(7, "REST", "Rest");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void aLiftDayWithNoWorkoutIsNotDone() throws Exception {
        assertDone(false, LATER_MONDAY);
    }

    @Test
    void aCurrentTrainingWorkoutLinkedToTheDayMakesItDone() throws Exception {
        appWorkout(LATER_MONDAY, liftDay);
        assertDone(true, LATER_MONDAY);
    }

    @Test
    void theStartDateItselfCounts() throws Exception {
        appWorkout(START_MONDAY, liftDay);
        assertDone(true, START_MONDAY);
    }

    @Test
    void anImportWorkoutLinkedToTheDayNeverMakesItDone() throws Exception {
        importWorkout(LATER_MONDAY, liftDay);
        assertDone(false, LATER_MONDAY);
    }

    @Test
    void anAppWorkoutBeforeTheStartNeverMakesItDone() throws Exception {
        appWorkout(MONDAY_BEFORE, liftDay);
        assertDone(false, MONDAY_BEFORE);
    }

    @Test
    void aCurrentWorkoutNotLinkedToTheDayDoesNotMakeItDone() throws Exception {
        appWorkout(LATER_MONDAY, null);
        assertDone(false, LATER_MONDAY);
    }

    // Climbing is unchanged: a session that date is enough, even before the plan start.
    @Test
    void aClimbingDayIsDoneByAnySessionThatDate() throws Exception {
        LocalDate thursdayBefore = LocalDate.of(2027, 1, 7);
        assertDone(false, thursdayBefore);
        jdbc.update("INSERT INTO " + t("climb_sessions") + " (session_date, gym) VALUES (?, 'BROOKLINE')",
                thursdayBefore);
        assertDone(true, thursdayBefore);
    }

    @Test
    void aRestDayHasNoDone() throws Exception {
        LocalDate sunday = LocalDate.of(2027, 1, 17);
        assertFalse(getToday(sunday).has("done"));
        assertTrue(programToday(sunday).get("done").isNull());
    }

    // The old fields of /api/program/today keep their names and values: the answer is the day from GET /api/program,
    // plus done. So the Today screen, which reads only the old fields, gets exactly what it got before.
    @Test
    void programTodayIsTheOldAnswerPlusDone() throws Exception {
        appWorkout(LATER_MONDAY, liftDay);

        ObjectNode today = (ObjectNode) programToday(LATER_MONDAY);
        JsonNode program = jsonMapper.readTree(mockMvc.perform(get("/api/program").header("Authorization", token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        assertTrue(today.get("done").asBoolean());
        today.remove("done");
        assertEquals(program.get(0), today);
    }

    @Test
    void getTodayIncludesThePlanStartDate() {
        assertEquals("2027-01-11", getToday(LATER_MONDAY).get("planStartDate").asString());
        assertEquals("2027-01-11", getToday(LocalDate.of(2027, 1, 19)).get("planStartDate").asString()); // nothing planned
    }

    // ---------- helpers ----------

    private void assertDone(boolean expected, LocalDate date) throws Exception {
        assertEquals(expected, getToday(date).get("done").asBoolean(), "get_today on " + date);
        assertEquals(expected, programToday(date).get("done").asBoolean(), "/api/program/today on " + date);
    }

    private JsonNode getToday(LocalDate today) {
        Clock clock = Clock.fixed(ZonedDateTime.of(today.atTime(12, 0), BOSTON).toInstant(), BOSTON);
        ReadTools tools = new ReadTools(programService, workoutService, climbSessionService, noteService,
                summaryService, history, currentTraining, new ToolResults(jsonMapper), jsonMapper, clock);
        CallToolResult result = tools.getToday();
        String text = ((TextContent) result.content().get(0)).text();
        assertFalse(result.isError(), text);
        return jsonMapper.readTree(text);
    }

    private JsonNode programToday(LocalDate date) throws Exception {
        return jsonMapper.readTree(mockMvc.perform(get("/api/program/today").param("date", date.toString())
                        .header("Authorization", token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private String token() {
        return "Bearer " + tokenService.generateToken("test-user");
    }

    private static String t(String table) {
        return SCHEMA + "." + table;
    }

    private long programDay(int dayOfWeek, String sessionType, String name) {
        return jdbc.queryForObject("INSERT INTO " + t("program_days") + " (day_of_week, session_type, name) "
                + "VALUES (?, ?, ?) RETURNING id", Long.class, dayOfWeek, sessionType, name);
    }

    private void appWorkout(LocalDate date, Long programDayId) {
        jdbc.update("INSERT INTO " + t("workouts") + " (workout_date, program_day_id) VALUES (?, ?)", date,
                programDayId);
    }

    private void importWorkout(LocalDate date, Long programDayId) {
        jdbc.update("INSERT INTO " + t("workouts") + " (workout_date, program_day_id, source, client_id) "
                + "VALUES (?, ?, 'IMPORT', ?)", date, programDayId, UUID.randomUUID());
    }
}
