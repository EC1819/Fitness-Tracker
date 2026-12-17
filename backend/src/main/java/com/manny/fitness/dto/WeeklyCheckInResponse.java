package com.manny.fitness.dto;

import com.manny.fitness.model.WeeklyCheckIn;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

// What PUT /api/check-ins/{weekStart} returns. It has no weightChange: that is computed by the weekly report.
public record WeeklyCheckInResponse(LocalDate weekStart, BigDecimal averageWeightLbs, BigDecimal waistInches,
                                    String notes, Instant createdAt, Instant updatedAt) {

    public static WeeklyCheckInResponse from(WeeklyCheckIn checkIn) {
        return new WeeklyCheckInResponse(checkIn.getWeekStart(), checkIn.getAverageWeightLbs(),
                checkIn.getWaistInches(), checkIn.getNotes(), checkIn.getCreatedAt(), checkIn.getUpdatedAt());
    }
}
