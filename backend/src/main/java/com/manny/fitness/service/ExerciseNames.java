package com.manny.fitness.service;

import java.util.Locale;

// Exercise names are compared ignoring case and extra spaces, like exerciseNameKey in the frontend.
// The last-notes query and its index (V4) do the same in SQL.
public final class ExerciseNames {

    private ExerciseNames() {
    }

    // " Bench   Press" -> "bench press". (?U) makes \s match every kind of space, such as a non-breaking one.
    public static String key(String exerciseName) {
        return exerciseName.replaceAll("(?U)\\s+", " ").strip().toLowerCase(Locale.ROOT);
    }
}
