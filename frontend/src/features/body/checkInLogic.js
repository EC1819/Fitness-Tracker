import { exerciseNameKey } from "../../exerciseNames";
import { parseNumber } from "../workout/workoutLogic";

// The rules of the weekly check-in and personal records, as plain functions.

// The form holds text. checkIn is null when that week has none yet.
export function toCheckInForm(checkIn) {
    return {
        weight: String(checkIn?.averageWeightLbs ?? ""),
        waist: String(checkIn?.waistInches ?? ""),
        notes: checkIn?.notes ?? "",
    };
}

// The database column is NUMERIC(5,2): 3 digits before the point, 2 after.
// Blank is fine. Returns a message, or null when the text is good.
export function measureProblem(text) {
    if (text.trim() === "") return null;
    const number = parseNumber(text);
    if (number === null) return "Enter a number.";
    if (number <= 0) return "Must be greater than 0.";
    if (number >= 1000) return "Must be less than 1000.";
    if (Number(number.toFixed(2)) !== number) return "Use at most 2 decimals.";
    return null;
}

// PUT replaces the whole check-in, so all three fields are always sent.
export function toCheckInRequest(form) {
    return {
        averageWeightLbs: parseNumber(form.weight),
        waistInches: parseNumber(form.waist),
        notes: form.notes.trim() || null,
    };
}

// The backend's weightChange in neutral words. null when there is nothing to
// compare with.
export function describeWeightChange(weightChange) {
    if (weightChange === null || weightChange === undefined) return null;
    if (weightChange === 0) return "Same as last week";
    const pounds = Number(Math.abs(weightChange).toFixed(2));
    return `${pounds} lb ${weightChange < 0 ? "less" : "more"} than last week`;
}

// The backend treats "Bench press" and "bench  press" as two exercises. Keeps
// the better one: heavier, then more reps.
export function mergeBestSets(bestSets) {
    const best = new Map();
    for (const set of bestSets) {
        const key = exerciseNameKey(set.exerciseName);
        const current = best.get(key);
        const isBetter =
            !current ||
            set.weightLbs > current.weightLbs ||
            (set.weightLbs === current.weightLbs && set.reps > current.reps);
        if (isBetter) best.set(key, set);
    }
    return [...best.values()].sort((a, b) => a.exerciseName.localeCompare(b.exerciseName));
}
