package com.manny.fitness.dto;

import com.manny.fitness.model.ClimbSession;
import com.manny.fitness.model.Gym;

import java.time.LocalDate;
import java.util.List;

public record ClimbSessionResponse(Long id, LocalDate sessionDate, Gym gym, Integer durationMinutes, String notes,
                                   List<ClimbResponse> climbs) {

    public static ClimbSessionResponse from(ClimbSession session) {
        List<ClimbResponse> climbResponses = session.getClimbs().stream().map(ClimbResponse::from).toList();
        return new ClimbSessionResponse(session.getId(), session.getSessionDate(), session.getGym(),
                session.getDurationMinutes(), session.getNotes(), climbResponses);
    }
}
