package com.manny.fitness.dto;

import com.manny.fitness.model.Climb;

public record ClimbResponse(Long id, Integer grade, Integer attempts, boolean sent) {

    public static ClimbResponse from(Climb climb) {
        return new ClimbResponse(climb.getId(), climb.getGrade(), climb.getAttempts(), climb.isSent());
    }
}
