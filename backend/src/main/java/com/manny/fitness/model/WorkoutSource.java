package com.manny.fitness.model;

// Where a workout came from. APP: logged in the app (every POST /api/workouts). IMPORT: history loaded by
// WorkoutService.importWorkout, which no endpoint or Claude tool calls. Only APP workouts on or after the plan start
// date are "current training" in the weekly report.
public enum WorkoutSource {
    APP, IMPORT
}
