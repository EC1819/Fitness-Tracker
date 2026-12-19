package com.manny.fitness.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

// One set inside an exercise. It has no exerciseName: the exercise around it has the name.
public record WorkoutSetRequest(@NotNull @Positive Integer setNumber,
                                @NotNull @Positive Integer reps,
                                @NotNull @PositiveOrZero @Digits(integer = 4, fraction = 2) BigDecimal weightLbs,
                                @PositiveOrZero Integer repsLeft) {
}
