package com.manny.fitness.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

// The best set ever logged for one exercise: the heaviest weight, then the most reps, then the latest date.
public record BestSetRow(String exerciseName, BigDecimal weightLbs, int reps, LocalDate workoutDate) {
}
