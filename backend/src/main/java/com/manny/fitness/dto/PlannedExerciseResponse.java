package com.manny.fitness.dto;

import com.manny.fitness.model.PlannedExercise;

import java.math.BigDecimal;
import java.util.List;

public record PlannedExerciseResponse(Long id, Integer position, String exerciseName, Integer sets, Integer repMin,
                                      Integer repMax, Integer rirMin, Integer rirMax, BigDecimal startWeightLbs,
                                      List<String> alternatives) {

    public static PlannedExerciseResponse from(PlannedExercise exercise) {
        return new PlannedExerciseResponse(exercise.getId(), exercise.getPosition(), exercise.getExerciseName(),
                exercise.getSets(), exercise.getRepMin(), exercise.getRepMax(), exercise.getRirMin(),
                exercise.getRirMax(), exercise.getStartWeightLbs(), List.copyOf(exercise.getAlternatives()));
    }
}
