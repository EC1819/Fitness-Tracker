import { exerciseNameKey } from "../../exerciseNames";
import { formatFieldErrors } from "../../errorMessages";
import { jsonOptions, sendRequest } from "../../requests";
import { findPlanned, isSameExercise } from "./workoutLogic";

const MAX_ALTERNATIVES = 5;

// The old exercise becomes the first alternative, so you can still find it.
// With five already there, the last one drops off.
function swapInPlan(planned, exerciseName) {
    const names = [planned.exerciseName, ...planned.alternatives];
    const byKey = new Map(names.map((name) => [exerciseNameKey(name), name]));
    byKey.delete(exerciseNameKey(exerciseName));
    return {
        ...planned,
        exerciseName,
        // It was the old exercise's weight.
        startWeightLbs: null,
        alternatives: [...byKey.values()].slice(0, MAX_ALTERNATIVES),
    };
}

// True when an earlier try did reach the server and only its answer got lost.
function isAlreadyInPlan(day, swap) {
    return day.exercises.some(
        (planned) =>
            isSameExercise(planned.exerciseName, swap.exerciseName) &&
            planned.alternatives.some((name) => isSameExercise(name, swap.plannedExerciseName))
    );
}

// The day's exercises with every swap put in. Returns the same list when there
// is nothing left to change.
export function applySwaps(day, swaps) {
    return swaps.reduce((exercises, swap) => {
        const planned = findPlanned(day, swap);
        if (planned && !isSameExercise(planned.exerciseName, swap.exerciseName)) {
            return exercises.map((exercise) =>
                exercise.id === planned.id ? swapInPlan(planned, swap.exerciseName) : exercise
            );
        }
        if (planned || isAlreadyInPlan(day, swap)) return exercises;
        throw new Error(`${swap.plannedExerciseName} is no longer in your plan for this day.`);
    }, day.exercises);
}

// Only the fields the PUT knows, so no ids.
function toDayRequest(day, exercises) {
    return {
        sessionType: day.sessionType,
        name: day.name,
        location: day.location,
        startTime: day.startTime,
        exercises: exercises.map((exercise) => ({
            position: exercise.position,
            exerciseName: exercise.exerciseName,
            sets: exercise.sets,
            repMin: exercise.repMin,
            repMax: exercise.repMax,
            rirMin: exercise.rirMin,
            rirMax: exercise.rirMax,
            startWeightLbs: exercise.startWeightLbs,
            alternatives: exercise.alternatives,
        })),
    };
}

// Puts substitutes in the plan. swaps: [{ plannedExerciseId,
// plannedExerciseName, exerciseName }]. All of them go in one PUT, because it
// replaces the whole day. The plan is loaded first, so a change made during
// the workout isn't undone. Trying again is safe.
export function updatePlan(programDayId, swaps) {
    return sendRequest(`/api/program`)
        .then((res) => {
            if (!res.ok) throw new Error(`Server error: ${res.status}`);
            return res.json();
        })
        .then((program) => {
            const day = program.find(({ id }) => id === programDayId);
            if (!day) throw new Error("That day is no longer in your plan.");
            const exercises = applySwaps(day, swaps);
            if (exercises === day.exercises) return;

            const options = jsonOptions("PUT", toDayRequest(day, exercises));
            return sendRequest(`/api/program/days/${day.dayOfWeek}`, options).then((res) => {
                if (res.ok) return;
                if (res.status !== 400) throw new Error(`Server error: ${res.status}`);
                return res.json().then((errors) => {
                    throw new Error(formatFieldErrors(errors, {}).join(" "));
                });
            });
        });
}
