package com.manny.fitness.mcp;

import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.dto.ProposalRequest;
import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.model.ExerciseStatus;
import com.manny.fitness.model.PlanChange;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.ProposedBy;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.model.Workout;
import com.manny.fitness.model.WorkoutExercise;
import com.manny.fitness.service.ProgramService;
import com.manny.fitness.service.WeeklyCheckInService;
import com.manny.fitness.service.WorkoutService;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// The services are mocks and the validator is real, because running the same rules as @Valid is the tool's own job.
class WriteToolsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    private final ProgramService programService = mock(ProgramService.class);
    private final WorkoutService workoutService = mock(WorkoutService.class);
    private final WeeklyCheckInService checkInService = mock(WeeklyCheckInService.class);
    private final WriteTools tools = new WriteTools(programService, workoutService, checkInService,
            Validation.buildDefaultValidatorFactory().getValidator(), new ToolResults(JsonMapper.builder().build()),
            Clock.fixed(Instant.parse("2026-12-17T17:00:00Z"), ZoneId.of("America/New_York")));

    @BeforeEach
    void planARowOnThursday() {
        ProgramDay thursday = new ProgramDay(4, SessionType.LIFT, "Pull", "Marino", null);
        thursday.addExercise(new PlannedExercise(1, "Row", 3, 8, 12, 1, 2, new BigDecimal("120.00"),
                List.of("Cable row")));
        when(programService.getProgram()).thenReturn(List.of(thursday));
        when(programService.propose(any())).thenAnswer(invocation -> proposal(invocation.getArgument(0)));
    }

    private static PlanChange proposal(ProposalRequest request) {
        return new PlanChange(null, request.dayOfWeek(), ChangeStatus.PROPOSED, request.proposedBy(), null, null,
                request.reason(), null);
    }

    private static PlanInput plan(Integer sets, String weight, int repMax, List<String> alternatives) {
        return new PlanInput(SessionType.LIFT, "Pull", "Marino", null, List.of(new PlanInput.Exercise(1, "Row", sets,
                8, repMax, 1, 2, weight == null ? null : new BigDecimal(weight), alternatives)));
    }

    private static PlanInput fourSets() {
        return plan(4, "120", 12, null);
    }

    private static String text(CallToolResult result) {
        return ((TextContent) result.content().get(0)).text();
    }

    private static void assertError(String expected, CallToolResult result) {
        assertTrue(result.isError());
        assertEquals(expected, text(result));
    }

    private ProposalRequest proposed() {
        ArgumentCaptor<ProposalRequest> request = ArgumentCaptor.forClass(ProposalRequest.class);
        verify(programService).propose(request.capture());
        return request.getValue();
    }

    // ---------- propose_program_day ----------

    @Test
    void aProposalIsFromClaudeAndNeverTouchesThePlan() {
        CallToolResult result = tools.proposeProgramDay(4, fourSets(), "  Hit 12 reps twice ");

        assertFalse(result.isError(), text(result));
        assertTrue(text(result).contains("Row: sets 3 → 4"));
        assertTrue(text(result).contains("\"status\":\"PROPOSED\""));
        assertFalse(text(result).contains("warning"));
        assertEquals(ProposedBy.CLAUDE, proposed().proposedBy());
        assertEquals("Hit 12 reps twice", proposed().reason());
        verify(programService, never()).replaceDay(anyInt(), any());
        verify(programService, never()).approve(any());
    }

    @Test
    void leavingAlternativesOutKeepsThemAndAnEmptyListRemovesThem() {
        tools.proposeProgramDay(4, fourSets(), "More work");
        assertEquals(List.of("Cable row"), proposed().plan().exercises().get(0).alternatives());

        assertTrue(text(tools.proposeProgramDay(4, plan(3, "120", 12, List.of()), "Not needed"))
                .contains("Row: alternatives Cable row → none"));
    }

    @Test
    void aPendingProposalForThatDayGivesAWarning() {
        ProposalRequest earlier = new ProposalRequest(4, new ProgramDayRequest(SessionType.REST, "Rest", null, null,
                List.of()), "Earlier", ProposedBy.CLAUDE);
        PlanChange waiting = proposal(earlier);
        when(programService.getProposals(ChangeStatus.PROPOSED)).thenReturn(List.of(waiting));

        assertTrue(text(tools.proposeProgramDay(4, fourSets(), "More work")).contains("already had a proposal waiting"));
    }

    @Test
    void badInputIsRefusedWithAReasonAndNothingIsSaved() {
        assertError("dayOfWeek must be between 1 (Monday) and 7 (Sunday)",
                tools.proposeProgramDay(8, fourSets(), "Why"));
        assertError("reason is required: say why you propose this change",
                tools.proposeProgramDay(4, fourSets(), " "));
        assertError("plan.exercises[0].repRangeValid repMax must be greater than or equal to repMin",
                tools.proposeProgramDay(4, plan(3, "120", 5, null), "Why"));
        assertError("plan.exercises[0].sets must not be null",
                tools.proposeProgramDay(4, plan(null, "120", 12, null), "Why"));
        assertError("plan.startTime must be a 24-hour time like 17:15", tools.proposeProgramDay(4,
                new PlanInput(SessionType.REST, "Rest", null, "5pm", List.of()), "Why"));
        assertError("This is the same as the current plan, so there is nothing to propose",
                tools.proposeProgramDay(4, plan(3, "120", 12, null), "Why"));

        verify(programService, never()).propose(any());
    }

    @Test
    void raisingAnExerciseWithRecentPainIsRefused() {
        Workout workout = new Workout(LocalDate.of(2026, 12, 10), null);
        WorkoutExercise row = new WorkoutExercise(1, "Row", ExerciseStatus.DONE);
        row.describe(null, null, List.of("pain:low_back"));
        workout.addExercise(row);
        // 28 days with today included.
        when(workoutService.findInRange(LocalDate.of(2026, 11, 20), TODAY)).thenReturn(List.of(workout));

        assertError("Row: pain was logged on 2026-12-10, so a proposal can't go above 120 lb. Hold or lower the load.",
                tools.proposeProgramDay(4, plan(3, "125", 12, null), "Hit 12 reps"));
        verify(programService, never()).propose(any());
        assertFalse(tools.proposeProgramDay(4, plan(3, "110", 12, null), "Back off").isError());
    }

    // ---------- save_weekly_checkin ----------

    // That the fields left out really survive is tested on the database, in WeeklyCheckInServiceTest and McpApiTest.
    @Test
    void aBadCheckInIsRefusedAndNothingIsSaved() {
        BigDecimal weight = new BigDecimal("179.25");

        assertError("weekStart must be a Monday. 2026-12-16 is a Wednesday, and its week starts on 2026-12-14.",
                tools.saveWeeklyCheckin("2026-12-16", weight, null, null));
        assertError("weekStart is required: the Monday the week starts on",
                tools.saveWeeklyCheckin(null, weight, null, null));
        assertError("Nothing to save: send averageWeightLbs, waistInches or notes",
                tools.saveWeeklyCheckin("2026-12-14", null, null, "  "));
        assertError("averageWeightLbs must be greater than 0",
                tools.saveWeeklyCheckin("2026-12-14", BigDecimal.ZERO, null, null));

        verifyNoInteractions(checkInService);
    }
}
