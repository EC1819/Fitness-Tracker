package com.manny.fitness.dto;

import com.manny.fitness.model.WorkoutSource;

import java.math.BigDecimal;
import java.time.LocalDate;

// The best set logged for one exercise in the asked scope: the heaviest weight, then the most reps, then the latest
// date. source is APP or IMPORT: where the workout that set came from.
public record BestSetRow(String exerciseName, BigDecimal weightLbs, int reps, LocalDate workoutDate,
                         WorkoutSource source) {
}
