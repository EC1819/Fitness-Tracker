package com.manny.fitness.controller;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The whole stack for the climbing endpoints: the real security filter chain, controllers, services and a real
// PostgreSQL (in its own throwaway schema, so your data is never touched). Unlike the controller tests, nothing is
// mocked, so this is where "every route needs a token" is proved.
// The app.auth values are dummy test-only values (not real secrets), so the test does not need your login settings.
// The jwt-secret is the Base64 of 32 characters, the minimum size for an HS256 key.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + ClimbingApiTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + ClimbingApiTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + ClimbingApiTest.SCHEMA,
        "app.auth.username=test-user",
        "app.auth.password-hash=not-used-by-this-test",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.auth.token-days=1"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ClimbingApiTest {

    static final String SCHEMA = "climbing_api_test";

    private static final String SESSION_BODY = """
            {"sessionDate": "2001-03-04", "gym": "BROOKLINE", "durationMinutes": 90, "notes": "Felt good",
             "climbs": [{"grade": 2, "attempts": 1, "sent": true},
                        {"grade": -1, "attempts": 3, "sent": false},
                        {"grade": 5, "attempts": 4, "sent": true}]}""";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    // Adding the security filter chain makes MockMvc behave like the real server: no token means 401.
    @BeforeAll
    void buildMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @BeforeEach
    void emptyTheTestSchema() {
        jdbc.execute("TRUNCATE " + t("climb_sessions") + ", " + t("workouts") + " CASCADE");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    // ---------- the token ----------

    @Test
    void everyClimbingRouteNeedsAToken() throws Exception {
        MockHttpServletRequestBuilder[] requests = {
                post("/api/climb-sessions").contentType(MediaType.APPLICATION_JSON).content(SESSION_BODY),
                get("/api/climb-sessions").param("from", "2001-03-01").param("to", "2001-03-31"),
                delete("/api/climb-sessions/1"),
                get("/api/climbs/pyramid"),
                get("/api/climbs/progress"),
                get("/api/exercises/best-sets")
        };

        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error").value("Unauthorized"));
        }
        assertEquals(0, count("climb_sessions"), "the POST without a token must not save anything");
    }

    @Test
    void aTokenThatIsNotValidIsRejected() throws Exception {
        mockMvc.perform(get("/api/climbs/pyramid").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    // ---------- log, read, delete ----------

    @Test
    void aSessionCanBeLoggedReadReportedAndDeleted() throws Exception {
        // POST: 201 with the saved session and the ids the database made
        MvcResult created = mockMvc.perform(post("/api/climb-sessions")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SESSION_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.sessionDate").value("2001-03-04"))
                .andExpect(jsonPath("$.gym").value("BROOKLINE"))
                .andExpect(jsonPath("$.climbs.length()").value(3))
                .andExpect(jsonPath("$.climbs[0].id").isNumber())
                .andReturn();
        long id = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();
        assertEquals(1, count("climb_sessions"));
        assertEquals(3, count("climbs"));

        // GET list: the session is there with its climbs, in the order they were logged
        mockMvc.perform(get("/api/climb-sessions").header("Authorization", bearer())
                        .param("from", "2001-03-01").param("to", "2001-03-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].climbs.length()").value(3))
                .andExpect(jsonPath("$[0].climbs[0].grade").value(2))
                .andExpect(jsonPath("$[0].climbs[1].grade").value(-1))
                .andExpect(jsonPath("$[0].climbs[2].grade").value(5));

        // The reports see it: two sends (V2, V5), the unsent VB is not counted, the hardest send is 5
        mockMvc.perform(get("/api/climbs/pyramid").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].climbingGrade").value("V2"))
                .andExpect(jsonPath("$[0].totalSends").value(1))
                .andExpect(jsonPath("$[1].climbingGrade").value("V5"));
        mockMvc.perform(get("/api/climbs/progress").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sessionDate").value("2001-03-04"))
                .andExpect(jsonPath("$[0].hardestSend").value(5))
                .andExpect(jsonPath("$[0].bestSoFar").value(5));

        // DELETE: 204, the climbs go with it, and a second DELETE is 404
        mockMvc.perform(delete("/api/climb-sessions/" + id).header("Authorization", bearer()))
                .andExpect(status().isNoContent());
        assertEquals(0, count("climb_sessions"));
        assertEquals(0, count("climbs"));
        mockMvc.perform(delete("/api/climb-sessions/" + id).header("Authorization", bearer()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/climb-sessions").header("Authorization", bearer())
                        .param("from", "2001-03-01").param("to", "2001-03-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aSessionWithNoClimbsIsLoggedAndListedWithAnEmptyClimbList() throws Exception {
        mockMvc.perform(post("/api/climb-sessions").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionDate\": \"2001-03-04\", \"gym\": \"SOUTH_BOSTON\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.climbs.length()").value(0));

        mockMvc.perform(get("/api/climb-sessions").header("Authorization", bearer())
                        .param("from", "2001-03-04").param("to", "2001-03-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].gym").value("SOUTH_BOSTON"))
                .andExpect(jsonPath("$[0].climbs.length()").value(0));
    }

    @Test
    void aBrokenRequestIs400AndNothingIsSaved() throws Exception {
        String[] badBodies = {
                "{\"gym\": \"BROOKLINE\"}",                                                          // no date
                "{\"sessionDate\": \"2001-03-04\"}",                                                 // no gym
                "{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\", \"durationMinutes\": 0}",
                "{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\", \"climbs\": [{\"grade\": 18, \"attempts\": 1}]}",
                "{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\", \"climbs\": [{\"grade\": -2, \"attempts\": 1}]}",
                "{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\", \"climbs\": [{\"grade\": 3, \"attempts\": 0}]}"
        };

        for (String body : badBodies) {
            mockMvc.perform(post("/api/climb-sessions").header("Authorization", bearer())
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(0, count("climb_sessions"));
        assertEquals(0, count("climbs"));
    }

    @Test
    void theKnownGapsInDesignV2SectionSixPointFiveAreReallyHowItBehaves() throws Exception {
        // Documented gaps, checked with Spring Boot's real JSON settings: a decimal grade is cut off, and a
        // misspelled field is ignored (so "sentt" leaves sent as false).
        mockMvc.perform(post("/api/climb-sessions").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\", "
                                + "\"climbs\": [{\"grade\": 2.5, \"attempts\": 1, \"sentt\": true}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.climbs[0].grade").value(2))
                .andExpect(jsonPath("$.climbs[0].sent").value(false));
    }

    @Test
    void aBadDateRangeIs400() throws Exception {
        mockMvc.perform(get("/api/climb-sessions").header("Authorization", bearer())
                        .param("from", "2001-03-05").param("to", "2001-03-04"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/climb-sessions").header("Authorization", bearer())
                        .param("from", "2001-03-05"))
                .andExpect(status().isBadRequest());
    }

    // ---------- best sets ----------

    @Test
    void bestSetsReportsTheHeaviestSetOfEachLoggedExercise() throws Exception {
        long workout = jdbc.queryForObject("INSERT INTO " + t("workouts") + " (workout_date) VALUES ('2001-03-04') "
                + "RETURNING id", Long.class);
        jdbc.update("INSERT INTO " + t("exercise_sets") + " (workout_id, exercise_name, set_number, reps, weight_lbs) "
                + "VALUES (?, 'Squat', 1, 5, 225), (?, 'Squat', 2, 8, 185), (?, 'Bench', 1, 3, 155.5)",
                workout, workout, workout);

        mockMvc.perform(get("/api/exercises/best-sets").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].exerciseName").value("Bench"))
                .andExpect(jsonPath("$[0].weightLbs").value(155.5))
                .andExpect(jsonPath("$[0].reps").value(3))
                .andExpect(jsonPath("$[0].workoutDate").value("2001-03-04"))
                .andExpect(jsonPath("$[1].exerciseName").value("Squat"))
                .andExpect(jsonPath("$[1].weightLbs").value(225.0))
                .andExpect(jsonPath("$[1].reps").value(5));
    }

    // ---------- helpers ----------

    private String bearer() {
        return "Bearer " + tokenService.generateToken("test-user");
    }

    private static String t(String table) {
        return SCHEMA + "." + table;
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + t(table), Integer.class);
    }
}
