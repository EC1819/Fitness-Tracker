package com.manny.fitness.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

// programDayId is optional: the planned day this workout came from. Left out, the workout is not linked to the plan.
// clientId is optional: an id the phone makes up for this workout, so sending it twice saves it once.
// Send either sets (the old, flat form) or exercises (the new form), never both.
@ValidWorkoutForm
public record WorkoutRequest(UUID clientId,
                             @NotNull LocalDate workoutDate,
                             Long programDayId,
                             Instant startedAt,
                             Instant finishedAt,
                             String notes,
                             List<@NotNull @Valid ExerciseSetRequest> sets,
                             List<@NotNull @Valid WorkoutExerciseRequest> exercises) {

    public WorkoutRequest {
        sets = sets == null ? List.of() : sets;
        exercises = exercises == null ? List.of() : exercises;
    }

    @JsonIgnore
    @AssertTrue(message = "finishedAt must not be before startedAt")
    public boolean isTimeRangeValid() {
        return startedAt == null || finishedAt == null || !finishedAt.isBefore(startedAt);
    }

    // A missing position is left to @NotNull on the exercise.
    @JsonIgnore
    @AssertTrue(message = "each exercise needs a different position")
    public boolean isPositionsUnique() {
        List<Integer> positions = exercises.stream()
                .filter(Objects::nonNull)
                .map(WorkoutExerciseRequest::position)
                .filter(Objects::nonNull)
                .toList();
        return positions.size() == positions.stream().distinct().count();
    }
}
