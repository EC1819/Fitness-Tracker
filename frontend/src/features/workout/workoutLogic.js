import { exerciseNameKey } from "../../exerciseNames";

// The rules of the workout logger, as plain functions: no React, no requests.

// ---------- numbers ----------

// Inputs hold text. Returns null for blank or not a number. Some phones have
// a comma on the decimal keypad instead of a point.
export function parseNumber(text) {
    const cleaned = String(text).trim().replace(",", ".");
    if (cleaned === "") return null;
    const number = Number(cleaned);
    return Number.isFinite(number) ? number : null;
}

// The limits match the database: weight is NUMERIC(6,2), reps is above 0.
export function isValidWeight(weight) {
    return weight !== null && weight >= 0 && weight <= 9999.99;
}

export function isValidReps(reps) {
    return Number.isInteger(reps) && reps > 0 && reps <= 9999;
}

// Reps in reserve are optional, so blank is fine.
export function isValidRir(text) {
    const rir = parseNumber(text);
    return String(text).trim() === "" || (Number.isInteger(rir) && rir >= 0 && rir <= 99);
}

// ---------- history ----------

// The sets of the most recent workout that had this exercise, in order.
// workouts comes newest first from the backend.
export function previousSets(workouts, exerciseName) {
    const key = exerciseNameKey(exerciseName);
    for (const workout of workouts) {
        const sets = workout.sets.filter((set) => exerciseNameKey(set.exerciseName) === key);
        if (sets.length > 0) return sets.sort((a, b) => a.setNumber - b.setNumber);
    }
    return [];
}

// What a blank cell stands for: last time's value for the same set, or the
// plan's start weight. null when there is nothing to suggest.
export function suggestionFor(exercise, setIndex, previous) {
    const last = previous[setIndex];
    return {
        weight: last?.weightLbs ?? exercise.target?.startWeightLbs ?? null,
        reps: last?.reps ?? null,
    };
}

// Every exercise name in the plan and in past workouts, once each, A to Z.
export function knownExerciseNames(program, workouts) {
    const names = new Map();
    const add = (name) => {
        const key = exerciseNameKey(name);
        if (!names.has(key)) names.set(key, name.trim());
    };
    program.forEach((day) => day.exercises.forEach((exercise) => add(exercise.exerciseName)));
    workouts.forEach((workout) => workout.sets.forEach((set) => add(set.exerciseName)));
    return [...names.values()].sort((a, b) => a.localeCompare(b));
}

// ---------- personal records ----------

// Estimates the most you could lift once, so sets with different reps can be
// compared.
export function estimatedOneRepMax(weight, reps) {
    return weight * (1 + reps / 30);
}

// The best estimate per exercise before this workout. bestSets holds each
// exercise's heaviest set, which isn't always the best estimate (205 x 10
// beats 225 x 1), so the history is checked too.
export function bestOneRepMaxes(workouts, bestSets) {
    const best = new Map();
    for (const set of [...bestSets, ...workouts.flatMap((workout) => workout.sets)]) {
        const key = exerciseNameKey(set.exerciseName);
        const estimate = estimatedOneRepMax(set.weightLbs, set.reps);
        best.set(key, Math.max(best.get(key) ?? 0, estimate));
    }
    return best;
}

// Which completed sets are records. Returns a Map from set id to "pr", or to
// "pastTarget" when you left fewer reps in reserve than the plan asks for.
// Each record raises the bar for the sets after it. An exercise without
// history has nothing to beat, and bodyweight sets (0 lb) have no estimate.
export function findRecords(exercises, bestBefore) {
    const best = new Map(bestBefore);
    const records = new Map();

    for (const exercise of exercises) {
        const key = exerciseNameKey(exercise.exerciseName);
        if (!best.has(key)) continue;

        for (const set of exercise.sets) {
            if (!set.isDone) continue;
            const estimate = estimatedOneRepMax(parseNumber(set.weight), parseNumber(set.reps));
            // The small margin ignores rounding noise in the division by 30.
            if (estimate <= best.get(key) + 0.001) continue;

            const rir = parseNumber(set.rir);
            const isPastTarget = rir !== null && exercise.target && rir < exercise.target.rirMin;
            records.set(set.id, isPastTarget ? "pastTarget" : "pr");
            best.set(key, estimate);
        }
    }
    return records;
}

// ---------- rest timer ----------

// The first two exercises are the heavy ones.
export function restSecondsFor(exerciseIndex) {
    return exerciseIndex < 2 ? 150 : 90;
}

// Worked out from the end time and the clock, so it's still right after the
// phone was locked. A ticking counter would have stood still.
export function restSecondsLeft(rest, now) {
    return Math.min(rest.seconds, Math.ceil((rest.endsAt - now) / 1000));
}

// 72 -> "1:12", 3750 -> "1:02:30"
export function formatClock(totalSeconds) {
    const safe = Math.max(0, Math.floor(totalSeconds));
    const hours = Math.floor(safe / 3600);
    const minutes = Math.floor((safe % 3600) / 60);
    const seconds = String(safe % 60).padStart(2, "0");
    return hours > 0
        ? `${hours}:${String(minutes).padStart(2, "0")}:${seconds}`
        : `${minutes}:${seconds}`;
}

// ---------- counting and saving ----------

export function countSets(exercises) {
    const sets = exercises.flatMap((exercise) => exercise.sets);
    return { total: sets.length, done: sets.filter((set) => set.isDone).length };
}

// The body for POST /api/workouts: only completed sets. The backend wants
// numbers 1, 2, 3... per exercise, also when the same one is in there twice.
export function toWorkoutRequest(draft) {
    const setCounts = new Map();
    const firstNames = new Map();
    const sets = [];

    for (const exercise of draft.exercises) {
        const key = exerciseNameKey(exercise.exerciseName);
        if (!firstNames.has(key)) firstNames.set(key, exercise.exerciseName.trim());

        for (const set of exercise.sets) {
            if (!set.isDone) continue;
            const setNumber = (setCounts.get(key) ?? 0) + 1;
            setCounts.set(key, setNumber);
            sets.push({
                exerciseName: firstNames.get(key),
                setNumber,
                reps: parseNumber(set.reps),
                weightLbs: parseNumber(set.weight),
                repsLeft: parseNumber(set.rir),
            });
        }
    }

    return {
        workoutDate: draft.workoutDate,
        programDayId: draft.programDayId,
        notes: null,
        sets,
    };
}

// True when a saved workout holds exactly what the request would save.
export function isSameWorkout(saved, request) {
    const describe = (workout) =>
        JSON.stringify([
            workout.workoutDate,
            workout.programDayId ?? null,
            workout.sets
                .map((set) =>
                    [set.exerciseName, set.setNumber, set.reps, set.weightLbs, set.repsLeft ?? null].join("|")
                )
                .sort(),
        ]);
    return describe(saved) === describe(request);
}
