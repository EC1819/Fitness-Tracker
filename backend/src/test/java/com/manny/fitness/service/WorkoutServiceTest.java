package com.manny.fitness.service;

import com.manny.fitness.dto.ExerciseSetRequest;
import com.manny.fitness.exception.InvalidFieldException;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.model.Workout;
import com.manny.fitness.repository.ProgramDayRepository;
import com.manny.fitness.repository.WorkoutRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkoutServiceTest {

    private final WorkoutRepository repository = mock(WorkoutRepository.class);
    private final ProgramDayRepository programDayRepository = mock(ProgramDayRepository.class);
    private final WorkoutService service = new WorkoutService(repository, programDayRepository);

    @Test
    void createWorkoutAttachesSetsToTheWorkout() {
        when(repository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<ExerciseSetRequest> setRequests = List.of(
                new ExerciseSetRequest("Bench Press", 1, 8, BigDecimal.valueOf(135)),
                new ExerciseSetRequest("Bench Press", 2, 8, BigDecimal.valueOf(135)));

        Workout saved = service.createWorkout(LocalDate.of(2026, 11, 2), "Push day", setRequests);

        assertEquals(2, saved.getSets().size());
        ExerciseSet firstSet = saved.getSets().get(0);
        assertEquals("Bench Press", firstSet.getExerciseName());
        assertEquals(saved, firstSet.getWorkout());
    }

    @Test
    void aWorkoutWithoutAProgramDayIsNotLinkedAndLooksNothingUp() {
        when(repository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Workout saved = service.createWorkout(LocalDate.of(2026, 11, 2), null, "Push day",
                List.of(new ExerciseSetRequest("Bench Press", 1, 8, BigDecimal.valueOf(135))));

        assertNull(saved.getProgramDay());
        assertNull(saved.getSets().get(0).getRepsLeft());
        verifyNoInteractions(programDayRepository);
    }

    @Test
    void createWorkoutLinksTheProgramDayAndKeepsRepsLeft() {
        ProgramDay day = new ProgramDay(1, SessionType.LIFT, "Legs", null, null);
        when(programDayRepository.findById(5L)).thenReturn(Optional.of(day));
        when(repository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Workout saved = service.createWorkout(LocalDate.of(2026, 11, 2), 5L, null, List.of(
                new ExerciseSetRequest("Squat", 1, 8, BigDecimal.valueOf(185), 2),
                new ExerciseSetRequest("Squat", 2, 8, BigDecimal.valueOf(185), 0)));

        assertSame(day, saved.getProgramDay());
        assertEquals(2, saved.getSets().get(0).getRepsLeft());
        assertEquals(0, saved.getSets().get(1).getRepsLeft());
    }

    @Test
    void aProgramDayThatDoesNotExistIsRefusedAndNothingIsSaved() {
        when(programDayRepository.findById(99L)).thenReturn(Optional.empty());

        InvalidFieldException ex = assertThrows(InvalidFieldException.class,
                () -> service.createWorkout(LocalDate.of(2026, 11, 2), 99L, null,
                        List.of(new ExerciseSetRequest("Squat", 1, 8, BigDecimal.valueOf(185)))));

        assertEquals("programDayId", ex.getField());
        verifyNoInteractions(repository);
    }

    @Test
    void getAllWorkoutsReturnsWhatTheRepositoryReturns() {
        Workout newer = new Workout(LocalDate.of(2026, 11, 3), "Pull day");
        Workout older = new Workout(LocalDate.of(2026, 11, 1), "Leg day");
        when(repository.findAllByOrderByWorkoutDateDescIdDesc()).thenReturn(List.of(newer, older));

        List<Workout> result = service.getAllWorkouts();

        assertEquals(List.of(newer, older), result);
    }

    @Test
    void getWorkoutByIdReturnsEmptyWhenMissing() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertTrue(service.getWorkoutById(99L).isEmpty());
    }

    @Test
    void deleteWorkoutReturnsFalseWhenMissing() {
        when(repository.existsById(99L)).thenReturn(false);

        boolean deleted = service.deleteWorkout(99L);

        assertFalse(deleted);
        verify(repository, never()).deleteById(any());
    }

    @Test
    void deleteWorkoutReturnsTrueAndDeletesWhenFound() {
        when(repository.existsById(1L)).thenReturn(true);

        boolean deleted = service.deleteWorkout(1L);

        assertTrue(deleted);
        verify(repository).deleteById(1L);
    }
}
