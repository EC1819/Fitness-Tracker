package com.manny.fitness.service;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.model.PlanChange;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.ProposedBy;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.repository.PlanChangeRepository;
import com.manny.fitness.repository.ProgramDayRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProgramServiceTest {

    private final ProgramDayRepository programDayRepository = mock(ProgramDayRepository.class);
    private final PlanChangeRepository planChangeRepository = mock(PlanChangeRepository.class);
    private final ProgramService service =
            new ProgramService(programDayRepository, planChangeRepository, JsonMapper.builder().build());

    @Test
    void getDayForUsesTheWeekdayOfTheGivenDate() {
        service.getDayFor(LocalDate.of(2026, 12, 14));
        service.getDayFor(LocalDate.of(2026, 12, 20));

        verify(programDayRepository).findByDayOfWeekWithExercises(1);
        verify(programDayRepository).findByDayOfWeekWithExercises(7);
    }

    @Test
    void replaceDayCreatesAMissingDayAndRecordsAnApprovedChange() {
        when(programDayRepository.findByDayOfWeekWithExercises(1)).thenReturn(Optional.empty());
        when(programDayRepository.save(any(ProgramDay.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProgramService.SavedDay result =
                service.replaceDay(1, request("Push", exercise(2, "Dips"), exercise(1, "Bench")));

        assertTrue(result.created());
        assertEquals(1, result.day().getDayOfWeek());
        assertEquals(List.of("Bench", "Dips"),
                result.day().getExercises().stream().map(PlannedExercise::getExerciseName).toList());

        PlanChange change = savedChange();
        assertEquals(ChangeStatus.APPROVED, change.getStatus());
        assertEquals(ProposedBy.ME, change.getProposedBy());
        assertNull(change.getPreviousPlan());
        assertNotNull(change.getDecidedAt());
        assertEquals("Push", change.getNewPlan().get("name").asString());
        // The validation methods must not leak into the snapshot.
        assertFalse(change.getNewPlan().has("positionsUnique"));
        assertFalse(change.getNewPlan().get("exercises").get(0).has("repRangeValid"));
    }

    @Test
    void replaceDayUpdatesTheExistingDayAndKeepsTheOldPlan() {
        ProgramDay existing = existingDay();
        when(programDayRepository.findByDayOfWeekWithExercises(1)).thenReturn(Optional.of(existing));
        when(programDayRepository.save(existing)).thenReturn(existing);

        ProgramService.SavedDay result = service.replaceDay(1, request("New name", exercise(1, "Incline")));

        assertFalse(result.created());
        assertSame(existing, result.day());
        assertEquals("New name", existing.getName());
        assertEquals(1, existing.getExercises().size());

        PlanChange change = savedChange();
        assertEquals("Old name", change.getPreviousPlan().get("name").asString());
        assertEquals("Squat", change.getPreviousPlan().get("exercises").get(0).get("exerciseName").asString());
        assertEquals("New name", change.getNewPlan().get("name").asString());

        // The old exercises must be deleted before the new ones are inserted.
        InOrder order = inOrder(programDayRepository);
        order.verify(programDayRepository).flush();
        order.verify(programDayRepository).save(existing);
    }

    @Test
    void replaceDayWritesNoHistoryWhenSavingTheDayFails() {
        when(programDayRepository.findByDayOfWeekWithExercises(1)).thenReturn(Optional.empty());
        when(programDayRepository.save(any(ProgramDay.class)))
                .thenThrow(new DataIntegrityViolationException("forced"));

        assertThrows(DataIntegrityViolationException.class,
                () -> service.replaceDay(1, request("Push", exercise(1, "Bench"))));

        verify(planChangeRepository, never()).save(any());
    }

    @Test
    void replaceDaySavesNothingWhenDeletingTheOldExercisesFails() {
        ProgramDay existing = existingDay();
        when(programDayRepository.findByDayOfWeekWithExercises(1)).thenReturn(Optional.of(existing));
        doThrow(new DataIntegrityViolationException("forced")).when(programDayRepository).flush();

        assertThrows(DataIntegrityViolationException.class,
                () -> service.replaceDay(1, request("New name", exercise(1, "Incline"))));

        verify(programDayRepository, never()).save(any());
        verify(planChangeRepository, never()).save(any());
    }

    // The exception has to leave the method, because that is what makes @Transactional roll back.
    // ProgramServiceRollbackTest checks the rollback itself against a real database.
    @Test
    void replaceDayPassesOnAFailedHistorySave() {
        when(programDayRepository.findByDayOfWeekWithExercises(1)).thenReturn(Optional.empty());
        when(planChangeRepository.save(any(PlanChange.class)))
                .thenThrow(new DataIntegrityViolationException("forced"));

        assertThrows(DataIntegrityViolationException.class,
                () -> service.replaceDay(1, request("Push", exercise(1, "Bench"))));
    }

    private PlanChange savedChange() {
        ArgumentCaptor<PlanChange> captor = ArgumentCaptor.forClass(PlanChange.class);
        verify(planChangeRepository).save(captor.capture());
        return captor.getValue();
    }

    private ProgramDay existingDay() {
        ProgramDay day = new ProgramDay(1, SessionType.LIFT, "Old name", "Marino", LocalTime.of(17, 30));
        day.addExercise(new PlannedExercise(1, "Squat", 3, 5, 8, 1, 2, BigDecimal.valueOf(185)));
        return day;
    }

    private ProgramDayRequest request(String name, PlannedExerciseRequest... exercises) {
        return new ProgramDayRequest(SessionType.LIFT, name, "Marino", LocalTime.of(17, 30), List.of(exercises));
    }

    private PlannedExerciseRequest exercise(int position, String name) {
        return new PlannedExerciseRequest(position, name, 3, 5, 8, 1, 2, BigDecimal.valueOf(135));
    }
}
