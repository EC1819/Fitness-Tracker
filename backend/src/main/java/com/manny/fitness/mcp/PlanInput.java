package com.manny.fitness.mcp;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.model.SessionType;
import org.springframework.ai.mcp.annotation.McpToolParam;

import java.math.BigDecimal;
import java.util.List;

// One day's plan as Claude sees it: get_program returns this shape and propose_program_day takes it back.
// It's separate from ProgramDayRequest because the descriptions and the required marks here become the tool's schema,
// which is what tells Claude how to fill it in. The real rules are still checked on ProgramDayRequest.
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PlanInput(
        @McpToolParam(description = "LIFT, CLIMB or REST") SessionType sessionType,
        @McpToolParam(description = "Name of the day, at most 100 characters") String name,
        @McpToolParam(description = "Place. Left out means none", required = false) String location,
        @McpToolParam(description = "24-hour time like 17:15. Left out means none", required = false) String startTime,
        @McpToolParam(description = "Every exercise of the day, not only the changed ones. [] for none")
        List<Exercise> exercises) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Exercise(
            @McpToolParam(description = "Place in the day, from 1. Different for each exercise") Integer position,
            @McpToolParam(description = "At most 100 characters") String exerciseName,
            @McpToolParam(description = "Number of sets") Integer sets,
            @McpToolParam(description = "Lowest number of reps") Integer repMin,
            @McpToolParam(description = "Highest number of reps") Integer repMax,
            @McpToolParam(description = "Lowest reps in reserve") Integer rirMin,
            @McpToolParam(description = "Highest reps in reserve") Integer rirMax,
            @McpToolParam(description = "Start weight in lb. Left out means none", required = false)
            BigDecimal startWeightLbs,
            @McpToolParam(description = "Up to 5 exercises that can replace it. Left out keeps the current ones, "
                    + "[] removes them", required = false)
            List<String> alternatives) {

        static Exercise from(PlannedExerciseRequest exercise) {
            return new Exercise(exercise.position(), exercise.exerciseName(), exercise.sets(), exercise.repMin(),
                    exercise.repMax(), exercise.rirMin(), exercise.rirMax(), exercise.startWeightLbs(),
                    exercise.alternatives());
        }
    }

    static PlanInput from(ProgramDayRequest plan) {
        return new PlanInput(plan.sessionType(), plan.name(), plan.location(),
                plan.startTime() == null ? null : plan.startTime().toString(),
                plan.exercises().stream().map(Exercise::from).toList());
    }

    // current is today's version of the same day, or null when nothing is planned on it yet.
    ProgramDayRequest toRequest(ProgramDayRequest current) {
        List<PlannedExerciseRequest> requests = exercises == null ? null : exercises.stream()
                .map(exercise -> exercise == null ? null : toRequest(exercise, current))
                .toList();
        return new ProgramDayRequest(sessionType, name, ToolInputs.isBlank(location) ? null : location,
                ToolInputs.parseStartTime(startTime), requests);
    }

    private static PlannedExerciseRequest toRequest(Exercise exercise, ProgramDayRequest current) {
        List<String> alternatives = exercise.alternatives() == null
                ? currentAlternatives(exercise.exerciseName(), current)
                : exercise.alternatives();
        return new PlannedExerciseRequest(exercise.position(), exercise.exerciseName(), exercise.sets(),
                exercise.repMin(), exercise.repMax(), exercise.rirMin(), exercise.rirMax(), exercise.startWeightLbs(),
                alternatives);
    }

    // Without this, forgetting the field would propose deleting the alternatives.
    private static List<String> currentAlternatives(String exerciseName, ProgramDayRequest current) {
        if (current == null || exerciseName == null) {
            return List.of();
        }
        return PlanDiff.sameExercise(current, exerciseName)
                .map(PlannedExerciseRequest::alternatives)
                .findFirst()
                .orElse(List.of());
    }
}
