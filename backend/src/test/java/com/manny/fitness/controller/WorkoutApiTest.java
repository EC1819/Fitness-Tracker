package com.manny.fitness.controller;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The whole stack for saving a workout, with a real PostgreSQL in its own throwaway schema (see ClimbingApiTest). Its main
// job is to show that a linked workout makes the weekly report count the planned lift as done.
// The app.auth values are dummy test-only values, not real secrets.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + WorkoutApiTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + WorkoutApiTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + WorkoutApiTest.SCHEMA,
        "app.auth.username=test-user",
        "app.auth.password-hash=not-used-by-this-test",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.auth.token-days=1",
        // The workouts here are dated 2001, long before the real plan start date, and the weekly report only counts
        // lifting from that date on. An earlier start keeps these tests about linking a workout to the plan.
        "app.plan-start-date=2001-01-01"
})
// Spring keeps the context of every test class open until the end of the run, each with 10 database connections. One more
// would go over PostgreSQL's default limit of 100, so this class closes its own when it is done.
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WorkoutApiTest {

    static final String SCHEMA = "workout_api_test";

    private static final String MONDAY = "2001-03-05";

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

    private MockMvc mockMvc;

    private Long mondayId;

    @BeforeAll
    void buildMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @BeforeEach
    void startWithOnePlannedLift() {
        jdbc.execute("TRUNCATE " + SCHEMA + ".workouts, " + SCHEMA + ".program_days CASCADE");
        mondayId = programDayRepository.save(new ProgramDay(1, SessionType.LIFT, "Legs", null, null)).getId();
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    private ResultActions postWorkout(String programDayField) throws Exception {
        String body = """
                {"workoutDate": "%s", %s
                 "sets": [{"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185, "repsLeft": 2},
                          {"exerciseName": "Squat", "setNumber": 2, "reps": 7, "weightLbs": 185}]}"""
                .formatted(MONDAY, programDayField);
        return mockMvc.perform(post("/api/workouts").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions getJson(String url) throws Exception {
        return mockMvc.perform(get(url).header("Authorization", bearer())).andExpect(status().isOk());
    }

    private String bearer() {
        return "Bearer " + tokenService.generateToken("test-user");
    }

    private int savedWorkouts() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + SCHEMA + ".workouts", Integer.class);
    }

    @Test
    void aLinkedWorkoutIsSavedAndMakesThePlannedLiftDone() throws Exception {
        getJson("/api/check-ins/weekly?weekStart=" + MONDAY).andExpect(jsonPath("$.lifts[0].status").value("missed"));

        postWorkout("\"programDayId\": " + mondayId + ",")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.programDayId").value(mondayId));

        getJson("/api/workouts")
                .andExpect(jsonPath("$[0].programDayId").value(mondayId))
                .andExpect(jsonPath("$[0].sets[0].repsLeft").value(2))
                .andExpect(jsonPath("$[0].sets[1].repsLeft").isEmpty());
        getJson("/api/check-ins/weekly?weekStart=" + MONDAY)
                .andExpect(jsonPath("$.lifts.length()").value(1))
                .andExpect(jsonPath("$.lifts[0].status").value("done"))
                .andExpect(jsonPath("$.lifts[0].workoutDate").value(MONDAY))
                .andExpect(jsonPath("$.sets.doneSets").value(2));
    }

    @Test
    void aWorkoutWithoutAProgramDayIsSavedAndTheLiftStaysMissed() throws Exception {
        postWorkout("").andExpect(status().isCreated()).andExpect(jsonPath("$.programDayId").isEmpty());

        assertEquals(1, savedWorkouts());
        getJson("/api/check-ins/weekly?weekStart=" + MONDAY).andExpect(jsonPath("$.lifts[0].status").value("missed"));
    }

    @Test
    void aProgramDayThatDoesNotExistIs400AndNothingIsSaved() throws Exception {
        postWorkout("\"programDayId\": " + (mondayId + 1000) + ",")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.programDayId").value("does not exist"));

        assertEquals(0, savedWorkouts());
    }

    // ---------- source ----------

    private String savedSource() {
        return jdbc.queryForObject("SELECT source FROM " + SCHEMA + ".workouts", String.class);
    }

    @Test
    void aWorkoutPostedWithoutASourceIsApp() throws Exception {
        postWorkout("").andExpect(status().isCreated()).andExpect(jsonPath("$.source").value("APP"));

        assertEquals("APP", savedSource());
        getJson("/api/workouts").andExpect(jsonPath("$[0].source").value("APP"));
    }

    // WorkoutRequest has no source field, and unknown JSON fields are skipped, so the app can't save IMPORT.
    @Test
    void aSourceInTheJsonIsIgnoredAndTheWorkoutIsSavedAsApp() throws Exception {
        postWorkout("\"source\": \"IMPORT\", \"clientId\": \"4a6f1d1e-6d3b-4c39-9a51-2b0c3f8e7d10\",")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("APP"));

        assertEquals("APP", savedSource());
        getJson("/api/workouts").andExpect(jsonPath("$[0].source").value("APP"));
    }

    @Test
    void theWeeklyReportSaysWhenThePlanStarts() throws Exception {
        getJson("/api/check-ins/weekly?weekStart=" + MONDAY).andExpect(jsonPath("$.planStartDate").value("2001-01-01"));
    }
}
