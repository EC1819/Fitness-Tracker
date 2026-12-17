package com.manny.fitness.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.manny.fitness.model.PlannedExercise;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PlannedExerciseRequest(@NotNull @Positive Integer position,
                                     @NotBlank @Size(max = 100) String exerciseName,
                                     @NotNull @Positive Integer sets,
                                     @NotNull @Positive Integer repMin,
                                     @NotNull Integer repMax,
                                     @NotNull @PositiveOrZero Integer rirMin,
                                     @NotNull Integer rirMax,
                                     @PositiveOrZero @Digits(integer = 4, fraction = 2) BigDecimal startWeightLbs) {

    public static PlannedExerciseRequest from(PlannedExercise exercise) {
        return new PlannedExerciseRequest(exercise.getPosition(), exercise.getExerciseName(), exercise.getSets(),
                exercise.getRepMin(), exercise.getRepMax(), exercise.getRirMin(), exercise.getRirMax(),
                exercise.getStartWeightLbs());
    }

    // The checks below compare two fields. A missing value is left to @NotNull above.
    // @JsonIgnore keeps them out of the JSON snapshots.
    @JsonIgnore
    @AssertTrue(message = "repMax must be greater than or equal to repMin")
    public boolean isRepRangeValid() {
        return repMin == null || repMax == null || repMax >= repMin;
    }

    @JsonIgnore
    @AssertTrue(message = "rirMax must be greater than or equal to rirMin")
    public boolean isRirRangeValid() {
        return rirMin == null || rirMax == null || rirMax >= rirMin;
    }
}
