package com.manny.fitness.mcp;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.manny.fitness.model.SessionType;

import java.time.LocalDate;
import java.util.List;

// The answer of get_today. NON_EMPTY leaves out nulls and empty lists, which keeps the answer short for Claude.
// message is only there when nothing is planned. done is left out on a rest day, and only counts current training.
// planStartDate is always there: the first day of the plan, when counting starts.
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record TodayView(LocalDate date, String weekday, String message, SessionType sessionType, String name,
                        String location, String startTime, Boolean done, List<Exercise> exercises,
                        LocalDate planStartDate) {

    // reps "6–10", rir "1–2", startWeight "135 lb"
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Exercise(int position, String exerciseName, int sets, String reps, String rir, String startWeight,
                           List<String> alternatives, String pinnedNote, LastTime lastTime) {
    }

    // The newest current-training session of this exercise that has a note or tags.
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record LastTime(LocalDate date, String note, List<String> tags) {
    }
}
