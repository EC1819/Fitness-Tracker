package com.manny.fitness.controller;

import com.manny.fitness.dto.ExerciseSetRequest;
import com.manny.fitness.exception.GlobalExceptionHandler;
import com.manny.fitness.exception.InvalidFieldException;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.model.Workout;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new WorkoutController(service))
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

    @SuppressWarnings("unchecked")
    private List<ExerciseSetRequest> setsPassedToTheService() {
        ArgumentCaptor<List<ExerciseSetRequest>> captor = ArgumentCaptor.forClass(List.class);
        verify(service).createWorkout(any(), any(), any(), captor.capture());
        return captor.getValue();
    }

    // ---------- requests without the new fields ----------

    @Test
    void aRequestWithoutTheNewFieldsStillWorks() throws Exception {
        when(service.createWorkout(any(), any(), any(), any())).thenReturn(workout(null, null));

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

        verify(service).createWorkout(eq(DAY), isNull(), eq("Felt good"), any());
        assertEquals(List.of(new ExerciseSetRequest("Squat", 1, 8, BigDecimal.valueOf(185))), setsPassedToTheService());
    }

    @Test
    void theOldRulesStillApply() throws Exception {
        postJson("{\"workoutDate\": \"2001-03-05\", \"sets\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.sets").exists());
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
        when(service.createWorkout(any(), any(), any(), any())).thenReturn(workout(day, 2));

        postJson("""
                {"workoutDate": "2001-03-05", "programDayId": 3,
                 "sets": [{"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185, "repsLeft": 2}]}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.programDayId").value(3))
                .andExpect(jsonPath("$.sets[0].repsLeft").value(2));

        verify(service).createWorkout(eq(DAY), eq(3L), isNull(), any());
        assertEquals(2, setsPassedToTheService().get(0).repsLeft());
    }

    @Test
    void aProgramDayThatDoesNotExistIs400AndNamesTheField() throws Exception {
        when(service.createWorkout(any(), any(), any(), any()))
                .thenThrow(new InvalidFieldException("programDayId", "does not exist"));

        postJson("""
                {"workoutDate": "2001-03-05", "programDayId": 99,
                 "sets": [{"exerciseName": "Squat", "setNumber": 1, "reps": 8, "weightLbs": 185}]}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.programDayId").value("does not exist"));
    }

    @Test
    void repsLeftMayBeZeroOrNullButNotNegative() throws Exception {
        when(service.createWorkout(any(), any(), any(), any())).thenReturn(workout(null, 0));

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
        when(service.getAllWorkouts()).thenReturn(List.of(workout(day, 1), workout(null, null)));

        mockMvc.perform(get("/api/workouts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].programDayId").value(3))
                .andExpect(jsonPath("$[0].sets[0].repsLeft").value(1))
                .andExpect(jsonPath("$[1].programDayId").isEmpty())
                .andExpect(jsonPath("$[1].sets[0].repsLeft").isEmpty());
    }
}
