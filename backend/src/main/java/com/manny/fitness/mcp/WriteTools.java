package com.manny.fitness.mcp;

import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.dto.ProposalRequest;
import com.manny.fitness.dto.WeeklyCheckInRequest;
import com.manny.fitness.dto.WeeklyCheckInResponse;
import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.model.PlanChange;
import com.manny.fitness.model.ProposedBy;
import com.manny.fitness.service.ProgramService;
import com.manny.fitness.service.WeeklyCheckInService;
import com.manny.fitness.service.WorkoutService;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import jakarta.validation.Validator;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

// The two tools that save something. Neither can change the plan: there is no call to replaceDay or approve here.
@Component
public class WriteTools {

    private final ProgramService programService;
    private final WorkoutService workoutService;
    private final WeeklyCheckInService checkInService;
    private final Validator validator;
    private final ToolResults results;
    private final Clock clock;

    public WriteTools(ProgramService programService, WorkoutService workoutService,
                      WeeklyCheckInService checkInService, Validator validator, ToolResults results, Clock clock) {
        this.programService = programService;
        this.workoutService = workoutService;
        this.checkInService = checkInService;
        this.validator = validator;
        this.results = results;
        this.clock = clock;
    }

    @McpTool(name = "propose_program_day",
            description = "Proposes a new plan for one weekday. It doesn't change the plan: the user approves or rejects "
                    + "it in the app. Send the whole day, copied from get_program with your changes. Refused when it "
                    + "raises the weight or sets of an exercise with pain logged in the last 28 days.",
            annotations = @McpTool.McpAnnotations(title = "Propose a plan change", readOnlyHint = false,
                    destructiveHint = false, idempotentHint = false, openWorldHint = false))
    public CallToolResult proposeProgramDay(
            @McpToolParam(description = "1 is Monday, 7 is Sunday") Integer dayOfWeek,
            @McpToolParam(description = "The whole day after the change") PlanInput plan,
            @McpToolParam(description = "Why, in a sentence or two. The user reads it before deciding")
            String reason) {
        return results.answer(() -> propose(dayOfWeek, plan, reason));
    }

    // destructiveHint is true because a value that is sent replaces the saved one.
    @McpTool(name = "save_weekly_checkin",
            description = "Saves the weekly check-in: average weight, waist and notes. Send only what the user gave you. "
                    + "A field you leave out keeps its saved value, and one you send replaces it.",
            annotations = @McpTool.McpAnnotations(title = "Save weekly check-in", readOnlyHint = false,
                    destructiveHint = true, idempotentHint = true, openWorldHint = false))
    public CallToolResult saveWeeklyCheckin(
            @McpToolParam(description = "The Monday the week starts on, like 2026-12-14") String weekStart,
            @McpToolParam(description = "Average weight of the week in lb", required = false)
            BigDecimal averageWeightLbs,
            @McpToolParam(description = "Waist in inches", required = false) BigDecimal waistInches,
            @McpToolParam(description = "The user's own words", required = false) String notes) {
        return results.answer(() -> saveCheckIn(weekStart, averageWeightLbs, waistInches, notes));
    }

    private ProposalResult propose(Integer dayOfWeek, PlanInput plan, String reason) {
        if (dayOfWeek == null || dayOfWeek < 1 || dayOfWeek > 7) {
            throw new ToolInputException("dayOfWeek must be between 1 (Monday) and 7 (Sunday)");
        }
        if (plan == null) {
            throw new ToolInputException("plan is required");
        }
        if (ToolInputs.isBlank(reason)) {
            throw new ToolInputException("reason is required: say why you propose this change");
        }
        ProgramDayRequest current = programService.getProgram().stream()
                .filter(day -> day.getDayOfWeek().equals(dayOfWeek))
                .findFirst()
                .map(ProgramDayRequest::from)
                .orElse(null);
        ProposalRequest request = new ProposalRequest(dayOfWeek, plan.toRequest(current), reason.strip(),
                ProposedBy.CLAUDE);
        requireValid(request);

        List<String> changes = PlanDiff.between(current, request.plan());
        if (changes.isEmpty()) {
            throw new ToolInputException("This is the same as the current plan, so there is nothing to propose");
        }
        LocalDate today = LocalDate.now(clock);
        List<String> painProblems = PainGuard.problems(current, request.plan(),
                workoutService.findInRange(today.minusDays(PainGuard.RECENT_DAYS - 1), today));
        if (!painProblems.isEmpty()) {
            throw new ToolInputException(String.join(" ", painProblems));
        }

        // Asked before saving, so the new proposal isn't in the list.
        String waiting = programService.getProposals(ChangeStatus.PROPOSED).stream()
                .filter(proposal -> dayOfWeek.equals(proposal.getDayOfWeek()))
                .map(proposal -> "#" + proposal.getId())
                .collect(Collectors.joining(", "));
        PlanChange saved = programService.propose(request);
        return new ProposalResult(saved.getId(), saved.getStatus(), ToolInputs.weekday(dayOfWeek), changes,
                "Saved as a proposal. The plan hasn't changed. The user can approve or reject it in the app.",
                waiting.isEmpty() ? null : "This day already had a proposal waiting: " + waiting
                        + ". Once one is approved, the other can't be.");
    }

    private WeeklyCheckInResponse saveCheckIn(String weekStart, BigDecimal weight, BigDecimal waist, String notes) {
        if (ToolInputs.isBlank(weekStart)) {
            throw new ToolInputException("weekStart is required: the Monday the week starts on");
        }
        LocalDate monday = ToolInputs.parseMonday(weekStart);
        // Blank notes count as left out, so they can't erase saved ones.
        WeeklyCheckInRequest changes = new WeeklyCheckInRequest(weight, waist, ToolInputs.isBlank(notes) ? null : notes);
        if (weight == null && waist == null && changes.notes() == null) {
            throw new ToolInputException("Nothing to save: send averageWeightLbs, waistInches or notes");
        }
        requireValid(changes);
        return WeeklyCheckInResponse.from(checkInService.merge(monday, changes).checkIn());
    }

    // The controllers get this from @Valid. A tool calls the service directly, so it has to run the same rules itself.
    private void requireValid(Object request) {
        String problems = validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        if (!problems.isEmpty()) {
            throw new ToolInputException(problems);
        }
    }
}
