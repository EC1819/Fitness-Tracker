package com.manny.fitness.dto;

import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.Workout;
import com.manny.fitness.model.WorkoutSource;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

// programDayId is null when the workout isn't linked to a planned day, or that day was deleted later.
// sets is every set in one flat list. exercises has the same sets again, inside their exercise.
// source is APP for every workout saved through the API, IMPORT for imported history.
public record WorkoutResponse(Long id, LocalDate workoutDate, Long programDayId, String notes,
                              List<ExerciseSetResponse> sets, Instant startedAt, Instant finishedAt,
                              List<WorkoutExerciseResponse> exercises, WorkoutSource source) {

    public static WorkoutResponse from(Workout workout) {
        List<ExerciseSetResponse> setResponses = workout.getSets().stream().map(ExerciseSetResponse::from).toList();
        List<WorkoutExerciseResponse> exerciseResponses = workout.getExercises().stream()
                .map(exercise -> {
                    List<ExerciseSet> own = workout.getSets().stream()
                            .filter(set -> set.getWorkoutExercise() == exercise)
                            .toList();
                    return WorkoutExerciseResponse.from(exercise, own);
                })
                .toList();
        ProgramDay day = workout.getProgramDay();
        return new WorkoutResponse(workout.getId(), workout.getWorkoutDate(), day == null ? null : day.getId(),
                workout.getNotes(), setResponses, workout.getStartedAt(), workout.getFinishedAt(), exerciseResponses,
                workout.getSource());
    }
}
