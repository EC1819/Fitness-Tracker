package com.manny.fitness.controller;

import com.manny.fitness.dto.ExerciseSetRequest;
import com.manny.fitness.dto.WorkoutRequest;
import com.manny.fitness.exception.GlobalExceptionHandler;
import com.manny.fitness.exception.InvalidFieldException;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.model.Workout;
import com.manny.fitness.service.HistoryScope;
import com.manny.fitness.service.TrainingHistoryService;
import com.manny.fitness.service.WorkoutService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks the request rules, status codes and JSON shape of the workout endpoints. The service is a mock, so no database
// is used. What is really saved is tested in WorkoutApiTest.
class WorkoutControllerTest {

    private static final LocalDate DAY = LocalDate.of(2001, 3, 5);

    private final WorkoutService service = mock(WorkoutService.class);
    private final TrainingHistoryService history = mock(TrainingHistoryService.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new WorkoutController(service, history))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    // ---------- helpers ----------

    private ResultActions postJson(String body) throws Exception {
        return mockMvc.perform(post("/api/workouts").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String bodyWithRepsLeft(String repsLeft) {
        return """
                {"workoutDate": "2001-03-05",
                 "sets": [{"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185, "repsLeft": %s}]}"""
                .formatted(repsLeft);
    }

    private static Workout workout(ProgramDay day, Integer repsLeft) {
        Workout workout = new Workout(DAY, "Felt good");
        ExerciseSet set = new ExerciseSet("Squat", 1, 8, BigDecimal.valueOf(185));
        set.setRepsLeft(repsLeft);
        workout.addSet(set);
        workout.setProgramDay(day);
        ReflectionTestUtils.setField(workout, "id", 7L);
        return workout;
    }

    private static WorkoutService.SavedWorkout created(Workout workout) {
        return new WorkoutService.SavedWorkout(workout, true);
    }

    private WorkoutRequest requestPassedToTheService() {
        ArgumentCaptor<WorkoutRequest> captor = ArgumentCaptor.forClass(WorkoutRequest.class);
        verify(service).createWorkout(captor.capture());
        return captor.getValue();
    }

    // A valid workout in the new form, around the given exercises.
    private ResultActions postExercises(String exercises) throws Exception {
        return postJson("{\"workoutDate\": \"2001-03-05\", \"exercises\": [" + exercises + "]}");
    }

    private static String done(int position, String extraFields) {
        return """
                {"position": %d, "exerciseName": "Row", "status": "DONE", %s
                 "sets": [{"setNumber": 1, "reps": 8, "weightLbs": 135}]}""".formatted(position, extraFields);
    }

    // ---------- requests without the new fields ----------

    @Test
    void aRequestWithoutTheNewFieldsStillWorks() throws Exception {
        when(service.createWorkout(any())).thenReturn(created(workout(null, null)));

        postJson("""
                {"workoutDate": "2001-03-05", "notes": "Felt good",
                 "sets": [{"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185}]}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.workoutDate").value("2001-03-05"))
                .andExpect(jsonPath("$.notes").value("Felt good"))
                .andExpect(jsonPath("$.sets[0].exerciseName").value("Squat"))
                .andExpect(jsonPath("$.sets[0].weightLbs").value(185))
                .andExpect(jsonPath("$.programDayId").isEmpty())
                .andExpect(jsonPath("$.sets[0].repsLeft").isEmpty());

        assertEquals(new WorkoutRequest(null, DAY, null, null, null, "Felt good",
                List.of(new ExerciseSetRequest("Squat", 1, 8, BigDecimal.valueOf(185))), null), requestPassedToTheService());
    }

    @Test
    void theOldRulesStillApply() throws Exception {
        postJson("{\"workoutDate\": \"2001-03-05\", \"sets\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.sets").value("must not be empty"));
        postJson("{\"workoutDate\": \"2001-03-05\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.sets").value("must not be empty"));
        postJson("""
                {"sets": [{"exerciseName": "", "setNumber": 1, "reps": 0, "weightLbs": -1}]}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.workoutDate").exists())
                .andExpect(jsonPath("$['sets[0].exerciseName']").exists())
                .andExpect(jsonPath("$['sets[0].reps']").exists())
                .andExpect(jsonPath("$['sets[0].weightLbs']").exists());

        verifyNoInteractions(service);
    }

    // ---------- programDayId and repsLeft ----------

    @Test
    void theNewFieldsReachTheServiceAndComeBack() throws Exception {
        ProgramDay day = new ProgramDay(1, SessionType.LIFT, "Legs", null, null);
        ReflectionTestUtils.setField(day, "id", 3L);
        when(service.createWorkout(any())).thenReturn(created(workout(day, 2)));

        postJson("""
                {"workoutDate": "2001-03-05", "programDayId": 3,
                 "sets": [{"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185, "repsLeft": 2}]}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.programDayId").value(3))
                .andExpect(jsonPath("$.sets[0].repsLeft").value(2));

        WorkoutRequest request = requestPassedToTheService();
        assertEquals(3L, request.programDayId());
        assertEquals(2, request.sets().get(0).repsLeft());
    }

    @Test
    void aProgramDayThatDoesNotExistIs400AndNamesTheField() throws Exception {
        when(service.createWorkout(any()))
                .thenThrow(new InvalidFieldException("programDayId", "does not exist"));

        postJson("""
                {"workoutDate": "2001-03-05", "programDayId": 99,
                 "sets": [{"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185}]}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.programDayId").value("does not exist"));
    }

    @Test
    void repsLeftMayBeZeroOrNullButNotNegative() throws Exception {
        when(service.createWorkout(any())).thenReturn(created(workout(null, 0)));

        postJson(bodyWithRepsLeft("-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['sets[0].repsLeft']").exists());
        verifyNoInteractions(service);

        postJson(bodyWithRepsLeft("0")).andExpect(status().isCreated()).andExpect(jsonPath("$.sets[0].repsLeft").value(0));
        postJson(bodyWithRepsLeft("null")).andExpect(status().isCreated());
    }

    @Test
    void theListIncludesTheNewFields() throws Exception {
        ProgramDay day = new ProgramDay(1, SessionType.LIFT, "Legs", null, null);
        ReflectionTestUtils.setField(day, "id", 3L);
        when(history.workouts(HistoryScope.ALL_TIME)).thenReturn(List.of(workout(day, 1), workout(null, null)));

        mockMvc.perform(get("/api/workouts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].programDayId").value(3))
                .andExpect(jsonPath("$[0].sets[0].repsLeft").value(1))
                .andExpect(jsonPath("$[1].programDayId").isEmpty())
                .andExpect(jsonPath("$[1].sets[0].repsLeft").isEmpty());
    }

    @Test
    void theListPassesTheScopeAndNoScopeIsAllTime() throws Exception {
        mockMvc.perform(get("/api/workouts").param("scope", "current")).andExpect(status().isOk());
        verify(history).workouts(HistoryScope.CURRENT);

        mockMvc.perform(get("/api/workouts").param("scope", "all-time")).andExpect(status().isOk());
        mockMvc.perform(get("/api/workouts")).andExpect(status().isOk());
        verify(history, times(2)).workouts(HistoryScope.ALL_TIME);
    }

    @Test
    void anUnknownScopeOnTheListIs400() throws Exception {
        mockMvc.perform(get("/api/workouts").param("scope", "imported"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.scope").value("must be current or all-time"));
        verifyNoInteractions(history);
    }

    // ---------- the new form: exercises ----------

    @Test
    void aWorkoutThatWasAlreadySavedIs200() throws Exception {
        when(service.createWorkout(any())).thenReturn(new WorkoutService.SavedWorkout(workout(null, null), false));

        postJson(bodyWithRepsLeft("1")).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(7));
    }

    @Test
    void aValidNewFormReachesTheService() throws Exception {
        when(service.createWorkout(any())).thenReturn(created(workout(null, null)));

        postExercises(done(1, "\"tags\": [\"belt\", \"pain:low_back\"], \"changeReason\": \"PAIN\",") + """
                , {"position": 2, "exerciseName": "Curl", "status": "SKIPPED"}""")
                .andExpect(status().isCreated());

        WorkoutRequest request = requestPassedToTheService();
        assertEquals(List.of("belt", "pain:low_back"), request.exercises().get(0).tags());
        assertEquals(List.of(), request.exercises().get(1).sets());
    }

    private void assertRefused(String exercises, String field) throws Exception {
        postExercises(exercises).andExpect(status().isBadRequest()).andExpect(jsonPath("$['" + field + "']").exists());
    }

    @Test
    void theRulesForExercisesNameTheWrongField() throws Exception {
        String skipped = "{\"position\": 2, \"exerciseName\": \"Curl\", \"status\": \"SKIPPED\"%s}";
        String oneSet = ", \"sets\": [{\"setNumber\": 1, \"reps\": 8, \"weightLbs\": 30}]";

        assertRefused(done(0, ""), "exercises[0].position");
        assertRefused(done(1, "") + "," + done(1, ""), "positionsUnique");
        assertRefused(done(1, "") + "," + skipped.formatted(oneSet), "exercises[1].setCountValid");
        assertRefused(done(1, "") + ", {\"position\": 2, \"exerciseName\": \"Curl\", \"status\": \"DONE\"}",
                "exercises[1].setCountValid");
        assertRefused(skipped.formatted(""), "exercises");
        assertRefused(done(1, "\"tags\": [\"belt\", \"gloves\"],"), "exercises[0].tags[1]");
        assertRefused("{\"position\": 1, \"exerciseName\": \" \"" + oneSet + "}", "exercises[0].exerciseName");
        assertRefused("{\"position\": 1, \"exerciseName\": \"Row\"" + oneSet + "}", "exercises[0].status");
        verifyNoInteractions(service);
    }

    @Test
    void setsAndExercisesTogetherAre400() throws Exception {
        postJson("""
                {"workoutDate": "2001-03-05",
                 "sets": [{"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185}],
                 "exercises": [%s]}""".formatted(done(1, "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.exercises").exists());
    }

    // Like an unknown sessionType: the JSON can't be read, so the answer is 400 without a field name.
    @Test
    void anUnknownStatusOrReasonIs400() throws Exception {
        postExercises(done(1, "\"changeReason\": \"LAZY\",")).andExpect(status().isBadRequest());
        postExercises("{\"position\": 1, \"exerciseName\": \"Row\", \"status\": \"MAYBE\"}")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void finishingBeforeStartingIs400() throws Exception {
        postJson("""
                {"workoutDate": "2001-03-05", "startedAt": "2001-03-05T18:00:00Z", "finishedAt": "2001-03-05T17:00:00Z",
                 "sets": [{"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185}]}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timeRangeValid").exists());
    }
}
