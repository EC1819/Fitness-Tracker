package com.manny.fitness.dto;

import com.manny.fitness.model.ChangeReason;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.ExerciseStatus;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.WorkoutExercise;

import java.util.List;

// plannedExerciseId becomes null once that day's plan is edited. plannedExerciseName stays. Both are null for extras.
public record WorkoutExerciseResponse(Long id, Integer position, String exerciseName, Long plannedExerciseId,
                                      String plannedExerciseName, ExerciseStatus status, ChangeReason changeReason,
                                      String note, List<String> tags, List<ExerciseSetResponse> sets) {

    public static WorkoutExerciseResponse from(WorkoutExercise exercise, List<ExerciseSet> sets) {
        PlannedExercise planned = exercise.getPlannedExercise();
        return new WorkoutExerciseResponse(exercise.getId(), exercise.getPosition(), exercise.getExerciseName(),
                planned == null ? null : planned.getId(), exercise.getPlannedExerciseName(), exercise.getStatus(),
                exercise.getChangeReason(), exercise.getNote(), List.copyOf(exercise.getTags()),
                sets.stream().map(ExerciseSetResponse::from).toList());
    }
}
