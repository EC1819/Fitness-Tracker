package com.manny.fitness.controller;

import com.manny.fitness.dto.WorkoutExerciseRequest;
import com.manny.fitness.dto.WorkoutRequest;
import com.manny.fitness.dto.WorkoutSetRequest;
import com.manny.fitness.model.ExerciseStatus;
import com.manny.fitness.service.TokenService;
import com.manny.fitness.service.WorkoutService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// ?scope=current|all-time on the three history endpoints, through the whole stack (security, controllers, services) on
// a real PostgreSQL in its own throwaway schema. The plan starts on 2027-01-11. The data mixes every kind of workout:
//
//   2026-10-01  IMPORT          Bench 200 × 5, Old Lift 50 × 10 (note)
//   2027-01-05  APP, pre-start  Bench 150 × 5, Row 80 × 10 (note)
//   2027-01-12  APP, current    Bench 100 × 5 (note)
//   2027-01-20  IMPORT          Bench 90 × 5 (note), dated after the start on purpose: source alone must exclude it
//
// The data is saved once, through WorkoutService (createWorkout for APP, importWorkout for IMPORT), as the app and the
// import runner save it. The app.auth values are dummy test-only values, as in ClimbingApiTest.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + ScopeApiTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + ScopeApiTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + ScopeApiTest.SCHEMA,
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
class ScopeApiTest {

    static final String SCHEMA = "scope_api_test";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private WorkoutService workoutService;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    private long oldImport;
    private long preStart;
    private long current;
    private long lateImport;

    @BeforeAll
    void buildMockMvcAndSaveTheData() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
        jdbc.execute("TRUNCATE " + SCHEMA + ".workouts CASCADE");

        oldImport = workoutService.importWorkout(request(UUID.randomUUID(), LocalDate.of(2026, 10, 1),
                exercise(1, "Bench", null, "200.00", 5),
                exercise(2, "Old Lift", "Imported note", "50.00", 10))).workout().getId();
        preStart = workoutService.createWorkout(request(null, LocalDate.of(2027, 1, 5),
                exercise(1, "Bench", null, "150.00", 5),
                exercise(2, "Row", "Pre-start note", "80.00", 10))).workout().getId();
        current = workoutService.createWorkout(request(null, LocalDate.of(2027, 1, 12),
                exercise(1, "Bench", "Current note", "100.00", 5))).workout().getId();
        lateImport = workoutService.importWorkout(request(UUID.randomUUID(), LocalDate.of(2027, 1, 20),
                exercise(1, "Bench", "Late import note", "90.00", 5))).workout().getId();
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    // ---------- best sets ----------

