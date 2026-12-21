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

// ---------- swaps and the plan ----------

export function isSameExercise(nameA, nameB) {
    return exerciseNameKey(nameA) === exerciseNameKey(nameB);
}

// True when a planned exercise was replaced by another one.
export function isSwapped(exercise) {
    const { plannedExerciseName, exerciseName } = exercise;
    return plannedExerciseName !== null && !isSameExercise(plannedExerciseName, exerciseName);
}

// The exercise a set was really done as. See doneAs in workoutDraft.js.
export function setName(exercise, set) {
    return set.doneAs ?? exercise.exerciseName;
}

// The planned exercise behind a slot, or null. Every edit of a day gives its
// exercises new ids, so the name is the second way to find it.
export function findPlanned(day, { plannedExerciseId, plannedExerciseName }) {
    if (!day || plannedExerciseName === null) return null;
    return (
        day.exercises.find((planned) => planned.id === plannedExerciseId) ??
        day.exercises.find((planned) => isSameExercise(planned.exerciseName, plannedExerciseName)) ??
        null
    );
}

// ---------- history ----------

// True for a workout, or a best set, that came from imported history (the
// training log from before the app) instead of being logged in the app.
export function isImported(item) {
    return item.source === "IMPORT";
}

// A saved workout's exercises in order, each with its own sets. A workout that
// only has the flat list of sets is grouped by name.
export function exercisesOf(workout) {
    if (workout.exercises?.length > 0) {
        return workout.exercises
            .toSorted((a, b) => a.position - b.position)
            .map((exercise) => ({
                ...exercise,
                sets: exercise.sets.toSorted((a, b) => a.setNumber - b.setNumber),
            }));
    }

    const byName = new Map();
    for (const set of workout.sets) {
        const key = exerciseNameKey(set.exerciseName);
        if (!byName.has(key)) {
            byName.set(key, {
                id: key,
                exerciseName: set.exerciseName,
                plannedExerciseName: null,
                status: "DONE",
                changeReason: null,
                note: null,
                tags: [],
                sets: [],
            });
        }
        byName.get(key).sets.push(set);
    }
    return [...byName.values()].map((exercise) => ({
        ...exercise,
        sets: exercise.sets.toSorted((a, b) => a.setNumber - b.setNumber),
    }));
}

// The sets of the most recent workout that had this exercise, in order.
// workouts comes newest first from the backend.
export function previousSets(workouts, exerciseName) {
    for (const workout of workouts) {
        const sets = exercisesOf(workout)
            .filter((exercise) => isSameExercise(exercise.exerciseName, exerciseName))
            .flatMap((exercise) => exercise.sets);
        if (sets.length > 0) return sets;
    }
    return [];
}

// Every exercise you did, newest first, once each:
// [{ exerciseName, workoutDate, sets }] with the sets from the last time.
export function recentExercises(workouts) {
    const recent = new Map();
    for (const workout of workouts) {
        for (const { exerciseName, sets } of exercisesOf(workout)) {
            const key = exerciseNameKey(exerciseName);
            if (sets.length > 0 && !recent.has(key)) {
                recent.set(key, { exerciseName, workoutDate: workout.workoutDate, sets });
            }
        }
    }
    return [...recent.values()];
}

// What a blank cell stands for: last time's value for the same set, or the
// plan's start weight. null when there is nothing to suggest. The start weight
// was meant for the planned exercise, so a substitute doesn't get it.
export function suggestionFor(exercise, setIndex, previous) {
    const last = previous[setIndex];
    const startWeight = isSwapped(exercise) ? null : exercise.target?.startWeightLbs;
    return {
        weight: last?.weightLbs ?? startWeight ?? null,
        reps: last?.reps ?? null,
    };
}

// The heaviest set, and of those the one with the most reps.
export function topSet(sets) {
    return sets.toSorted((a, b) => b.weightLbs - a.weightLbs || b.reps - a.reps)[0];
}

// setText(60, 12) -> "60 × 12", setText(0, 12) -> "Bodyweight × 12"
export function setText(weight, reps) {
    return `${weight === 0 ? "Bodyweight" : weight} × ${reps}`;
}

