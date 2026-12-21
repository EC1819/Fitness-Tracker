package com.manny.fitness.service;

import com.manny.fitness.dto.ExerciseSetRequest;
import com.manny.fitness.dto.WorkoutExerciseRequest;
import com.manny.fitness.dto.WorkoutRequest;
import com.manny.fitness.dto.WorkoutResponse;
import com.manny.fitness.dto.WorkoutSetRequest;
import com.manny.fitness.exception.InvalidFieldException;
import com.manny.fitness.model.ExerciseStatus;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.model.WorkoutSource;
import com.manny.fitness.repository.ProgramDayRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The internal import path, WorkoutService.importWorkout, on a real PostgreSQL in its own throwaway schema (see
// WorkoutApiTest). It is idempotent by clientId and gets exactly the same rules as POST /api/workouts: the invalid
// requests below are sent both ways and must give the same field errors. The app.auth values are dummy test-only
// values, not real secrets.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + WorkoutImportTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + WorkoutImportTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + WorkoutImportTest.SCHEMA,
        "app.auth.username=test-user",
        "app.auth.password-hash=not-used-by-this-test",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.auth.token-days=1"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WorkoutImportTest {

    static final String SCHEMA = "workout_import_test";

    private static final UUID CLIENT_ID = UUID.fromString("0b8a3c52-58f4-4f0e-9a43-6a1c9d2e7f01");

    @Autowired
    private WorkoutService service;

    @Autowired
    private ProgramDayRepository programDayRepository;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    private long mondayId;

    private long slotId;

    @BeforeAll
    void buildMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @BeforeEach
    void startWithOnePlannedLift() {
        jdbc.execute("TRUNCATE " + SCHEMA + ".workouts, " + SCHEMA + ".program_days CASCADE");
        ProgramDay monday = new ProgramDay(1, SessionType.LIFT, "Legs", null, null);
        monday.addExercise(new PlannedExercise(1, "Squat", 3, 5, 8, 1, 2, new BigDecimal("185")));
        ProgramDay saved = programDayRepository.save(monday);
        mondayId = saved.getId();
        slotId = saved.getExercises().get(0).getId();
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    private static WorkoutRequest request(UUID clientId, String notes) {
        return new WorkoutRequest(clientId, LocalDate.of(2026, 11, 2), null, null, null, notes,
                List.of(new ExerciseSetRequest("Squat", 1, 5, new BigDecimal("185"))), null);
    }

    private int savedWorkouts() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + SCHEMA + ".workouts", Integer.class);
    }

    @Test
    void anImportIsSavedAsImportWithItsClientId() throws Exception {
        WorkoutService.SavedWorkout saved = service.importWorkout(request(CLIENT_ID, "From my old log"));

        assertTrue(saved.created());
        assertEquals(WorkoutSource.IMPORT, saved.workout().getSource());
        assertEquals(WorkoutSource.IMPORT, WorkoutResponse.from(saved.workout()).source());
        Map<String, Object> row = jdbc.queryForMap("SELECT source, client_id, notes FROM " + SCHEMA + ".workouts");
        assertEquals("IMPORT", row.get("source"));
        assertEquals(CLIENT_ID, row.get("client_id"));
        assertEquals("From my old log", row.get("notes"));
        mockMvc.perform(get("/api/workouts").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].source").value("IMPORT"));
    }

    // The second call finds the first workout by its clientId and returns it, even with a different body.
    @Test
    void theSameClientIdTwiceGivesOneWorkout() {
        WorkoutService.SavedWorkout first = service.importWorkout(request(CLIENT_ID, "First"));
        WorkoutService.SavedWorkout second = service.importWorkout(request(CLIENT_ID, "Second"));

        assertTrue(first.created());
        assertFalse(second.created());
        assertEquals(first.workout().getId(), second.workout().getId());
        assertEquals("First", second.workout().getNotes());
        assertEquals(WorkoutSource.IMPORT, second.workout().getSource());
        assertEquals(1, savedWorkouts());
    }

    @Test
    void anImportWithoutAClientIdIsRefusedAndNothingIsSaved() {
        InvalidFieldException ex = assertThrows(InvalidFieldException.class,
                () -> service.importWorkout(request(null, "No id")));

        assertEquals("clientId", ex.getField());
        assertEquals("must not be null", ex.getMessage());
        assertEquals(0, savedWorkouts());
    }

    // Each body breaks one rule. SLOT is replaced with the id of a real planned exercise, which belongs to a planned
    // day the workout isn't linked to.
    static Stream<Arguments> invalidBodies() {
        String set = "{\"exerciseName\": \"Squat\", \"setNumber\": 1, \"reps\": 5, \"weightLbs\": 185}";
        String exerciseSet = "{\"setNumber\": 1, \"reps\": 5, \"weightLbs\": 185}";
        return Stream.of(
                Arguments.of("no workoutDate", "\"sets\": [" + set + "]"),
                Arguments.of("sets and exercises together", "\"workoutDate\": \"2026-11-02\", \"sets\": [" + set
                        + "], \"exercises\": [{\"position\": 1, \"exerciseName\": \"Squat\", \"status\": \"DONE\", "
                        + "\"sets\": [" + exerciseSet + "]}]"),
                Arguments.of("no sets at all", "\"workoutDate\": \"2026-11-02\", \"sets\": []"),
                Arguments.of("only a skipped exercise", "\"workoutDate\": \"2026-11-02\", \"exercises\": "
                        + "[{\"position\": 1, \"exerciseName\": \"Squat\", \"status\": \"SKIPPED\"}]"),
                Arguments.of("finished before it started", "\"workoutDate\": \"2026-11-02\", "
                        + "\"startedAt\": \"2026-11-02T18:00:00Z\", \"finishedAt\": \"2026-11-02T17:00:00Z\", "
                        + "\"sets\": [" + set + "]"),
                Arguments.of("two exercises in one position", "\"workoutDate\": \"2026-11-02\", \"exercises\": ["
                        + "{\"position\": 1, \"exerciseName\": \"Squat\", \"status\": \"DONE\", \"sets\": ["
                        + exerciseSet + "]}, {\"position\": 1, \"exerciseName\": \"Lunge\", \"status\": \"DONE\", "
                        + "\"sets\": [" + exerciseSet + "]}]"),
                Arguments.of("zero reps", "\"workoutDate\": \"2026-11-02\", \"sets\": [{\"exerciseName\": "
                        + "\"Squat\", \"setNumber\": 1, \"reps\": 0, \"weightLbs\": 185}]"),
                Arguments.of("blank exercise name", "\"workoutDate\": \"2026-11-02\", \"exercises\": "
                        + "[{\"position\": 1, \"exerciseName\": \" \", \"status\": \"DONE\", \"sets\": ["
                        + exerciseSet + "]}]"),
                Arguments.of("a planned day that doesn't exist", "\"workoutDate\": \"2026-11-02\", "
                        + "\"programDayId\": 999999, \"sets\": [" + set + "]"),
                Arguments.of("a slot from no planned day", "\"workoutDate\": \"2026-11-02\", \"exercises\": "
                        + "[{\"position\": 1, \"exerciseName\": \"Squat\", \"status\": \"DONE\", "
                        + "\"plannedExerciseId\": SLOT, \"sets\": [" + exerciseSet + "]}]"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidBodies")
    void anImportGetsTheSameFieldErrorsAsAnAppSave(String rule, String fields) throws Exception {
        String body = "{\"clientId\": \"" + CLIENT_ID + "\", " + fields.replace("SLOT", String.valueOf(slotId)) + "}";

        MvcResult posted = mockMvc.perform(post("/api/workouts").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andReturn();
        Map<String, String> appErrors = new TreeMap<>(jsonMapper.readValue(posted.getResponse().getContentAsString(),
                new TypeReference<Map<String, String>>() {
                }));

        WorkoutRequest request = jsonMapper.readValue(body, WorkoutRequest.class);
        Map<String, String> importErrors = importErrors(request);

        assertFalse(appErrors.isEmpty(), rule);
        assertEquals(appErrors, importErrors, rule);
        assertEquals(0, savedWorkouts(), rule);
    }

    // The import's errors in the same shape as the API's: {"field": "message"}.
    private Map<String, String> importErrors(WorkoutRequest request) {
        Map<String, String> errors = new TreeMap<>();
        try {
            service.importWorkout(request);
            fail("the import should have been refused");
        } catch (ConstraintViolationException ex) {
            for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
                errors.put(violation.getPropertyPath().toString(), violation.getMessage());
            }
        } catch (InvalidFieldException ex) {
            errors.put(ex.getField(), ex.getMessage());
        }
        return errors;
    }

    // The planned day exists, so a correct body with it is saved: the cases above fail for their own reason.
    @Test
    void aValidImportLinkedToThePlanIsSaved() {
        WorkoutRequest linked = new WorkoutRequest(CLIENT_ID, LocalDate.of(2026, 11, 2), mondayId, null, null, null,
                List.of(new ExerciseSetRequest("Squat", 1, 5, new BigDecimal("185"))), null);

        WorkoutService.SavedWorkout saved = service.importWorkout(linked);

        assertEquals(mondayId, saved.workout().getProgramDay().getId());
        assertEquals(WorkoutSource.IMPORT, saved.workout().getSource());
    }

    private static WorkoutRequest twoExercises(UUID clientId) {
        return new WorkoutRequest(clientId, LocalDate.of(2026, 11, 2), null, null, null, null, null, List.of(
                new WorkoutExerciseRequest(1, "Back squat", null, ExerciseStatus.DONE, null, null, null,
                        List.of(new WorkoutSetRequest(1, 5, new BigDecimal("185"), null))),
                new WorkoutExerciseRequest(2, "Leg press", null, ExerciseStatus.DONE, null, null, null,
                        List.of(new WorkoutSetRequest(1, 10, new BigDecimal("270"), null)))));
    }

    // The planned name of imported history is saved as text on its exercise, with no planned slot.
    @Test
    void anImportKeepsAPlannedNameAsTextWithoutASlot() {
        service.importWorkout(twoExercises(CLIENT_ID), Map.of(1, "Paused squat"));

        assertEquals(List.of("1 Paused squat null", "2 null null"), jdbc.queryForList("SELECT position || ' ' "
                + "|| COALESCE(planned_exercise_name, 'null') || ' ' || COALESCE(planned_exercise_id::text, 'null') "
                + "FROM " + SCHEMA + ".workout_exercises ORDER BY position", String.class));
    }

    static Stream<Arguments> invalidPlannedNames() {
        return Stream.of(
                Arguments.of(Map.of(3, "Paused squat"), "plannedExerciseName", "position 3 has no exercise"),
                Arguments.of(Map.of(2, " "), "exercises[1].plannedExerciseName", "must not be blank"),
                Arguments.of(Map.of(1, "x".repeat(101)), "exercises[0].plannedExerciseName",
                        "size must be between 0 and 100"));
    }

    @ParameterizedTest(name = "{2}")
    @MethodSource("invalidPlannedNames")
    void aWrongPlannedNameIsRefusedAndNothingIsSaved(Map<Integer, String> names, String field, String message) {
        InvalidFieldException ex = assertThrows(InvalidFieldException.class,
                () -> service.importWorkout(twoExercises(CLIENT_ID), names));

        assertEquals(field, ex.getField());
        assertEquals(message, ex.getMessage());
        assertEquals(0, savedWorkouts());
    }

    private String bearer() {
        return "Bearer " + tokenService.generateToken("test-user");
    }
}
