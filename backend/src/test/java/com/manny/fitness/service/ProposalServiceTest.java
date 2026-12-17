package com.manny.fitness.service;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.dto.ProposalRequest;
import com.manny.fitness.exception.ConflictException;
import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.model.PlanChange;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.ProposedBy;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.repository.PlanChangeRepository;
import com.manny.fitness.repository.ProgramDayRepository;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProposalServiceTest {

    private final ProgramDayRepository programDayRepository = mock(ProgramDayRepository.class);
    private final PlanChangeRepository planChangeRepository = mock(PlanChangeRepository.class);
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final ProgramService service =
            new ProgramService(programDayRepository, planChangeRepository, jsonMapper);

    @Test
    void proposeSavesTheCurrentPlanAndLeavesTheDayAlone() {
        ProgramDay monday = monday("70.00");
        currentDayIs(monday);
        when(planChangeRepository.save(any(PlanChange.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PlanChange proposal = service.propose(new ProposalRequest(1, newPlan(), "Progressing", ProposedBy.CLAUDE));

        assertEquals(ChangeStatus.PROPOSED, proposal.getStatus());
        assertEquals(ProposedBy.CLAUDE, proposal.getProposedBy());
        assertEquals(1, proposal.getDayOfWeek());
        assertEquals("Old name", proposal.getPreviousPlan().get("name").asString());
        assertEquals("New name", proposal.getNewPlan().get("name").asString());
        assertEquals("Progressing", proposal.getChangeReason());
        assertNull(proposal.getDecidedAt());
        assertEquals("Old name", monday.getName());
        verify(programDayRepository, never()).save(any());
    }

    @Test
    void proposeForAMissingDayHasNoPreviousPlan() {
        when(planChangeRepository.save(any(PlanChange.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PlanChange proposal = service.propose(new ProposalRequest(3, newPlan(), null, ProposedBy.ME));

        assertNull(proposal.getPreviousPlan());
        assertNull(proposal.getProgramDay());
        assertEquals(3, proposal.getDayOfWeek());
    }

    // The saved snapshot holds 70.0 and 62.5 as doubles, the day holds 70.00 and 62.50 as BigDecimals.
    @Test
    void approveAppliesThePlanAndMarksTheProposalApproved() {
        ProgramDay monday = monday("70.00", "62.50");
        currentDayIs(monday);
        PlanChange proposal = storedProposal(snapshotFromDatabase("70.0", "62.5"));

        Optional<ProgramDay> result = service.approve(5L);

        assertSame(monday, result.orElseThrow());
        assertEquals("New name", monday.getName());
        assertEquals(List.of("Incline"),
                monday.getExercises().stream().map(PlannedExercise::getExerciseName).toList());
        assertEquals(ChangeStatus.APPROVED, proposal.getStatus());
        assertNotNull(proposal.getDecidedAt());
        assertSame(monday, proposal.getProgramDay());
        // The proposal row is updated in place. No second history row.
        verify(planChangeRepository, never()).save(any());
    }

    @Test
    void approveCreatesTheDayWhenItStillDoesNotExist() {
        when(programDayRepository.save(any(ProgramDay.class))).thenAnswer(invocation -> invocation.getArgument(0));
        PlanChange proposal = storedProposal(null);

        ProgramDay day = service.approve(5L).orElseThrow();

        assertEquals(1, day.getDayOfWeek());
        assertEquals("New name", day.getName());
        assertSame(day, proposal.getProgramDay());
        assertEquals(ChangeStatus.APPROVED, proposal.getStatus());
    }

    @Test
    void approvingAStaleProposalIsAConflictAndChangesNothing() {
        ProgramDay monday = monday("72.50");
        currentDayIs(monday);
        PlanChange proposal = storedProposal(snapshotFromDatabase("70.0"));

        assertStale(proposal);

        assertEquals("Old name", monday.getName());
        assertEquals("Squat 1", monday.getExercises().get(0).getExerciseName());
    }

    @Test
    void aWeightThatWasRemovedMakesTheProposalStale() {
        currentDayIs(monday((String) null));

        assertStale(storedProposal(snapshotFromDatabase("70.0")));
    }

    @Test
    void anAddedExerciseMakesTheProposalStale() {
        currentDayIs(monday("70.00", "62.50"));

        assertStale(storedProposal(snapshotFromDatabase("70.0")));
    }

    @Test
    void aDayCreatedSinceTheProposalMakesItStale() {
        currentDayIs(monday("70.00"));

        assertStale(storedProposal(null));
    }

    @Test
    void aDayDeletedSinceTheProposalMakesItStale() {
        assertStale(storedProposal(snapshotFromDatabase("70.0")));
    }

    @Test
    void approvingTwiceIsAConflict() {
        currentDayIs(monday("70.00"));
        storedProposal(snapshotFromDatabase("70.0"));
        service.approve(5L);

        ConflictException conflict = assertThrows(ConflictException.class, () -> service.approve(5L));

        assertEquals("This proposal was already approved.", conflict.getMessage());
        // Only the first approval wrote the day.
        verify(programDayRepository, times(1)).save(any());
    }

    @Test
    void rejectLeavesThePlanUnchanged() {
        PlanChange proposal = storedProposal(snapshotFromDatabase("70.0"));

        PlanChange rejected = service.reject(5L).orElseThrow();

        assertSame(proposal, rejected);
        assertEquals(ChangeStatus.REJECTED, proposal.getStatus());
        assertNotNull(proposal.getDecidedAt());
        verifyNoInteractions(programDayRepository);
    }

    @Test
    void rejectingADecidedProposalIsAConflict() {
        storedProposal(snapshotFromDatabase("70.0"));
        service.reject(5L);

        assertThrows(ConflictException.class, () -> service.reject(5L));
        assertThrows(ConflictException.class, () -> service.approve(5L));
        verifyNoInteractions(programDayRepository);
    }

    @Test
    void rejectingAnApprovedProposalIsAConflict() {
        currentDayIs(monday("70.00"));
        PlanChange proposal = storedProposal(snapshotFromDatabase("70.0"));
        service.approve(5L);

        ConflictException conflict = assertThrows(ConflictException.class, () -> service.reject(5L));

        assertEquals("This proposal was already approved.", conflict.getMessage());
        assertEquals(ChangeStatus.APPROVED, proposal.getStatus());
    }

    // Here the proposed plan itself holds 70 and 62.5 (as JSONB hands them back), and the saved day holds
    // 70.00 and 62.50. The saved day must match the old snapshot, and the new weights must be applied as they are.
    @Test
    void approveWorksWhenTheProposedPlanHolds70And62Point5() {
        ProgramDay monday = monday("70.00", "62.50");
        currentDayIs(monday);
        PlanChange proposal = storedProposal(snapshotFromDatabase("70.0", "62.5"),
                jsonPlan("Same weights, new name", "70", "62.5"));

        service.approve(5L).orElseThrow();

        assertEquals(ChangeStatus.APPROVED, proposal.getStatus());
        assertEquals("Same weights, new name", monday.getName());
        assertEquals(0, new BigDecimal("70").compareTo(monday.getExercises().get(0).getStartWeightLbs()));
        assertEquals(0, new BigDecimal("62.5").compareTo(monday.getExercises().get(1).getStartWeightLbs()));
    }

    @Test
    void aMissingProposalIsReportedAsEmpty() {
        assertTrue(service.approve(99L).isEmpty());
        assertTrue(service.reject(99L).isEmpty());
        verifyNoInteractions(programDayRepository);
    }

    private void assertStale(PlanChange proposal) {
        assertThrows(ConflictException.class, () -> service.approve(5L));

        assertEquals(ChangeStatus.PROPOSED, proposal.getStatus());
        assertNull(proposal.getDecidedAt());
        verify(programDayRepository, never()).save(any());
        verify(programDayRepository, never()).flush();
        verify(planChangeRepository, never()).flush();
    }

    private void currentDayIs(ProgramDay day) {
        when(programDayRepository.findByDayOfWeekWithExercises(1)).thenReturn(Optional.of(day));
        when(programDayRepository.save(day)).thenReturn(day);
    }

    // A Monday proposal with id 5, as the repository would load it.
    private PlanChange storedProposal(JsonNode previousPlan) {
        return storedProposal(previousPlan, jsonMapper.valueToTree(newPlan()));
    }

    private PlanChange storedProposal(JsonNode previousPlan, JsonNode newPlan) {
        PlanChange proposal = new PlanChange(null, 1, ChangeStatus.PROPOSED, ProposedBy.CLAUDE, previousPlan,
                newPlan, null, null);
        when(planChangeRepository.findByIdWithDay(5L)).thenReturn(Optional.of(proposal));
        return proposal;
    }

    private JsonNode snapshotFromDatabase(String... weights) {
        return jsonPlan("Old name", weights);
    }

    // Written as JSON text, so the weights are read back as doubles, like a JSONB column.
    private JsonNode jsonPlan(String name, String... weights) {
        StringBuilder exercises = new StringBuilder();
        for (int i = 0; i < weights.length; i++) {
            exercises.append(i == 0 ? "" : ",").append("""
                    {"rirMax": 2, "rirMin": 1, "repMax": 8, "repMin": 5, "sets": 3,
                     "startWeightLbs": %s, "exerciseName": "Squat %d", "position": %d}"""
                    .formatted(weights[i], i + 1, i + 1));
        }
        return jsonMapper.readTree("""
                {"name": "%s", "location": "Marino", "startTime": "17:30:00", "sessionType": "LIFT",
                 "exercises": [%s]}""".formatted(name, exercises));
    }

    private ProgramDay monday(String... weights) {
        ProgramDay day = new ProgramDay(1, SessionType.LIFT, "Old name", "Marino", LocalTime.of(17, 30));
        for (int i = 0; i < weights.length; i++) {
            BigDecimal weight = weights[i] == null ? null : new BigDecimal(weights[i]);
            day.addExercise(new PlannedExercise(i + 1, "Squat " + (i + 1), 3, 5, 8, 1, 2, weight));
        }
        return day;
    }

    private ProgramDayRequest newPlan() {
        return new ProgramDayRequest(SessionType.LIFT, "New name", "Marino", LocalTime.of(17, 30),
                List.of(new PlannedExerciseRequest(1, "Incline", 3, 8, 12, 1, 2, new BigDecimal("75"))));
    }
}