// Every exercise name in the plan and in past workouts, once each, A to Z.
export function knownExerciseNames(program, workouts) {
    const names = new Map();
    const add = (name) => {
        const key = exerciseNameKey(name);
        if (!names.has(key)) names.set(key, name.trim());
    };
    program.forEach((day) =>
        day.exercises.forEach((exercise) => [exercise.exerciseName, ...exercise.alternatives].forEach(add))
    );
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
        if (exercise.status === "SKIPPED") continue;

        for (const set of exercise.sets) {
            const key = exerciseNameKey(setName(exercise, set));
            if (!set.isDone || !best.has(key)) continue;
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

// ---------- duration ----------

// Takes what new Date() takes: milliseconds, or the backend's ISO text.
// null when a time is missing, as in workouts from before it was saved.
export function durationSeconds(startedAt, finishedAt) {
    if (!startedAt || !finishedAt) return null;
    return (new Date(finishedAt) - new Date(startedAt)) / 1000;
}

// 3120 -> "52 min", 3840 -> "1 h 4 min", null -> null
export function formatDuration(totalSeconds) {
    if (totalSeconds === null) return null;
    const minutes = Math.max(1, Math.round(totalSeconds / 60));
    if (minutes < 60) return `${minutes} min`;
    return `${Math.floor(minutes / 60)} h ${minutes % 60} min`;
}

// ---------- counting and saving ----------

// Skipped exercises don't count: they aren't missing work.
export function countSets(exercises) {
    const sets = exercises.flatMap((exercise) => (exercise.status === "SKIPPED" ? [] : exercise.sets));
    return { total: sets.length, done: sets.filter((set) => set.isDone).length };
}

// The swaps that will be saved: replaced exercises with a completed set of
// the new one.
export function loggedSwaps(exercises) {
    return exercises.filter(
        (exercise) =>
            exercise.status === "DONE" &&
            isSwapped(exercise) &&
            exercise.sets.some(
                (set) => set.isDone && isSameExercise(setName(exercise, set), exercise.exerciseName)
            )
    );
}

// The completed sets of one slot, grouped by the exercise they were done as.
// Usually one group; two when you replaced the exercise halfway.
function doneGroups(exercise) {
    const groups = new Map();
    for (const set of exercise.sets) {
        if (!set.isDone) continue;
        const name = setName(exercise, set);
        const key = exerciseNameKey(name);
        if (!groups.has(key)) groups.set(key, { exerciseName: name, sets: [] });
        groups.get(key).sets.push(set);
    }
    return [...groups.values()];
}

// One slot of the draft as exercises for the request, still without position.
function toExerciseRequests(exercise, plannedExerciseId) {
    const note = exercise.note.trim() || null;
    const { changeReason, tags } = exercise;

    if (exercise.status === "SKIPPED") {
        const { exerciseName } = exercise;
        return [
            { exerciseName, plannedExerciseId, status: "SKIPPED", changeReason, note, tags, sets: [] },
        ];
    }

    const groups = doneGroups(exercise);
    return groups.map((group, index) => {
        // The note and tags are saved once, with the last exercise in the slot.
        const isLast = index === groups.length - 1;
        return {
            exerciseName: group.exerciseName,
            plannedExerciseId,
            status: "DONE",
            changeReason: isSameExercise(group.exerciseName, exercise.exerciseName) ? changeReason : null,
            note: isLast ? note : null,
            tags: isLast ? tags : [],
            sets: group.sets.map((set, setIndex) => ({
                setNumber: setIndex + 1,
                reps: parseNumber(set.reps),
                weightLbs: parseNumber(set.weight),
                repsLeft: parseNumber(set.rir),
            })),
        };
    });
}

// The body for POST /api/workouts: completed sets and skips. Exercises with
// nothing checked off are left out. day is the planned day as it is now, or
// null when the plan hasn't loaded; then the ids in the draft are used.
export function toWorkoutRequest(draft, day, finishedAt) {
    const plannedId = (exercise) => {
        // The backend only takes these ids together with their day.
        if (draft.programDayId === null) return null;
        return day ? (findPlanned(day, exercise)?.id ?? null) : exercise.plannedExerciseId;
    };
    return {
        clientId: draft.clientId,
        workoutDate: draft.workoutDate,
        programDayId: draft.programDayId,
        startedAt: new Date(draft.startedAt).toISOString(),
        // The backend refuses an end before the start, which happens when the
        // phone's clock was set back during the workout.
        finishedAt: new Date(Math.max(draft.startedAt, finishedAt)).toISOString(),
        notes: draft.notes.trim() || null,
        exercises: draft.exercises
            .flatMap((exercise) => toExerciseRequests(exercise, plannedId(exercise)))
            .map((exercise, index) => ({ position: index + 1, ...exercise })),
    };
}

// True when a saved workout holds what the request would save. The times and
// the link to the plan aren't compared: they can change without you editing
// anything.
export function isSameWorkout(saved, request) {
    const describe = (workout) =>
        JSON.stringify([
            workout.workoutDate,
            workout.notes,
            exercisesOf(workout).map((exercise) => [
                exercise.exerciseName,
                exercise.status,
                exercise.changeReason,
                exercise.note,
                exercise.tags.toSorted(),
                exercise.sets.map((set) => [set.setNumber, set.reps, set.weightLbs, set.repsLeft]),
            ]),
        ]);
    return describe(saved) === describe(request);
}
