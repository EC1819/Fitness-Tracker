package com.manny.fitness.dto;

import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;

import java.time.LocalTime;
import java.util.List;

// The answer of GET /api/program/today: the same fields as ProgramDayResponse, with the same names and meaning, plus
// done. done is null on a rest day; for a lift day it only counts current training (see TrainingHistoryService.isDone).
// A separate record so GET /api/program, which lists every day without a date, doesn't get a done field.
public record ProgramTodayResponse(Long id, Integer dayOfWeek, SessionType sessionType, String name, String location,
                                   LocalTime startTime, List<PlannedExerciseResponse> exercises, Boolean done) {

    public static ProgramTodayResponse from(ProgramDay day, Boolean done) {
        ProgramDayResponse plan = ProgramDayResponse.from(day);
        return new ProgramTodayResponse(plan.id(), plan.dayOfWeek(), plan.sessionType(), plan.name(), plan.location(),
                plan.startTime(), plan.exercises(), done);
    }
}
