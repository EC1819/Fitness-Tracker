package com.manny.fitness.dto;

import java.time.LocalDate;
import java.util.List;

// The newest note or tags for one exercise. note is null when only tags were logged.
public record LastNoteRow(String exerciseName, LocalDate workoutDate, String note, List<String> tags) {
}
