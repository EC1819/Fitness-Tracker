package com.manny.fitness.mcp;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.service.ExerciseNames;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

// Says in short lines what a proposal changes: "Hack squat: sets 3 → 4". The same idea as planDiff.js in the frontend,
// plus the alternatives.
final class PlanDiff {

    // What can change on a day or an exercise: a label, and how to show the value.
    // Two values are the same when they show the same, so 70 and 70.00 are equal. LinkedHashMap keeps this order.
    private static final Map<String, Function<ProgramDayRequest, String>> DAY_FIELDS = new LinkedHashMap<>();
    private static final Map<String, Function<PlannedExerciseRequest, String>> EXERCISE_FIELDS = new LinkedHashMap<>();

    static {
        DAY_FIELDS.put("name", ProgramDayRequest::name);
        DAY_FIELDS.put("type", plan -> plan.sessionType().name());
        DAY_FIELDS.put("time", plan -> orNone(plan.startTime()));
        DAY_FIELDS.put("place", plan -> orNone(plan.location()));
        EXERCISE_FIELDS.put("sets", exercise -> exercise.sets().toString());
        EXERCISE_FIELDS.put("reps", exercise -> range(exercise.repMin(), exercise.repMax()));
        EXERCISE_FIELDS.put("RIR", exercise -> range(exercise.rirMin(), exercise.rirMax()));
        EXERCISE_FIELDS.put("start weight", exercise -> weight(exercise.startWeightLbs()));
        EXERCISE_FIELDS.put("alternatives", exercise -> exercise.alternatives().isEmpty()
                ? "none" : String.join(", ", exercise.alternatives()));
    }

    private PlanDiff() {
    }

    // before is null when the day is new. Both plans must already be valid. An empty list means nothing changes.
    static List<String> between(ProgramDayRequest before, ProgramDayRequest after) {
        List<String> lines = new ArrayList<>();
        if (before == null) {
            lines.add("New day: " + all(DAY_FIELDS, after));
        } else {
            lines.addAll(changes(DAY_FIELDS, before, after));
        }

        Map<String, PlannedExerciseRequest> old = byName(before);
        Map<String, PlannedExerciseRequest> planned = byName(after);
        planned.forEach((key, exercise) -> {
            if (!old.containsKey(key)) {
                lines.add("Added " + exercise.exerciseName() + ": " + all(EXERCISE_FIELDS, exercise));
                return;
            }
            List<String> changes = changes(EXERCISE_FIELDS, old.get(key), exercise);
            if (!changes.isEmpty()) {
                lines.add(exercise.exerciseName() + ": " + String.join("; ", changes));
            }
        });
        old.forEach((key, exercise) -> {
            if (!planned.containsKey(key)) {
                lines.add("Removed " + exercise.exerciseName());
            }
        });

        List<String> oldOrder = old.keySet().stream().filter(planned::containsKey).toList();
        List<String> newOrder = planned.keySet().stream().filter(old::containsKey).toList();
        if (!oldOrder.equals(newOrder)) {
            lines.add("New order: " + String.join(", ",
                    planned.values().stream().map(PlannedExerciseRequest::exerciseName).toList()));
        }
        return lines;
    }

    // Every place this exercise has in the day, however the name is typed.
    static Stream<PlannedExerciseRequest> sameExercise(ProgramDayRequest plan, String exerciseName) {
        String key = ExerciseNames.key(exerciseName);
        return plan.exercises().stream().filter(exercise -> ExerciseNames.key(exercise.exerciseName()).equals(key));
    }

    // 70.00 -> "70 lb"
    static String weight(BigDecimal weightLbs) {
        return weightLbs == null ? "none" : weightLbs.stripTrailingZeros().toPlainString() + " lb";
    }

    static String range(Integer min, Integer max) {
        return min.equals(max) ? min.toString() : min + "–" + max;
    }

    private static <T> List<String> changes(Map<String, Function<T, String>> fields, T before, T after) {
        List<String> changes = new ArrayList<>();
        fields.forEach((label, show) -> {
            if (!show.apply(before).equals(show.apply(after))) {
                changes.add(label + " " + show.apply(before) + " → " + show.apply(after));
            }
        });
        return changes;
    }

    private static <T> String all(Map<String, Function<T, String>> fields, T value) {
        List<String> parts = new ArrayList<>();
        fields.forEach((label, show) -> parts.add(label + " " + show.apply(value)));
        return String.join("; ", parts);
    }

    // In plan order. An exercise can be in a day twice, so the key also says which one it is: "squat #1", "squat #2".
    private static Map<String, PlannedExerciseRequest> byName(ProgramDayRequest plan) {
        Map<String, PlannedExerciseRequest> result = new LinkedHashMap<>();
        if (plan == null) {
            return result;
        }
        Map<String, Integer> counts = new HashMap<>();
        plan.exercises().stream()
                .sorted(Comparator.comparing(PlannedExerciseRequest::position))
                .forEach(exercise -> {
                    String name = ExerciseNames.key(exercise.exerciseName());
                    result.put(name + " #" + counts.merge(name, 1, Integer::sum), exercise);
                });
        return result;
    }

    private static String orNone(Object value) {
        return value == null ? "none" : value.toString();
    }
}