    @Test
    void bestSetsCurrentOnlySeesCurrentTraining() throws Exception {
        call("/api/exercises/best-sets", "current")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].exerciseName").value("Bench"))
                .andExpect(jsonPath("$[0].weightLbs").value(100.0))
                .andExpect(jsonPath("$[0].workoutDate").value("2027-01-12"))
                .andExpect(jsonPath("$[0].source").value("APP"));
    }

    @Test
    void bestSetsAllTimeSeesEveryWorkoutWithItsSource() throws Exception {
        call("/api/exercises/best-sets", "all-time")
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].exerciseName").value("Bench"))
                .andExpect(jsonPath("$[0].weightLbs").value(200.0))
                .andExpect(jsonPath("$[0].workoutDate").value("2026-10-01"))
                .andExpect(jsonPath("$[0].source").value("IMPORT"))
                .andExpect(jsonPath("$[1].exerciseName").value("Old Lift"))
                .andExpect(jsonPath("$[1].source").value("IMPORT"))
                .andExpect(jsonPath("$[2].exerciseName").value("Row"))
                .andExpect(jsonPath("$[2].workoutDate").value("2027-01-05"))
                .andExpect(jsonPath("$[2].source").value("APP"));
    }

    @Test
    void bestSetsWithoutAScopeIsAllTime() throws Exception {
        assertSameAnswer("/api/exercises/best-sets");
    }

    // ---------- last notes ----------

    @Test
    void lastNotesCurrentOnlySeesCurrentTraining() throws Exception {
        call("/api/exercises/last-notes", "current")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].exerciseName").value("Bench"))
                .andExpect(jsonPath("$[0].workoutDate").value("2027-01-12"))
                .andExpect(jsonPath("$[0].note").value("Current note"));
    }

    // The newest Bench note is the late import, which all-time shows and current never does.
    @Test
    void lastNotesAllTimeSeesEveryWorkout() throws Exception {
        call("/api/exercises/last-notes", "all-time")
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].exerciseName").value("Bench"))
                .andExpect(jsonPath("$[0].workoutDate").value("2027-01-20"))
                .andExpect(jsonPath("$[0].note").value("Late import note"))
                .andExpect(jsonPath("$[1].exerciseName").value("Old Lift"))
                .andExpect(jsonPath("$[1].note").value("Imported note"))
                .andExpect(jsonPath("$[2].exerciseName").value("Row"))
                .andExpect(jsonPath("$[2].note").value("Pre-start note"));
    }

    @Test
    void lastNotesWithoutAScopeIsAllTime() throws Exception {
        assertSameAnswer("/api/exercises/last-notes");
    }

    // ---------- workouts ----------

    @Test
    void workoutsCurrentOnlyListsCurrentTraining() throws Exception {
        call("/api/workouts", "current")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(current))
                .andExpect(jsonPath("$[0].source").value("APP"));
    }

    @Test
    void workoutsAllTimeListsEveryWorkoutNewestFirstWithItsSource() throws Exception {
        call("/api/workouts", "all-time")
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].id").value(lateImport))
                .andExpect(jsonPath("$[0].source").value("IMPORT"))
                .andExpect(jsonPath("$[1].id").value(current))
                .andExpect(jsonPath("$[1].source").value("APP"))
                .andExpect(jsonPath("$[2].id").value(preStart))
                .andExpect(jsonPath("$[2].source").value("APP"))
                .andExpect(jsonPath("$[3].id").value(oldImport))
                .andExpect(jsonPath("$[3].source").value("IMPORT"));
    }

    @Test
    void workoutsWithoutAScopeIsAllTime() throws Exception {
        assertSameAnswer("/api/workouts");
    }

    // ---------- an unknown scope ----------

    @Test
    void anUnknownScopeIs400OnEveryEndpoint() throws Exception {
        for (String path : List.of("/api/exercises/best-sets", "/api/exercises/last-notes", "/api/workouts")) {
            for (String scope : List.of("everything", "CURRENT", "")) {
                mockMvc.perform(get(path).param("scope", scope).header("Authorization", token()))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.scope").value("must be current or all-time"));
            }
        }
    }

    // ---------- helpers ----------

    private ResultActions call(String path, String scope) throws Exception {
        return mockMvc.perform(get(path).param("scope", scope).header("Authorization", token()))
                .andExpect(status().isOk());
    }

    private void assertSameAnswer(String path) throws Exception {
        String withoutScope = mockMvc.perform(get(path).header("Authorization", token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String allTime = call(path, "all-time").andReturn().getResponse().getContentAsString();
        assertEquals(allTime, withoutScope);
    }

    private String token() {
        return "Bearer " + tokenService.generateToken("test-user");
    }

    private static WorkoutRequest request(UUID clientId, LocalDate date, WorkoutExerciseRequest... exercises) {
        return new WorkoutRequest(clientId, date, null, null, null,
                clientId == null ? null : "From training log: made-up test workout", null, List.of(exercises));
    }

    private static WorkoutExerciseRequest exercise(int position, String name, String note, String weight, int reps) {
        return new WorkoutExerciseRequest(position, name, null, ExerciseStatus.DONE, null, note, List.of(),
                List.of(new WorkoutSetRequest(1, reps, new BigDecimal(weight), null)));
    }
}
