package com.manny.fitness.importer;

import com.manny.fitness.dto.WorkoutExerciseRequest;
import com.manny.fitness.dto.WorkoutRequest;
import com.manny.fitness.dto.WorkoutSetRequest;
import com.manny.fitness.model.ExerciseStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// The approved import file ("fitness-tracker-history-import", version 1), field by field. Every field the format has is
// listed here, and ImportFileChecker reads with unknown fields turned into errors, so nothing in the file can be
// skipped without notice. Read it only through ImportFileChecker.check, which also checks every value.
//
// weightBasis, originalLogText, sessionLabel, sourceRef and importKey are read and checked, but not stored: the file,
// kept by its SHA-256, is their record.
public record ImportFile(String format,
                         Integer formatVersion,
                         String source,
                         String approvedPreview,
                         String timeZone,
                         List<String> rules,
                         Expected expected,
                         List<ImportedWorkout> workouts) {

    // The totals the file says it has. The checker counts them again from the data.
    public record Expected(Integer workouts,
                           Integer exerciseEntries,
                           Integer sets,
                           Integer distinctExerciseNames,
                           LocalDate firstDate,
                           LocalDate lastDate) {
    }

    public record ImportedWorkout(String importKey,
                                  UUID clientId,
                                  String source,
                                  LocalDate workoutDate,
                                  Long programDayId,
                                  String sessionLabel,
                                  String sourceRef,
                                  OffsetDateTime startedAt,
                                  OffsetDateTime finishedAt,
                                  String notes,
                                  List<ImportedExercise> exercises) {

        // The request importWorkout gets. The values go in exactly as they are in the file. programDayId, the planned
        // slot and the change reason are always null: the plan of that time isn't in the app, and the checker refuses
        // a file that has any of them.
        public WorkoutRequest toRequest() {
            List<WorkoutExerciseRequest> exerciseRequests = exercises.stream().map(ImportedExercise::toRequest).toList();
            return new WorkoutRequest(clientId, workoutDate, null, toInstant(startedAt), toInstant(finishedAt), notes,
                    null, exerciseRequests);
        }

        // replacesPlanned by position, for the exercises that have one. Stored as planned_exercise_name.
        public Map<Integer, String> plannedNamesByPosition() {
            Map<Integer, String> names = new LinkedHashMap<>();
            for (ImportedExercise exercise : exercises) {
                if (exercise.replacesPlanned() != null) {
                    names.put(exercise.position(), exercise.replacesPlanned());
                }
            }
            return names;
        }

        public int setCount() {
            return exercises.stream().mapToInt(exercise -> exercise.sets().size()).sum();
        }

        // An offset time like 2026-09-30T23:10:00-04:00 is one exact moment, which is what an Instant holds. The
        // database column is TIMESTAMPTZ, which stores that moment too.
        private static Instant toInstant(OffsetDateTime time) {
            return time == null ? null : time.toInstant();
        }
    }

    public record ImportedExercise(Integer position,
                                   String exerciseName,
                                   String status,
                                   String weightBasis,
                                   String originalLogText,
                                   String note,
                                   String replacesPlanned,
                                   String changeReason,
                                   List<String> tags,
                                   List<ImportedSet> sets) {

        WorkoutExerciseRequest toRequest() {
            List<WorkoutSetRequest> setRequests = sets.stream().map(ImportedSet::toRequest).toList();
            return new WorkoutExerciseRequest(position, exerciseName, null, ExerciseStatus.valueOf(status), null, note,
                    tags, setRequests);
        }
    }

    public record ImportedSet(Integer setNumber, BigDecimal weightLbs, Integer reps, Integer repsLeft) {

        WorkoutSetRequest toRequest() {
            return new WorkoutSetRequest(setNumber, reps, weightLbs, repsLeft);
        }
    }
}
