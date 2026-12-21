package com.manny.fitness.mcp;

import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.repository.ProgramDayRepository;
import com.manny.fitness.service.TokenService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The whole stack as Claude uses it: JSON-RPC messages to /mcp, login included, with a real PostgreSQL in its own
// throwaway schema (see WorkoutApiTest). The app.auth values are dummy test-only values, not real secrets.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + McpApiTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + McpApiTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + McpApiTest.SCHEMA,
        "app.auth.username=test-user",
        "app.auth.password-hash=not-used-by-this-test",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.auth.token-days=1",
        // "Today" here is in December 2026, before the real plan start date. An earlier start keeps get_week's
        // done and missed lifts in the answer.
        "app.plan-start-date=2026-11-02"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpApiTest {

    static final String SCHEMA = "mcp_api_test";

    // Replaces the real clock, so "today" is always Thursday 2026-12-17.
    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock thursday() {
            return Clock.fixed(Instant.parse("2026-12-17T17:00:00Z"), ZoneId.of("America/New_York"));
        }
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private ProgramDayRepository programDayRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper jsonMapper;

    private MockMvc mockMvc;

    @BeforeAll
    void buildMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @BeforeEach
    void startWithThursdayPlanned() {
        jdbc.execute("TRUNCATE workouts, program_days, plan_changes, weekly_checkins, climb_sessions, "
                + "exercise_pinned_notes CASCADE");
        ProgramDay thursday = new ProgramDay(4, SessionType.LIFT, "Pull", "Marino", null);
        thursday.addExercise(new PlannedExercise(1, "Chest-supported row", 3, 8, 12, 1, 2, new BigDecimal("120"),
                List.of("Cable row")));
        thursday.addExercise(new PlannedExercise(2, "Curl", 3, 8, 12, 1, 2, new BigDecimal("30")));
        programDayRepository.save(thursday);
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    // ---------- helpers ----------

    private static MockHttpServletRequestBuilder message(String json) {
        return post("/mcp").contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM).content(json);
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + tokenService.generateToken("test-user")));
    }

    // The "result" part of the answer: {content: [{text}], isError}
    private JsonNode call(String tool, Map<String, Object> arguments) throws Exception {
        String body = jsonMapper.writeValueAsString(Map.of("jsonrpc", "2.0", "id", 1, "method", "tools/call",
                "params", Map.of("name", tool, "arguments", arguments)));
        String answer = send(message(body)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return jsonMapper.readTree(answer).get("result");
    }

    private JsonNode callOk(String tool, Map<String, Object> arguments) throws Exception {
        JsonNode result = call(tool, arguments);
        String text = result.get("content").get(0).get("text").asString();
        assertFalse(result.path("isError").asBoolean(false), text);
        return jsonMapper.readTree(text);
    }

    private String callError(String tool, Map<String, Object> arguments) throws Exception {
        JsonNode result = call(tool, arguments);
        assertTrue(result.path("isError").asBoolean(false), result.toString());
        return result.get("content").get(0).get("text").asString();
    }

    private void logThursdaysWorkout() throws Exception {
        Long dayId = jdbc.queryForObject("SELECT id FROM program_days", Long.class);
        Long rowId = jdbc.queryForObject("SELECT id FROM planned_exercises WHERE position = 1", Long.class);
        send(post("/api/workouts").contentType(MediaType.APPLICATION_JSON).content("""
                {"workoutDate": "2026-12-17", "programDayId": %d, "notes": "Busy gym", "exercises": [
                  {"position": 1, "exerciseName": "Cable row", "plannedExerciseId": %d, "status": "DONE",
                   "changeReason": "EQUIPMENT_BUSY", "sets": [{"setNumber": 1, "reps": 10, "weightLbs": 110.5, "repsLeft": 2}]},
                  {"position": 2, "exerciseName": "Curl", "status": "DONE", "note": "sore", "tags": ["pain:wrist"],
                   "sets": [{"setNumber": 1, "reps": 8, "weightLbs": 30}]}]}""".formatted(dayId, rowId)))
                .andExpect(status().isCreated());
    }

    // Everything in the plan tables, so a test can check that nothing at all changed.
    private List<Map<String, Object>> planRows() {
        List<Map<String, Object>> rows = new ArrayList<>(jdbc.queryForList("SELECT * FROM program_days ORDER BY id"));
        rows.addAll(jdbc.queryForList("SELECT id, program_day_id, position, exercise_name, sets, rep_min, rep_max, rir_min, "
                + "rir_max, start_weight_lbs, alternatives::text FROM planned_exercises ORDER BY id"));
        return rows;
    }

    // Thursday's plan from get_program, with one field of one exercise changed.
    private Map<String, Object> proposal(int exerciseIndex, String field, Object value) throws Exception {
        JsonNode plan = callOk("get_program", Map.of()).get("days").get(0).get("plan");
        Map<String, Object> copy = jsonMapper.convertValue(plan, Map.class);
        ((Map<String, Object>) ((List<?>) copy.get("exercises")).get(exerciseIndex)).put(field, value);
        return Map.of("dayOfWeek", 4, "plan", copy, "reason", "Hit 12 reps twice");
    }

    // ---------- login ----------

    @Test
    void withoutATokenOrWithABadOneItIs401() throws Exception {
        String list = "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\"}";

        mockMvc.perform(message(list)).andExpect(status().isUnauthorized());
        mockMvc.perform(message(list).header("Authorization", "Bearer not.a.token")).andExpect(status().isUnauthorized());
        send(message(list)).andExpect(status().isOk());
    }

    // ---------- what Claude sees when it connects ----------

    @Test
    void connectingSendsTheNameAndTheRules() throws Exception {
        send(message("""
                {"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"protocolVersion": "2025-06-18",
                 "capabilities": {}, "clientInfo": {"name": "test", "version": "1"}}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.serverInfo.name").value("fitness-tracker"))
                .andExpect(jsonPath("$.result.instructions", containsString("proposals only")))
                .andExpect(jsonPath("$.result.instructions", containsString("Never raise the load")));
    }

    @Test
    void thereAreSixToolsAndOnlyTheFourGetToolsAreReadOnly() throws Exception {
        send(message("{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\"}"))
                .andExpect(jsonPath("$.result.tools[?(@.annotations.readOnlyHint == true)].name",
                        containsInAnyOrder("get_today", "get_week", "get_recent_logs", "get_program")))
                .andExpect(jsonPath("$.result.tools[?(@.annotations.readOnlyHint == false)].name",
                        containsInAnyOrder("propose_program_day", "save_weekly_checkin")));
    }

    // ---------- read tools ----------

    @Test
    void todayIsDoneOnceAWorkoutIsLinkedToIt() throws Exception {
        assertFalse(callOk("get_today", Map.of()).get("done").asBoolean());

        logThursdaysWorkout();

        JsonNode today = callOk("get_today", Map.of());
        assertEquals("2026-12-17", today.get("date").asString());
        assertTrue(today.get("done").asBoolean());
        assertEquals("pain:wrist", today.get("exercises").get(1).get("lastTime").get("tags").get(0).asString());
    }

    @Test
    void recentLogsShowSwapsNotesAndSets() throws Exception {
        logThursdaysWorkout();

        JsonNode workout = callOk("get_recent_logs", Map.of("days", 1)).get("workouts").get(0);

        assertEquals("Pull", workout.get("plannedDay").asString());
        assertEquals("Busy gym", workout.get("notes").asString());
        JsonNode row = workout.get("exercises").get(0);
        assertEquals("Chest-supported row → Cable row", row.get("swap").asString());
        assertEquals("EQUIPMENT_BUSY", row.get("reason").asString());
        assertEquals("110.5 lb × 10, 2 left", row.get("sets").get(0).asString());
        JsonNode curl = workout.get("exercises").get(1);
        assertFalse(curl.has("swap"));
        assertEquals("30 lb × 8", curl.get("sets").get(0).asString());
    }

    // A date range with an end date in it, checked on the database: the workout is on the 17th.
    @Test
    void theWeekReportIsForTheMondayThatWasAskedFor() throws Exception {
        logThursdaysWorkout();

        assertEquals("done", callOk("get_week", Map.of()).get("lifts").get(0).get("status").asString());
        assertEquals("missed", callOk("get_week", Map.of("weekStart", "2026-12-07"))
                .get("lifts").get(0).get("status").asString());
    }

    // ---------- propose_program_day ----------

    @Test
    void proposingSavesAProposalAndNeverChangesThePlan() throws Exception {
        List<Map<String, Object>> before = planRows();

        JsonNode result = callOk("propose_program_day", proposal(0, "sets", 4));

        assertEquals("Chest-supported row: sets 3 → 4", result.get("changes").get(0).asString());
        assertEquals(before, planRows());
        Map<String, Object> saved = jdbc.queryForMap("SELECT id, status, proposed_by, change_reason, decided_at FROM plan_changes");
        assertEquals(result.get("proposalId").asLong(), saved.get("id"));
        assertEquals("PROPOSED", saved.get("status"));
        assertEquals("CLAUDE", saved.get("proposed_by"));
        assertEquals("Hit 12 reps twice", saved.get("change_reason"));
        assertNull(saved.get("decided_at"));

        JsonNode pending = callOk("get_program", Map.of()).get("pendingProposals");
        assertEquals(1, pending.size());
        assertEquals("Chest-supported row: sets 3 → 4", pending.get(0).get("changes").get(0).asString());
    }

    // Goes through the whole loop: what Claude proposed is what I get when I approve it in the app.
    @Test
    void aProposalCanBeApprovedInTheApp() throws Exception {
        long id = callOk("propose_program_day", proposal(0, "startWeightLbs", 125)).get("proposalId").asLong();

        send(post("/api/program/proposals/" + id + "/approve")).andExpect(status().isOk())
                .andExpect(jsonPath("$.exercises[0].startWeightLbs").value(125))
                .andExpect(jsonPath("$.exercises[0].alternatives[0]").value("Cable row"));
    }

    @Test
    void raisingAnExerciseWithPainIsRefusedAndNothingIsSaved() throws Exception {
        logThursdaysWorkout();

        assertEquals("Curl: pain was logged on 2026-12-17, so a proposal can't go above 30 lb. Hold or lower the load.",
                callError("propose_program_day", proposal(1, "startWeightLbs", 35)));

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM plan_changes", Integer.class));
    }

    @Test
    void aMissingFieldIsAReadableError() throws Exception {
        String error = callError("propose_program_day", Map.of("dayOfWeek", 4, "reason", "x",
                "plan", Map.of("sessionType", "LIFT", "name", "Pull")));

        assertTrue(error.contains("required property 'exercises' not found"), error);
        assertFalse(error.contains("Exception"), error);
    }

    // ---------- save_weekly_checkin ----------

    @Test
    void aCheckInWithOnlyAWeightKeepsTheOtherFields() throws Exception {
        callOk("save_weekly_checkin", Map.of("weekStart", "2026-12-14", "averageWeightLbs", 179.5,
                "waistInches", 32, "notes", "Slept badly"));

        JsonNode saved = callOk("save_weekly_checkin", Map.of("weekStart", "2026-12-14", "averageWeightLbs", 179.25));

        assertEquals("Slept badly", saved.get("notes").asString());
        Map<String, Object> row = jdbc.queryForMap("SELECT average_weight_lbs, waist_inches, notes FROM weekly_checkins");
        assertEquals(new BigDecimal("179.25"), row.get("average_weight_lbs"));
        assertEquals(new BigDecimal("32.00"), row.get("waist_inches"));
        assertEquals("Slept badly", row.get("notes"));
    }
}
