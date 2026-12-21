package com.manny.fitness.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// A read-only report built from SQL, so these are plain records and not JPA entities.
// The nested records keep the four report sections together in one response.
// planStartDate is the first day of the plan (app.plan-start-date). Lifts and sets only count from that day on.
public record WeeklySummaryResponse(LocalDate weekStart, LocalDate weekEnd, List<LiftDay> lifts, Sets sets,
                                    Climbing climbing, CheckIn checkIn, LocalDate planStartDate) {

    // One planned lift day on or after the plan start date. workoutDate is null when status is "missed".
    public record LiftDay(int dayOfWeek, String name, LocalDate plannedDate, LocalDate workoutDate, String status) {
    }

    public record Sets(long plannedSets, long doneSets) {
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
