package com.manny.fitness.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

// The body of PUT /api/program/days/{dayOfWeek}, and also the shape of the plan_changes snapshots.
public record ProgramDayRequest(@NotNull SessionType sessionType,
                                @NotBlank @Size(max = 100) String name,
                                @Size(max = 100) String location,
                                LocalTime startTime,
                                @NotNull List<@NotNull @Valid PlannedExerciseRequest> exercises) {

    public static ProgramDayRequest from(ProgramDay day) {
        List<PlannedExerciseRequest> exerciseRequests =
                day.getExercises().stream().map(PlannedExerciseRequest::from).toList();
        return new ProgramDayRequest(day.getSessionType(), day.getName(), day.getLocation(), day.getStartTime(),
                exerciseRequests);
    }

    @JsonIgnore
    @AssertTrue(message = "each exercise needs a different position")
    public boolean isPositionsUnique() {
        if (exercises == null) {
            return true;
        }
        List<Integer> positions = exercises.stream()
                .filter(Objects::nonNull)
                .map(PlannedExerciseRequest::position)
                .filter(Objects::nonNull)
                .toList();
        return positions.size() == positions.stream().distinct().count();
    }
}
