package com.manny.fitness.dto;

import com.manny.fitness.model.Gym;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.util.List;

// The body of POST /api/climb-sessions: a session and all its climbs in one request.
// sessionDate is required because the client always sends the date; the server's clock is never used.
// durationMinutes and notes are optional. A session with zero climbs is allowed: climbs may be [] or left out.
public record ClimbSessionRequest(@NotNull LocalDate sessionDate,
                                  @NotNull Gym gym,
                                  @Positive Integer durationMinutes,
                                  String notes,
                                  List<@NotNull @Valid ClimbRequest> climbs) {

    // A missing "climbs" becomes an empty list, so the service never has to check for null.
    public ClimbSessionRequest {
        if (climbs == null) {
            climbs = List.of();
        }
    }
}
