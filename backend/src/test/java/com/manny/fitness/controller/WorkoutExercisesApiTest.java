package com.manny.fitness.controller;

import com.manny.fitness.service.TokenService;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.repository.ProgramDayRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The whole stack for exercises inside a workout and for pinned and last notes, with a real PostgreSQL in its own
// throwaway schema (see WorkoutApiTest). The app.auth values are dummy test-only values, not real secrets.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + WorkoutExercisesApiTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + WorkoutExercisesApiTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + WorkoutExercisesApiTest.SCHEMA,
        "app.auth.username=test-user",
        "app.auth.password-hash=not-used-by-this-test",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.auth.token-days=1",
        // The workouts here are dated 2001, long before the real plan start date, and the weekly report only counts
        // lifting from that date on. An earlier start keeps this test about saving exercises.
        "app.plan-start-date=2001-01-01"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WorkoutExercisesApiTest {

    static final String SCHEMA = "workout_exercises_api_test";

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
    private Long dayId;
    private Long rowSlotId;
    private Long curlSlotId;

    @BeforeAll
    void buildMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @BeforeEach
    void startWithOnePlannedDay() {
        jdbc.execute("TRUNCATE workouts, program_days, exercise_pinned_notes CASCADE");
        ProgramDay day = new ProgramDay(1, SessionType.LIFT, "Pull", null, null);
        day.addExercise(new PlannedExercise(1, "Chest-supported row", 3, 8, 12, 1, 2, null));
        day.addExercise(new PlannedExercise(2, "Curl", 3, 8, 12, 1, 2, null));
        ProgramDay saved = programDayRepository.save(day);
        dayId = saved.getId();
        rowSlotId = saved.getExercises().get(0).getId();
        curlSlotId = saved.getExercises().get(1).getId();
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    // ---------- helpers ----------

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + tokenService.generateToken("test-user")));
    }

    private ResultActions postWorkout(String body) throws Exception {
        return send(post("/api/workouts").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // One exercise with one set. extra holds more fields, such as "note".
    private static String done(int position, String name, String extra) {
        return """
                {"position": %d, "exerciseName": "%s", "status": "DONE", %s
                 "sets": [{"setNumber": 1, "reps": 8, "weightLbs": 120, "repsLeft": 2}]}""".formatted(position, name, extra);
    }

    private void log(String date, String... exercises) throws Exception {
        postWorkout("{\"workoutDate\": \"" + date + "\", \"exercises\": [" + String.join(",", exercises) + "]}")
                .andExpect(status().isCreated());
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    // ---------- workouts ----------

    @Test
    void anOldFlatRequestStillWorksAndCreatesExercises() throws Exception {
        postWorkout("""
                {"workoutDate": "2001-03-05", "sets": [
                  {"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185},
                  {"exerciseName": "Bench", "setNumber": 1, "reps": 8, "weightLbs": 135},
                  {"exerciseName": "Squat", "setNumber": 2, "reps": 7, "weightLbs": 185}]}""")
                .andExpect(status().isCreated());

        send(get("/api/workouts")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sets[*].exerciseName", contains("Squat", "Bench", "Squat")))
                .andExpect(jsonPath("$[0].exercises[*].exerciseName", contains("Squat", "Bench")))
                .andExpect(jsonPath("$[0].exercises[*].position", contains(1, 2)))
                .andExpect(jsonPath("$[0].exercises[*].status", contains("DONE", "DONE")))
                .andExpect(jsonPath("$[0].exercises[0].sets[*].reps", contains(8, 7)))
                .andExpect(jsonPath("$[0].startedAt").isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM exercise_sets WHERE workout_exercise_id IS NULL",
                Integer.class));
    }

    private String swapAndSkip() {
        return """
                {"workoutDate": "2001-03-05", "programDayId": %d,
                 "startedAt": "2001-03-05T22:15:00Z", "finishedAt": "2001-03-05T23:10:00Z",
                 "exercises": [
                   {"position": 2, "exerciseName": "Curl", "plannedExerciseId": %d, "status": "SKIPPED",
                    "changeReason": "EQUIPMENT_UNAVAILABLE", "note": "  "},
                   %s]}""".formatted(dayId, curlSlotId, done(1, "Cable row", "\"plannedExerciseId\": " + rowSlotId
                + ", \"changeReason\": \"EQUIPMENT_BUSY\", \"note\": \"Elbow fine\", \"tags\": [\"straps\", \"pain:wrist\"],"));
    }

    @Test
    void aSwapASkipAndTagsAreSavedInPositionOrder() throws Exception {
        postWorkout(swapAndSkip()).andExpect(status().isCreated());

        send(get("/api/workouts"))
                .andExpect(jsonPath("$[0].startedAt").value("2001-03-05T22:15:00Z"))
                .andExpect(jsonPath("$[0].finishedAt").value("2001-03-05T23:10:00Z"))
                .andExpect(jsonPath("$[0].sets[*].exerciseName", contains("Cable row")))
                .andExpect(jsonPath("$[0].exercises[0].exerciseName").value("Cable row"))
                .andExpect(jsonPath("$[0].exercises[0].plannedExerciseId").value(rowSlotId))
                .andExpect(jsonPath("$[0].exercises[0].plannedExerciseName").value("Chest-supported row"))
                .andExpect(jsonPath("$[0].exercises[0].changeReason").value("EQUIPMENT_BUSY"))
                .andExpect(jsonPath("$[0].exercises[0].note").value("Elbow fine"))
                .andExpect(jsonPath("$[0].exercises[0].tags", contains("straps", "pain:wrist")))
                .andExpect(jsonPath("$[0].exercises[0].sets[0].repsLeft").value(2))
                .andExpect(jsonPath("$[0].exercises[1].status").value("SKIPPED"))
                .andExpect(jsonPath("$[0].exercises[1].note").isEmpty())
                .andExpect(jsonPath("$[0].exercises[1].sets", empty()));
        // The record belongs to the exercise that was really done.
        send(get("/api/exercises/best-sets")).andExpect(jsonPath("$[*].exerciseName", contains("Cable row")));
        send(get("/api/check-ins/weekly?weekStart=2001-03-05")).andExpect(jsonPath("$.sets.doneSets").value(1));
    }

    @Test
    void editingThePlanClearsTheLinkButKeepsTheSlotName() throws Exception {
        postWorkout(swapAndSkip()).andExpect(status().isCreated());

        send(put("/api/program/days/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionType\": \"LIFT\", \"name\": \"New\", \"exercises\": []}")).andExpect(status().isOk());

        send(get("/api/workouts"))
                .andExpect(jsonPath("$[0].exercises[0].plannedExerciseId").isEmpty())
                .andExpect(jsonPath("$[0].exercises[0].plannedExerciseName").value("Chest-supported row"));
    }

    @Test
    void aSlotFromAnotherDayOrWithoutADayIs400AndNothingIsSaved() throws Exception {
        String exercise = done(1, "Row", "\"plannedExerciseId\": %d,");

        postWorkout("{\"workoutDate\": \"2001-03-05\", \"programDayId\": " + dayId + ", \"exercises\": ["
                + exercise.formatted(curlSlotId + 1000) + "]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['exercises[0].plannedExerciseId']").exists());
        postWorkout("{\"workoutDate\": \"2001-03-05\", \"exercises\": [" + exercise.formatted(rowSlotId) + "]}")
                .andExpect(status().isBadRequest());

        assertEquals(0, count("workouts"));
    }

    @Test
    void deletingAWorkoutDeletesItsExercisesAndSets() throws Exception {
        postWorkout(swapAndSkip()).andExpect(status().isCreated());
        Long id = jdbc.queryForObject("SELECT id FROM workouts", Long.class);

        send(delete("/api/workouts/" + id)).andExpect(status().isNoContent());

        assertEquals(0, count("workouts") + count("workout_exercises") + count("exercise_sets"));
    }

    // ---------- safe retries ----------

    private static String withClientId(UUID clientId) {
        return "{\"clientId\": \"" + clientId + "\", \"workoutDate\": \"2001-03-05\", \"exercises\": ["
                + done(1, "Row", "") + "]}";
    }

    @Test
    void aRetryIs200WithTheSameWorkoutAndOneRow() throws Exception {
        String body = withClientId(UUID.randomUUID());
        postWorkout(body).andExpect(status().isCreated());
        Long id = jdbc.queryForObject("SELECT id FROM workouts", Long.class);

        postWorkout(body).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.exercises[0].sets[0].reps").value(8));

        assertEquals(1, count("workouts"));
        assertEquals(1, count("exercise_sets"));
    }

    // The barrier lets all threads go at the same instant. Five rounds, because one could be lucky.
    @Test
    void requestsAtTheSameInstantSaveOneWorkout() throws Exception {
        int threads = 4;
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int round = 1; round <= 5; round++) {
                String body = withClientId(UUID.randomUUID());
                CyclicBarrier barrier = new CyclicBarrier(threads);
                List<Future<Integer>> answers = new ArrayList<>();
                for (int i = 0; i < threads; i++) {
                    answers.add(pool.submit(() -> {
                        barrier.await();
                        return postWorkout(body).andReturn().getResponse().getStatus();
                    }));
                }
                List<Integer> statuses = new ArrayList<>();
                for (Future<Integer> answer : answers) {
                    statuses.add(answer.get());
                }
                Collections.sort(statuses);
                assertEquals(List.of(200, 200, 200, 201), statuses);
                assertEquals(round, count("workouts"));
                assertEquals(round, count("exercise_sets"));
            }
        }
    }

    // ---------- pinned notes ----------

    private ResultActions pin(String name, String note) throws Exception {
        return send(put("/api/exercises/pinned-notes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"exerciseName\": \"" + name + "\", \"note\": \"" + note + "\"}"));
    }

    @Test
    void namesThatDifferInCaseOrSpacesShareOnePinnedNote() throws Exception {
        pin("Bench Press", "Seat 4").andExpect(status().isOk()).andExpect(jsonPath("$.updatedAt").exists());
        pin("  bench   press ", "Seat 5").andExpect(status().isOk());

        send(get("/api/exercises/pinned-notes"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].exerciseName").value("  bench   press "))
                .andExpect(jsonPath("$[0].note").value("Seat 5"));

        send(delete("/api/exercises/pinned-notes").param("exerciseName", "BENCH PRESS")).andExpect(status().isNoContent());
        send(delete("/api/exercises/pinned-notes").param("exerciseName", "BENCH PRESS")).andExpect(status().isNotFound());
    }

    @Test
    void anEmptyPinnedNoteIs400() throws Exception {
        pin("Bench Press", " ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.note").exists());
    }

    // ---------- last notes ----------

    private ResultActions lastNotes() throws Exception {
        return send(get("/api/exercises/last-notes")).andExpect(status().isOk());
    }

    @Test
    void onlyTheNewestNoteIsReturnedHoweverTheNameIsTyped() throws Exception {
        log("2001-03-09", done(1, "cable  row", "\"note\": \"new\","));
        log("2001-03-05", done(1, "Cable row", "\"note\": \"old\","));

        lastNotes().andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].exerciseName").value("cable  row"))
                .andExpect(jsonPath("$[0].workoutDate").value("2001-03-09"))
                .andExpect(jsonPath("$[0].note").value("new"));
    }

    @Test
    void aNewerWorkoutWithNothingToShowDoesNotHideAnOlderNote() throws Exception {
        log("2001-03-05", done(1, "Row", "\"note\": \"keep me\","));
        log("2001-03-09", done(1, "Row", "\"note\": \" \","));
        // The API never saves a blank note, but the query has to cope with one.
        jdbc.update("UPDATE workout_exercises SET note = ' ' WHERE note IS NULL");

        lastNotes().andExpect(jsonPath("$[*].note", contains("keep me")));
    }

    @Test
    void tagsAloneCountAndOtherExercisesAreSeparate() throws Exception {
        log("2001-03-05", done(1, "Row", "\"tags\": [\"belt\"],"), done(2, "Curl", "\"note\": \"light\","),
                done(3, "Squat", ""));

        lastNotes().andExpect(jsonPath("$[*].exerciseName", contains("Curl", "Row")))
                .andExpect(jsonPath("$[1].note").isEmpty())
                .andExpect(jsonPath("$[1].tags", contains("belt")));
    }

    @Test
    void onOneDateTheLastSavedWorkoutWinsAndThenTheLastPosition() throws Exception {
        log("2001-03-05", done(1, "Row", "\"note\": \"first workout\","), done(2, "Curl", "\"note\": \"early\","),
                done(3, "Curl", "\"note\": \"late\","));
        log("2001-03-05", done(1, "Row", "\"note\": \"second workout\","));

        lastNotes().andExpect(jsonPath("$[*].note", contains("late", "second workout")));
    }

    // ---------- plan alternatives ----------

    @Test
    void alternativesComeBackFromThePlanEndpoints() throws Exception {
        String plan = """
                {"sessionType": "LIFT", "name": "Pull", "exercises": [{"position": 1, "exerciseName": "Row", "sets": 3,
                  "repMin": 8, "repMax": 12, "rirMin": 1, "rirMax": 2, "alternatives": ["%s", "T-bar row"]}]}""";

        send(put("/api/program/days/1").contentType(MediaType.APPLICATION_JSON).content(plan.formatted("Cable row")))
                .andExpect(status().isOk());
        send(get("/api/program"))
                .andExpect(jsonPath("$[0].exercises[0].alternatives", contains("Cable row", "T-bar row")));
        send(put("/api/program/days/1").contentType(MediaType.APPLICATION_JSON).content(plan.formatted(" row")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['exercises[0].alternativesDifferent']").exists());
    }
}
