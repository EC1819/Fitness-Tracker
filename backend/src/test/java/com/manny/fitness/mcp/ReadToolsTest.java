package com.manny.fitness.mcp;

import com.manny.fitness.dto.LastNoteRow;
import com.manny.fitness.dto.PinnedNoteResponse;
import com.manny.fitness.dto.WeeklySummaryResponse;
import com.manny.fitness.dto.WeeklySummaryResponse.Climbing;
import com.manny.fitness.dto.WeeklySummaryResponse.LiftDay;
import com.manny.fitness.dto.WeeklySummaryResponse.Sets;
import com.manny.fitness.model.Climb;
import com.manny.fitness.model.ClimbSession;
import com.manny.fitness.model.Gym;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.service.ClimbSessionService;
import com.manny.fitness.service.ExerciseNoteService;
import com.manny.fitness.service.ProgramService;
import com.manny.fitness.service.WeeklySummaryService;
import com.manny.fitness.service.WorkoutService;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// The services are mocks, so this only tests what the tools add. McpApiTest runs the same tools on a real database.
class ReadToolsTest {

    // 9 pm on Thursday in Boston. In UTC it's already Friday the 18th.
    private static final Clock THURSDAY_EVENING =
            Clock.fixed(Instant.parse("2026-12-18T02:00:00Z"), ZoneId.of("America/New_York"));
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 17);
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);

    private final ProgramService programService = mock(ProgramService.class);
    private final WorkoutService workoutService = mock(WorkoutService.class);
    private final ClimbSessionService climbSessionService = mock(ClimbSessionService.class);
    private final ExerciseNoteService noteService = mock(ExerciseNoteService.class);
    private final WeeklySummaryService summaryService = mock(WeeklySummaryService.class);
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final ReadTools tools = new ReadTools(programService, workoutService, climbSessionService, noteService,
            summaryService, new ToolResults(jsonMapper), jsonMapper, THURSDAY_EVENING);

    private static String text(CallToolResult result) {
        return ((TextContent) result.content().get(0)).text();
    }

    private JsonNode json(CallToolResult result) {
        assertFalse(result.isError(), text(result));
        return jsonMapper.readTree(text(result));
    }

    private static void assertError(String expected, CallToolResult result) {
        assertTrue(result.isError());
        assertEquals(expected, text(result));
    }

    // ---------- get_today ----------

    @Test
    void todayIsMyLocalDateAndNotTheServersUtcDate() {
        JsonNode today = json(tools.getToday());

        verify(programService).getDayFor(THURSDAY);
        assertEquals("2026-12-17", today.get("date").asString());
        assertEquals("Nothing is planned for this weekday.", today.get("message").asString());
    }

    @Test
    void todayMatchesNotesByNameIgnoringCaseAndSpaces() {
        ProgramDay day = new ProgramDay(4, SessionType.LIFT, "Pull", "Marino", null);
        day.addExercise(new PlannedExercise(1, "Cable Row", 3, 8, 12, 2, 2, new BigDecimal("120.00"),
                List.of("Machine row")));
        day.addExercise(new PlannedExercise(2, "Curl", 3, 8, 12, 1, 2, null));
        when(programService.getDayFor(THURSDAY)).thenReturn(Optional.of(day));
        when(noteService.pinnedNotes()).thenReturn(List.of(new PinnedNoteResponse("cable  row", "Seat 4", Instant.EPOCH)));
        when(noteService.lastNotes()).thenReturn(List.of(
                new LastNoteRow("CABLE ROW", MONDAY, "Grip gave out", List.of("straps"))));

        JsonNode today = json(tools.getToday());

        assertFalse(today.get("done").asBoolean());
        JsonNode row = today.get("exercises").get(0);
        assertEquals("8–12", row.get("reps").asString());
        assertEquals("2", row.get("rir").asString());
        assertEquals("120 lb", row.get("startWeight").asString());
        assertEquals("Machine row", row.get("alternatives").get(0).asString());
        assertEquals("Seat 4", row.get("pinnedNote").asString());
        assertEquals("Grip gave out", row.get("lastTime").get("note").asString());
        assertEquals("straps", row.get("lastTime").get("tags").get(0).asString());
        JsonNode curl = today.get("exercises").get(1);
        assertFalse(curl.has("pinnedNote") || curl.has("lastTime") || curl.has("startWeight"));
    }

    @Test
    void aClimbingDayIsDoneOnceASessionIsLoggedAndARestDayHasNoDone() {
        when(programService.getDayFor(THURSDAY))
                .thenReturn(Optional.of(new ProgramDay(4, SessionType.CLIMB, "Climb", "Brookline", null)));
        assertFalse(json(tools.getToday()).get("done").asBoolean());

        when(climbSessionService.findInRange(THURSDAY, THURSDAY))
                .thenReturn(List.of(new ClimbSession(THURSDAY, Gym.BROOKLINE, null, null)));
        assertTrue(json(tools.getToday()).get("done").asBoolean());

        when(programService.getDayFor(THURSDAY))
                .thenReturn(Optional.of(new ProgramDay(4, SessionType.REST, "Rest", null, null)));
        assertFalse(json(tools.getToday()).has("done"));
    }

    // ---------- get_week ----------

    @Test
    void theDefaultWeekStartsThisMondayAndLiftsStillToComeAreUpcoming() {
        when(summaryService.getSummary(MONDAY)).thenReturn(new WeeklySummaryResponse(MONDAY, MONDAY.plusDays(6),
                List.of(new LiftDay(1, "A", MONDAY, MONDAY, "done"),
                        new LiftDay(3, "B", MONDAY.plusDays(2), null, "missed"),
                        new LiftDay(4, "C", THURSDAY, null, "missed"),
                        new LiftDay(5, "D", MONDAY.plusDays(4), null, "missed")),
                new Sets(40, 10), new Climbing(0, 0, 0, 0, null), null, LocalDate.of(2027, 1, 11)));

        JsonNode week = json(tools.getWeek(null));
        JsonNode lifts = week.get("lifts");

        assertEquals("done", lifts.get(0).get("status").asString());
        assertEquals("missed", lifts.get(1).get("status").asString());
        assertEquals("upcoming", lifts.get(2).get("status").asString());
        assertEquals("upcoming", lifts.get(3).get("status").asString());
        assertEquals("2027-01-11", week.get("planStartDate").asString());
    }

    @Test
    void aBadWeekStartSaysWhatToFix() {
        assertError("weekStart must be a Monday. 2026-12-16 is a Wednesday, and its week starts on 2026-12-14.",
                tools.getWeek("2026-12-16"));
        assertError("weekStart must be a date like 2026-12-14", tools.getWeek("last week"));
        verifyNoInteractions(summaryService);
    }

    // ---------- get_recent_logs ----------

    @Test
    void theDefaultIs28DaysWithTodayIncluded() {
        JsonNode logs = json(tools.getRecentLogs(null));

        verify(workoutService).findInRange(LocalDate.of(2026, 11, 20), THURSDAY);
        assertEquals("2026-11-20", logs.get("from").asString());
        assertEquals("2026-12-17", logs.get("to").asString());
    }

    @Test
    void daysOutsideOneTo90AreRefused() {
        assertError("days must be between 1 and 90", tools.getRecentLogs(0));
        assertError("days must be between 1 and 90", tools.getRecentLogs(91));
        assertFalse(tools.getRecentLogs(1).isError());
        assertFalse(tools.getRecentLogs(90).isError());
    }

    @Test
    void climbsAreShortTexts() {
        ClimbSession session = new ClimbSession(THURSDAY, Gym.BROOKLINE, 90, "Fun");
        session.addClimb(new Climb(3, 1, true));
        session.addClimb(new Climb(4, 3, true));
        session.addClimb(new Climb(-1, 1, false));
        when(climbSessionService.findInRange(any(), any())).thenReturn(List.of(session));

        JsonNode climbs = json(tools.getRecentLogs(7)).get("climbing").get(0).get("climbs");

        assertEquals("[\"V3 flash\",\"V4 sent on attempt 3\",\"VB not sent, 1 attempt\"]", climbs.toString());
    }

    // ---------- errors ----------

    @Test
    void anUnexpectedErrorShowsNoDetails() {
        when(programService.getProgram()).thenThrow(new IllegalStateException("SELECT secret FROM somewhere"));

        assertError("Something went wrong on the server, so this didn't finish. The details are in its log.",
                tools.getProgram());
    }
}
