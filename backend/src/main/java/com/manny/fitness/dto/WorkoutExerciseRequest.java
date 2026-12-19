package com.manny.fitness.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.manny.fitness.model.ChangeReason;
import com.manny.fitness.model.ExerciseStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

// One exercise inside the POST /api/workouts body, done or skipped.
// position is a SMALLINT in the database, hence the maximum.
public record WorkoutExerciseRequest(@NotNull @Positive @Max(32767) Integer position,
                                     @NotBlank @Size(max = 100) String exerciseName,
                                     Long plannedExerciseId,
                                     @NotNull ExerciseStatus status,
                                     ChangeReason changeReason,
                                     String note,
                                     List<@NotNull @Pattern(regexp = ALLOWED_TAGS, message = "is not a known tag") String> tags,
                                     List<@NotNull @Valid WorkoutSetRequest> sets) {

    // The same list as the CHECK on workout_exercises.tags, so a wrong tag is a clear 400 and not a database error.
    static final String ALLOWED_TAGS = "wrist_wraps|belt|straps|sleeves|chalk|felt_strong|felt_off"
            + "|pain:(wrist|elbow|shoulder|low_back|knee|finger|other)";

    // Missing lists become empty ones, so nobody has to check for null.
    public WorkoutExerciseRequest {
        tags = tags == null ? List.of() : tags;
        sets = sets == null ? List.of() : sets;
    }

    // A missing status is left to @NotNull above.
    @JsonIgnore
    @AssertTrue(message = "a DONE exercise needs at least one set and a SKIPPED one must have none")
    public boolean isSetCountValid() {
        return status == null || (status == ExerciseStatus.DONE) != sets.isEmpty();
    }
}
