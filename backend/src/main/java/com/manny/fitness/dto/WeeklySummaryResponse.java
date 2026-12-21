package com.manny.fitness.dto;

import com.manny.fitness.model.WorkoutSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// A read-only report built from SQL, so these are plain records and not JPA entities.
// The nested records keep the four report sections together in one response.
// planStartDate is the first day of the plan (app.plan-start-date). Lifts and sets only count from that day on.
// otherWorkouts: the week's workouts that make no plan day done (see OtherWorkout). Only shown, never counted again.
public record WeeklySummaryResponse(LocalDate weekStart, LocalDate weekEnd, List<LiftDay> lifts, Sets sets,
                                    Climbing climbing, CheckIn checkIn, LocalDate planStartDate,
                                    List<OtherWorkout> otherWorkouts) {

    // One planned lift day on or after the plan start date. workoutDate is null when status is "missed".
    public record LiftDay(int dayOfWeek, String name, LocalDate plannedDate, LocalDate workoutDate, String status) {
    }

    public record Sets(long plannedSets, long doneSets) {
    }

    // A workout without a plan day, or a linked one that isn't current training (IMPORT, or before the plan start).
    // countsTowardSets is true for current training: its sets are already in doneSets (an extra session after the
    // start date). false for IMPORT and pre-start workouts, which count nowhere. No notes on purpose.
    public record OtherWorkout(long id, LocalDate date, WorkoutSource source, long exerciseCount, long setCount,
                               boolean countsTowardSets) {
    }

    // hardestSend is a grade number (VB = -1, V0 = 0, ...) and is null when nothing was sent.
    public record Climbing(long sessions, long climbs, long sends, long flashes, Integer hardestSend) {
    }

    // weightChange is null when there is no check-in exactly one week earlier, or a weight is missing.
    // The weight and waist are also null if they were left out of the check-in.
    public record CheckIn(LocalDate weekStart, BigDecimal averageWeightLbs, BigDecimal waistInches, String notes,
                          BigDecimal weightChange) {
    }
}
