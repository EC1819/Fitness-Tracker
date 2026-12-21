package com.manny.fitness.controller;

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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Two things only the history import may write: source = IMPORT and a planned exercise name with no planned slot.
// POST /api/workouts must be unable to set either, whatever the JSON says. A real PostgreSQL in its own throwaway
// schema; the app.auth values are dummy test-only values, not real secrets.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + ImportOnlyFieldsApiTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + ImportOnlyFieldsApiTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + ImportOnlyFieldsApiTest.SCHEMA,
        "app.auth.username=test-user",
        "app.auth.password-hash=not-used-by-this-test",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.auth.token-days=1"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ImportOnlyFieldsApiTest {

    static final String SCHEMA = "import_only_fields_api_test";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    @BeforeAll
    void buildMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @BeforeEach
    void startEmpty() {
        jdbc.execute("TRUNCATE " + SCHEMA + ".workouts CASCADE");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    // Every name the import fields could be sent under. Unknown fields are skipped, so the save still succeeds.
    @Test
    void theApiSavesAppWithNoPlannedNameWhateverTheJsonSays() throws Exception {
        String body = """
                {"clientId": "5f0c7a2e-1b3d-4e5f-8a9b-0c1d2e3f4a5b", "workoutDate": "2026-11-02",
                 "source": "IMPORT",
                 "exercises": [{"position": 1, "exerciseName": "Back squat", "status": "DONE",
                                "plannedExerciseName": "Paused squat", "replacesPlanned": "Paused squat",
                                "weightBasis": "TOTAL",
                                "sets": [{"setNumber": 1, "reps": 5, "weightLbs": 185}]}]}""";

        mockMvc.perform(post("/api/workouts").header("Authorization", "Bearer " + tokenService.generateToken("test-user"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("APP"));

        Map<String, Object> row = jdbc.queryForMap("SELECT w.source, we.planned_exercise_name, we.planned_exercise_id "
                + "FROM " + SCHEMA + ".workouts w JOIN " + SCHEMA + ".workout_exercises we ON we.workout_id = w.id");
        assertEquals("APP", row.get("source"));
        assertNull(row.get("planned_exercise_name"));
        assertNull(row.get("planned_exercise_id"));
    }
}
