package com.manny.fitness.dto;

import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;

import java.time.LocalTime;
import java.util.List;

public record ProgramDayResponse(Long id, Integer dayOfWeek, SessionType sessionType, String name, String location,
                                 LocalTime startTime, List<PlannedExerciseResponse> exercises) {

    public static ProgramDayResponse from(ProgramDay day) {
        List<PlannedExerciseResponse> exerciseResponses =
                day.getExercises().stream().map(PlannedExerciseResponse::from).toList();
        return new ProgramDayResponse(day.getId(), day.getDayOfWeek(), day.getSessionType(), day.getName(),
                day.getLocation(), day.getStartTime(), exerciseResponses);
    }
}
