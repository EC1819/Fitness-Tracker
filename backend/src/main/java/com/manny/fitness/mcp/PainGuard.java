package com.manny.fitness.mcp;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.model.ChangeReason;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.Workout;
import com.manny.fitness.model.WorkoutExercise;
import com.manny.fitness.service.ExerciseNames;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

// Product rule 8: pain can only make Claude hold or lower the load, never raise it. The server instructions ask for
// this too, but Claude could get that wrong, so a proposal that breaks the rule is refused here.
// Load means the start weight and the number of sets.
final class PainGuard {

    static final int RECENT_DAYS = 28;

    private PainGuard() {
    }

    // One message for each exercise that breaks the rule. current is null when the day has no plan yet.
    // recent holds the workouts of the last RECENT_DAYS days.
    static List<String> problems(ProgramDayRequest current, ProgramDayRequest proposed, List<Workout> recent) {
        Map<String, LocalDate> painDates = painDates(recent);

        // Name key -> the name as Claude typed it. An exercise that is in the day twice is checked once.
        Map<String, String> names = new LinkedHashMap<>();
        for (PlannedExerciseRequest exercise : proposed.exercises()) {
            names.putIfAbsent(ExerciseNames.key(exercise.exerciseName()), exercise.exerciseName());
        }

        List<String> problems = new ArrayList<>();
        names.forEach((key, name) -> {
            LocalDate painDate = painDates.get(key);
            String raise = painDate == null ? null : raise(name, current, proposed, recent);
            if (raise != null) {
                problems.add("%s: pain was logged on %s, so a proposal can't %s. Hold or lower the load."
                        .formatted(name, painDate, raise));
            }
        });
        return problems;
    }

    // Name key -> the newest date with pain.
    private static Map<String, LocalDate> painDates(List<Workout> recent) {
        Map<String, LocalDate> dates = new HashMap<>();
        for (Workout workout : recent) {
            for (WorkoutExercise exercise : workout.getExercises()) {
                if (exercise.getTags().stream().anyMatch(tag -> tag.startsWith("pain:"))) {
                    addDate(dates, exercise.getExerciseName(), workout);
                }
                // Swapped or skipped because of pain: the pain belongs to the exercise that was planned.
                if (exercise.getChangeReason() == ChangeReason.PAIN) {
                    String planned = exercise.getPlannedExerciseName();
                    addDate(dates, planned == null ? exercise.getExerciseName() : planned, workout);
                }
            }
        }
        return dates;
    }

    private static void addDate(Map<String, LocalDate> dates, String name, Workout workout) {
        dates.merge(ExerciseNames.key(name), workout.getWorkoutDate(), (a, b) -> a.isAfter(b) ? a : b);
    }

    // What the proposal raises, or null when it holds or lowers the load.
    private static String raise(String name, ProgramDayRequest current, ProgramDayRequest proposed,
                                List<Workout> recent) {
        List<PlannedExerciseRequest> before = current == null ? List.of()
                : PlanDiff.sameExercise(current, name).toList();
        List<PlannedExerciseRequest> after = PlanDiff.sameExercise(proposed, name).toList();
        if (before.isEmpty()) {
            return "add it to this day";
        }
        int setsBefore = before.stream().mapToInt(PlannedExerciseRequest::sets).sum();
        int setsAfter = after.stream().mapToInt(PlannedExerciseRequest::sets).sum();
        if (setsAfter > setsBefore) {
            return "go from %d to %d sets".formatted(setsBefore, setsAfter);
        }
        BigDecimal weightAfter = heaviest(after.stream().map(PlannedExerciseRequest::startWeightLbs));
        if (weightAfter == null) {
            return null;
        }
        // No planned weight yet: what was really lifted is the limit.
        BigDecimal limit = heaviest(before.stream().map(PlannedExerciseRequest::startWeightLbs));
        if (limit == null) {
            limit = heaviest(loggedWeights(name, recent));
        }
        if (limit == null) {
            return "set a first start weight, because there is no earlier one to compare it with";
        }
        return weightAfter.compareTo(limit) > 0 ? "go above " + PlanDiff.weight(limit) : null;
    }

    private static Stream<BigDecimal> loggedWeights(String name, List<Workout> recent) {
        String key = ExerciseNames.key(name);
        return recent.stream()
                .flatMap(workout -> workout.getSets().stream())
                .filter(set -> ExerciseNames.key(set.getExerciseName()).equals(key))
                .map(ExerciseSet::getWeightLbs);
    }

    private static BigDecimal heaviest(Stream<BigDecimal> weights) {
        return weights.filter(Objects::nonNull).max(BigDecimal::compareTo).orElse(null);
    }
}
