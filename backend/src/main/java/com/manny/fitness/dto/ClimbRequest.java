package com.manny.fitness.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// One climb inside the POST /api/climb-sessions body. The ranges match the CHECK constraints on the climbs table,
// so a bad value is a clear 400 here and never a database error.
// sent is a Boolean (the object type), not a primitive boolean, on purpose: Jackson 3 (Spring Boot 4) rejects a
// missing value for a primitive with a 400. As an object it can be null, and the constructor below turns a missing
// "sent" into false, the same as the column default (FALSE). So sent() is never null.
public record ClimbRequest(@NotNull @Min(-1) @Max(17) Integer grade,
                           @NotNull @Min(1) Integer attempts,
                           Boolean sent) {

    public ClimbRequest {
        if (sent == null) {
            sent = false;
        }
    }
}
