package com.manny.fitness.mcp;

import com.manny.fitness.dto.LastNoteRow;
import com.manny.fitness.dto.PinnedNoteResponse;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.dto.WeeklySummaryResponse;
import com.manny.fitness.dto.WeeklySummaryResponse.LiftDay;
import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.model.PlanChange;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.service.ClimbSessionService;
import com.manny.fitness.service.CurrentTraining;
import com.manny.fitness.service.ExerciseNames;
import com.manny.fitness.service.ExerciseNoteService;
import com.manny.fitness.service.HistoryScope;
import com.manny.fitness.service.ProgramService;
import com.manny.fitness.service.TrainingHistoryService;
import com.manny.fitness.service.WeeklySummaryService;
import com.manny.fitness.service.WorkoutService;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// The tools that only look. Spring AI finds the @McpTool methods and offers them to Claude. The descriptions are for
// Claude: they are how it decides which tool to call. readOnlyHint tells it (and me) that a call changes nothing.
@Component
public class ReadTools {

    private static final int DEFAULT_DAYS = 28;
    private static final int MAX_DAYS = 90;

    private final ProgramService programService;
    private final WorkoutService workoutService;
    private final ClimbSessionService climbSessionService;
    private final ExerciseNoteService noteService;
    private final WeeklySummaryService summaryService;
    private final TrainingHistoryService history;
    private final CurrentTraining currentTraining;
    private final ToolResults results;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public ReadTools(ProgramService programService, WorkoutService workoutService,
                     ClimbSessionService climbSessionService, ExerciseNoteService noteService,
                     WeeklySummaryService summaryService, TrainingHistoryService history,
                     CurrentTraining currentTraining, ToolResults results, JsonMapper jsonMapper, Clock clock) {
        this.programService = programService;
        this.workoutService = workoutService;
        this.climbSessionService = climbSessionService;
        this.noteService = noteService;
        this.summaryService = summaryService;
        this.history = history;
        this.currentTraining = currentTraining;
        this.results = results;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @McpTool(name = "get_today",
            description = "Today's planned session: type, name, place, time and whether it's done. done only counts "
                    + "current training: a lift day is done when a workout logged in the app on or after "
                    + "planStartDate is linked to it; imported history and earlier workouts never make it done. "
                    + "planStartDate is the first day of the plan, when counting starts. Each exercise has its target, "
                    + "alternatives, pinned note, and lastTime: the note and tags from the last current-training "
                    + "session (in the app, on or after planStartDate) that had any. For older history, imported "
                    + "workouts included, use get_recent_logs.",
            annotations = @McpTool.McpAnnotations(title = "Today's plan", readOnlyHint = true, destructiveHint = false,
                    idempotentHint = true, openWorldHint = false))
    public CallToolResult getToday() {
        return results.answer(() -> {
            LocalDate today = LocalDate.now(clock);
            return programService.getDayFor(today)
                    .map(day -> todayView(today, day))
                    .orElseGet(() -> new TodayView(today, ToolInputs.weekday(today.getDayOfWeek().getValue()),
                            "Nothing is planned for this weekday.", null, null, null, null, null, List.of(),
                            currentTraining.planStart()));
        });
    }

    @McpTool(name = "get_week",
            description = "Weekly report, Monday to Sunday: each planned lift day (done, missed or upcoming), planned and "
                    + "done sets, climbing totals and the weekly check-in. Lifting only counts from planStartDate on: "
                    + "earlier lift days are not listed, and imported history never counts. hardestSend is a grade "
                    + "number: -1 is VB, 0 is V0. checkIn is null when there is none. otherWorkouts lists the week's "
                    + "workouts that make no plan day done: those not linked to a plan day, and linked ones that are "
                    + "imported or from before planStartDate. Each has id, date, source, exerciseCount, setCount and "
                    + "countsTowardSets: true means it is current training (logged in the app on or after "
                    + "planStartDate) and its sets are already in the done sets; false means imported or earlier "
                    + "history that counts nowhere. otherWorkouts never changes done, missed, upcoming or the sets.",
            annotations = @McpTool.McpAnnotations(title = "Weekly report", readOnlyHint = true,
                    destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public CallToolResult getWeek(
            @McpToolParam(description = "The Monday the week starts on, like 2026-12-14. Left out means this week",
                    required = false) String weekStart) {
        return results.answer(() -> {
            LocalDate today = LocalDate.now(clock);
            LocalDate monday = ToolInputs.isBlank(weekStart)
                    ? ToolInputs.mondayOf(today) : ToolInputs.parseMonday(weekStart);
            return withUpcoming(summaryService.getSummary(monday), today);
        });
    }

    @McpTool(name = "get_recent_logs",
            description = "What was really logged, newest first. Workouts have their exercises with sets (weight × reps, "
                    + "reps left), swaps (planned → performed), skips, reasons, notes and tags. Climbing sessions have "
                    + "every climb. Each workout has a source: APP was logged in the app; IMPORT is older history "
                    + "from the training log, from before the app, and never counts toward adherence. App workouts "
                    + "dated before planStartDate (see get_week) don't count either. Ignore a single EQUIPMENT_BUSY "
                    + "swap. Only if the same swap happens in about 3 of the last 4 sessions may you propose making "
                    + "it the plan.",
            annotations = @McpTool.McpAnnotations(title = "Recent logs", readOnlyHint = true, destructiveHint = false,
                    idempotentHint = true, openWorldHint = false))
    public CallToolResult getRecentLogs(
            @McpToolParam(description = "How many days back, today included: 1 to 90. Left out means 28",
                    required = false) Integer days) {
        return results.answer(() -> {
            int count = days == null ? DEFAULT_DAYS : days;
            if (count < 1 || count > MAX_DAYS) {
                throw new ToolInputException("days must be between 1 and " + MAX_DAYS);
            }
            LocalDate today = LocalDate.now(clock);
            LocalDate from = today.minusDays(count - 1);
            return new RecentLogsView(from, today,
                    workoutService.findInRange(from, today).stream()
                            .map(RecentLogsView.LoggedWorkout::from).toList(),
                    climbSessionService.findInRange(from, today).stream()
                            .map(RecentLogsView.LoggedClimbing::from).toList());
        });
    }

    @McpTool(name = "get_program",
            description = "The whole weekly plan, and the proposals still waiting for the user's decision. Call this "
                    + "before propose_program_day: copy a day's plan from here, and don't propose a change that is "
                    + "already waiting.",
            annotations = @McpTool.McpAnnotations(title = "Training plan", readOnlyHint = true,
                    destructiveHint = false, idempotentHint = true, openWorldHint = false))
    public CallToolResult getProgram() {
        return results.answer(() -> new ProgramView(
                programService.getProgram().stream()
                        .map(day -> new ProgramView.Day(day.getDayOfWeek(), ToolInputs.weekday(day.getDayOfWeek()),
                                PlanInput.from(ProgramDayRequest.from(day))))
                        .toList(),
                programService.getProposals(ChangeStatus.PROPOSED).stream().map(this::pendingProposal).toList()));
    }

    private TodayView todayView(LocalDate today, ProgramDay day) {
        Map<String, PinnedNoteResponse> pinned = byExercise(noteService.pinnedNotes(), PinnedNoteResponse::exerciseName);
        // The same scope as the workout logger's "Last time" line: only current training.
        Map<String, LastNoteRow> last = byExercise(noteService.lastNotes(HistoryScope.CURRENT),
                LastNoteRow::exerciseName);
        List<TodayView.Exercise> exercises = day.getExercises().stream()
                .map(exercise -> {
                    String key = ExerciseNames.key(exercise.getExerciseName());
                    return todayExercise(exercise, pinned.get(key), last.get(key));
                })
                .toList();
        return new TodayView(today, ToolInputs.weekday(day.getDayOfWeek()), null, day.getSessionType(), day.getName(),
                day.getLocation(), day.getStartTime() == null ? null : day.getStartTime().toString(),
                history.isDone(today, day), exercises, currentTraining.planStart());
    }

    private static TodayView.Exercise todayExercise(PlannedExercise exercise, PinnedNoteResponse pinned,
                                                    LastNoteRow last) {
        return new TodayView.Exercise(exercise.getPosition(), exercise.getExerciseName(), exercise.getSets(),
                PlanDiff.range(exercise.getRepMin(), exercise.getRepMax()),
                PlanDiff.range(exercise.getRirMin(), exercise.getRirMax()),
                exercise.getStartWeightLbs() == null ? null : PlanDiff.weight(exercise.getStartWeightLbs()),
                List.copyOf(exercise.getAlternatives()),
                pinned == null ? null : pinned.note(),
                last == null ? null : new TodayView.LastTime(last.workoutDate(), last.note(), last.tags()));
    }

    // The report says "missed" for every lift without a workout, even one that is still to come. Days before the plan
    // start date are not in the report at all, so they are never relabelled.
    private static WeeklySummaryResponse withUpcoming(WeeklySummaryResponse report, LocalDate today) {
        List<LiftDay> lifts = report.lifts().stream()
                .map(lift -> lift.status().equals("missed") && !lift.plannedDate().isBefore(today)
                        ? new LiftDay(lift.dayOfWeek(), lift.name(), lift.plannedDate(), null, "upcoming")
                        : lift)
                .toList();
        return new WeeklySummaryResponse(report.weekStart(), report.weekEnd(), lifts, report.sets(),
                report.climbing(), report.checkIn(), report.planStartDate(), report.otherWorkouts());
    }

    private ProgramView.PendingProposal pendingProposal(PlanChange proposal) {
        return new ProgramView.PendingProposal(proposal.getId(), proposal.getDayOfWeek(),
                ToolInputs.weekday(proposal.getDayOfWeek()), proposal.getProposedBy(),
                LocalDate.ofInstant(proposal.getCreatedAt(), clock.getZone()), proposal.getChangeReason(),
                PlanDiff.between(readPlan(proposal.getPreviousPlan()), readPlan(proposal.getNewPlan())));
    }

    // null when the day didn't exist before the proposal.
    private ProgramDayRequest readPlan(JsonNode plan) {
        return plan == null || plan.isNull() ? null : jsonMapper.treeToValue(plan, ProgramDayRequest.class);
    }

    // Notes are matched by name, ignoring case and extra spaces.
    private static <T> Map<String, T> byExercise(List<T> notes, Function<T, String> name) {
        return notes.stream().collect(Collectors.toMap(note -> ExerciseNames.key(name.apply(note)),
                Function.identity(), (first, second) -> first));
    }
}
