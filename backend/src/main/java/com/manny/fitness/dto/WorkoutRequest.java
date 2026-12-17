package com.manny.fitness.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

// programDayId is optional: the planned day this workout came from. Left out, the workout is not linked to the plan.
public record WorkoutRequest(@NotNull LocalDate workoutDate,
                              Long programDayId,
                              String notes,
                              @NotEmpty @Valid List<ExerciseSetRequest> sets) {
}
