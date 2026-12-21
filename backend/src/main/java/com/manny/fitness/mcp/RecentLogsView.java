package com.manny.fitness.mcp;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.manny.fitness.dto.ClimbResponse;
import com.manny.fitness.dto.ClimbSessionResponse;
import com.manny.fitness.dto.ExerciseSetResponse;
import com.manny.fitness.dto.WorkoutExerciseResponse;
import com.manny.fitness.dto.WorkoutResponse;
import com.manny.fitness.model.ChangeReason;
import com.manny.fitness.model.ClimbSession;
import com.manny.fitness.model.ExerciseStatus;
import com.manny.fitness.model.Gym;
import com.manny.fitness.model.Workout;
import com.manny.fitness.model.WorkoutSource;
import com.manny.fitness.service.ExerciseNames;

import java.time.LocalDate;
import java.util.List;

// The answer of get_recent_logs. Both lists are newest first. Sets and climbs are short texts, because Claude reads
// them and 90 days of separate fields would be a very long answer.
public record RecentLogsView(LocalDate from, LocalDate to, List<LoggedWorkout> workouts,
                             List<LoggedClimbing> climbing) {

    // plannedDay is missing when the workout isn't linked to the plan. source is APP (logged in the app) or IMPORT
    // (history from before the app).
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record LoggedWorkout(LocalDate date, WorkoutSource source, String plannedDay, String notes,
                                List<LoggedExercise> exercises) {

        static LoggedWorkout from(Workout workout) {
            return new LoggedWorkout(workout.getWorkoutDate(), workout.getSource(),
                    workout.getProgramDay() == null ? null : workout.getProgramDay().getName(), workout.getNotes(),
                    WorkoutResponse.from(workout).exercises().stream().map(LoggedExercise::from).toList());
        }
    }

    // swap is "planned → performed". skipped is true or missing. reason says why it was swapped or skipped.
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record LoggedExercise(String exerciseName, String swap, Boolean skipped, ChangeReason reason, String note,
                                 List<String> tags, List<String> sets) {

        static LoggedExercise from(WorkoutExerciseResponse exercise) {
            String planned = exercise.plannedExerciseName();
            boolean isSwap = planned != null
                    && !ExerciseNames.key(planned).equals(ExerciseNames.key(exercise.exerciseName()));
            return new LoggedExercise(exercise.exerciseName(),
                    isSwap ? planned + " → " + exercise.exerciseName() : null,
                    exercise.status() == ExerciseStatus.SKIPPED ? true : null,
                    exercise.changeReason(), exercise.note(), exercise.tags(),
                    exercise.sets().stream().map(LoggedExercise::describe).toList());
        }

        // "185 lb × 8, 2 left"
        private static String describe(ExerciseSetResponse set) {
            String text = PlanDiff.weight(set.weightLbs()) + " × " + set.reps();
            return set.repsLeft() == null ? text : text + ", " + set.repsLeft() + " left";
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record LoggedClimbing(LocalDate date, Gym gym, Integer durationMinutes, String notes, List<String> climbs) {

        static LoggedClimbing from(ClimbSession session) {
            ClimbSessionResponse response = ClimbSessionResponse.from(session);
            return new LoggedClimbing(response.sessionDate(), response.gym(), response.durationMinutes(),
                    response.notes(), response.climbs().stream().map(LoggedClimbing::describe).toList());
        }

        // "V3 flash", "V4 sent on attempt 3", "VB not sent, 2 attempts"
        private static String describe(ClimbResponse climb) {
            String grade = climb.grade() == -1 ? "VB" : "V" + climb.grade();
            if (!climb.sent()) {
                return grade + " not sent, " + climb.attempts() + (climb.attempts() == 1 ? " attempt" : " attempts");
            }
            return climb.attempts() == 1 ? grade + " flash" : grade + " sent on attempt " + climb.attempts();
        }
    }
}
