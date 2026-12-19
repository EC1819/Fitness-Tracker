package com.manny.fitness.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.service.ExerciseNames;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public record PlannedExerciseRequest(@NotNull @Positive Integer position,
                                     @NotBlank @Size(max = 100) String exerciseName,
                                     @NotNull @Positive Integer sets,
                                     @NotNull @Positive Integer repMin,
                                     @NotNull Integer repMax,
                                     @NotNull @PositiveOrZero Integer rirMin,
                                     @NotNull Integer rirMax,
                                     @PositiveOrZero @Digits(integer = 4, fraction = 2) BigDecimal startWeightLbs,
                                     @Size(max = 5) List<@NotBlank @Size(max = 100) String> alternatives) {

    // Missing alternatives mean none. Plan snapshots from before V4 don't have the field, so without this every
    // older proposal would look different from the current plan and be refused as stale (409).
    public PlannedExerciseRequest {
        alternatives = alternatives == null ? List.of() : alternatives;
    }

    // An exercise without alternatives.
    public PlannedExerciseRequest(Integer position, String exerciseName, Integer sets, Integer repMin, Integer repMax,
                                  Integer rirMin, Integer rirMax, BigDecimal startWeightLbs) {
        this(position, exerciseName, sets, repMin, repMax, rirMin, rirMax, startWeightLbs, List.of());
    }

    public static PlannedExerciseRequest from(PlannedExercise exercise) {
        return new PlannedExerciseRequest(exercise.getPosition(), exercise.getExerciseName(), exercise.getSets(),
                exercise.getRepMin(), exercise.getRepMax(), exercise.getRirMin(), exercise.getRirMax(),
                exercise.getStartWeightLbs(), List.copyOf(exercise.getAlternatives()));
    }

    // Weights are compared by value with compareTo, because BigDecimal.equals says 70.0 and 70.00
    // differ. Every other field, alternatives included, is compared by the record's own equals.
    boolean isSameExerciseAs(PlannedExerciseRequest other) {
        boolean sameWeight = startWeightLbs == null || other.startWeightLbs == null
                ? startWeightLbs == other.startWeightLbs
                : startWeightLbs.compareTo(other.startWeightLbs) == 0;
        return sameWeight && withoutWeight().equals(other.withoutWeight());
    }

    private PlannedExerciseRequest withoutWeight() {
        return new PlannedExerciseRequest(position, exerciseName, sets, repMin, repMax, rirMin, rirMax, null,
                alternatives);
    }

    // The checks below compare two fields. A missing value is left to @NotNull above.
    // @JsonIgnore keeps them out of the JSON snapshots.
    @JsonIgnore
    @AssertTrue(message = "repMax must be greater than or equal to repMin")
    public boolean isRepRangeValid() {
        return repMin == null || repMax == null || repMax >= repMin;
    }

    @JsonIgnore
    @AssertTrue(message = "an alternative can't be the exercise itself")
    public boolean isAlternativesDifferent() {
        return exerciseName == null || alternatives.stream()
                .filter(Objects::nonNull)
                .noneMatch(name -> ExerciseNames.key(name).equals(ExerciseNames.key(exerciseName)));
    }

    @JsonIgnore
    @AssertTrue(message = "rirMax must be greater than or equal to rirMin")
    public boolean isRirRangeValid() {
        return rirMin == null || rirMax == null || rirMax >= rirMin;
    }
}
