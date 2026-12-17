package com.manny.fitness.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;

// The body of PUT /api/check-ins/{weekStart}. Everything is optional, so @NotNull is not used.
// Bean Validation treats null as valid for @DecimalMin and @Digits, so these rules only run on a value that was sent.
// @Digits matches the database column NUMERIC(5,2): at most 3 digits before the point and 2 after. Without it,
// a weight of 1000 or 179.256 would reach PostgreSQL and fail or be rounded there instead of giving a clear 400.
public record WeeklyCheckInRequest(
        @DecimalMin(value = "0", inclusive = false, message = "must be greater than 0")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 digits before and 2 after the decimal point")
        BigDecimal averageWeightLbs,

        @DecimalMin(value = "0", inclusive = false, message = "must be greater than 0")
        @Digits(integer = 3, fraction = 2, message = "must have at most 3 digits before and 2 after the decimal point")
        BigDecimal waistInches,

        String notes) {
}
