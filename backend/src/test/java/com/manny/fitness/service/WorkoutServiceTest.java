package com.manny.fitness.service;

import com.manny.fitness.dto.ExerciseSetRequest;
import com.manny.fitness.dto.WorkoutRequest;
import com.manny.fitness.exception.InvalidFieldException;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.model.Workout;
import com.manny.fitness.repository.ProgramDayRepository;
import com.manny.fitness.repository.WorkoutRepository;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkoutServiceTest {

    private final WorkoutRepository repository = mock(WorkoutRepository.class);
    private final ProgramDayRepository programDayRepository = mock(ProgramDayRepository.class);
    // A real template with a fake transaction manager: the code inside runs, but there is no database.
    private final WorkoutService service = new WorkoutService(repository, programDayRepository,
            new TransactionTemplate(mock(PlatformTransactionManager.class)),
            Validation.buildDefaultValidatorFactory().getValidator());

    // An old, flat request: only the fields the first versions of the app send.
    private static WorkoutRequest flat(Long programDayId, String notes, List<ExerciseSetRequest> sets) {
        return new WorkoutRequest(null, LocalDate.of(2026, 11, 2), programDayId, null, null, notes, sets, null);
    }

    private static WorkoutRequest withClientId(UUID clientId) {
        return new WorkoutRequest(clientId, LocalDate.of(2026, 11, 2), null, null, null, null,
                List.of(new ExerciseSetRequest("Squat", 1, 8, BigDecimal.valueOf(185))), null);
    }

    @Test
    void createWorkoutAttachesSetsToTheWorkout() {
        when(repository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<ExerciseSetRequest> setRequests = List.of(
                new ExerciseSetRequest("Bench Press", 1, 8, BigDecimal.valueOf(135)),
                new ExerciseSetRequest("Bench Press", 2, 8, BigDecimal.valueOf(135)));

        Workout saved = service.createWorkout(flat(null, "Push day", setRequests)).workout();

        assertEquals(2, saved.getSets().size());
        ExerciseSet firstSet = saved.getSets().get(0);
        assertEquals("Bench Press", firstSet.getExerciseName());
        assertEquals(saved, firstSet.getWorkout());
    }

    @Test
    void aWorkoutWithoutAProgramDayIsNotLinkedAndLooksNothingUp() {
        when(repository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Workout saved = service.createWorkout(flat(null, "Push day",
                List.of(new ExerciseSetRequest("Bench Press", 1, 8, BigDecimal.valueOf(135))))).workout();

        assertNull(saved.getProgramDay());
        assertNull(saved.getSets().get(0).getRepsLeft());
        verifyNoInteractions(programDayRepository);
    }

    @Test
    void createWorkoutLinksTheProgramDayAndKeepsRepsLeft() {
        ProgramDay day = new ProgramDay(1, SessionType.LIFT, "Legs", null, null);
        when(programDayRepository.findById(5L)).thenReturn(Optional.of(day));
        when(repository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Workout saved = service.createWorkout(flat(5L, null, List.of(
                new ExerciseSetRequest("Squat", 1, 8, BigDecimal.valueOf(185), 2),
                new ExerciseSetRequest("Squat", 2, 8, BigDecimal.valueOf(185), 0)))).workout();

        assertSame(day, saved.getProgramDay());
        assertEquals(2, saved.getSets().get(0).getRepsLeft());
        assertEquals(0, saved.getSets().get(1).getRepsLeft());
    }

    @Test
    void aProgramDayThatDoesNotExistIsRefusedAndNothingIsSaved() {
        when(programDayRepository.findById(99L)).thenReturn(Optional.empty());

        InvalidFieldException ex = assertThrows(InvalidFieldException.class,
                () -> service.createWorkout(flat(99L, null,
                        List.of(new ExerciseSetRequest("Squat", 1, 8, BigDecimal.valueOf(185))))));

        assertEquals("programDayId", ex.getField());
        verifyNoInteractions(repository);
    }

    @Test
    void flatSetsAreGroupedByNameInTheOrderTheNamesAppear() {
        when(repository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Workout saved = service.createWorkout(flat(null, null, List.of(
                new ExerciseSetRequest("Row", 1, 8, BigDecimal.valueOf(135)),
                new ExerciseSetRequest("Curl", 1, 10, BigDecimal.valueOf(30)),
                new ExerciseSetRequest("Row", 2, 8, BigDecimal.valueOf(135))))).workout();

        assertEquals(List.of("Row", "Curl"),
                saved.getExercises().stream().map(exercise -> exercise.getExerciseName()).toList());
        assertEquals(List.of(1, 2), saved.getExercises().stream().map(exercise -> exercise.getPosition()).toList());
        // The flat list keeps the order it was sent in, and each set points at its own exercise.
        assertEquals(List.of("Row", "Curl", "Row"), saved.getSets().stream().map(ExerciseSet::getExerciseName).toList());
        assertSame(saved.getExercises().get(0), saved.getSets().get(2).getWorkoutExercise());
    }

    @Test
    void aClientIdThatWasAlreadySavedReturnsThatWorkoutAndSavesNothing() {
        UUID clientId = UUID.randomUUID();
        Workout earlier = new Workout(LocalDate.of(2026, 11, 2), null);
        when(repository.findIdByClientId(clientId)).thenReturn(Optional.of(7L));
        when(repository.findById(7L)).thenReturn(Optional.of(earlier));

        WorkoutService.SavedWorkout result = service.createWorkout(withClientId(clientId));

        assertFalse(result.created());
        assertSame(earlier, result.workout());
        verify(repository, never()).save(any());
    }

    // What happens to the slower of two requests at once: nothing found, then refused by the UNIQUE constraint.
    @Test
    void losingARaceReturnsTheWinnersWorkout() {
        UUID clientId = UUID.randomUUID();
        Workout winner = new Workout(LocalDate.of(2026, 11, 2), null);
        when(repository.findIdByClientId(clientId)).thenReturn(Optional.empty(), Optional.of(7L));
        when(repository.findById(7L)).thenReturn(Optional.of(winner));
        when(repository.save(any(Workout.class))).thenThrow(new DataIntegrityViolationException("client_id"));

        WorkoutService.SavedWorkout result = service.createWorkout(withClientId(clientId));

        assertFalse(result.created());
        assertSame(winner, result.workout());
    }

    @Test
    void anotherBrokenDatabaseRuleIsNotHidden() {
        when(repository.save(any(Workout.class))).thenThrow(new DataIntegrityViolationException("something else"));

        assertThrows(DataIntegrityViolationException.class, () -> service.createWorkout(withClientId(UUID.randomUUID())));
        assertThrows(DataIntegrityViolationException.class, () -> service.createWorkout(withClientId(null)));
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
