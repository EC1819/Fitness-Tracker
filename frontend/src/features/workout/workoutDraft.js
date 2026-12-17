import { restSecondsFor } from "./workoutLogic";

// The workout in progress, and every change you can make to it. Each change
// returns a new draft and leaves the old one alone, which is what React needs
// to notice that something changed.
//
// draft = {
//   version, startedAt, workoutDate, programDayId, name, nextId,
//   exercises: [{ id, exerciseName, target, sets: [{ id, weight, reps, rir, isDone }] }],
//   rest: { setId, seconds, endsAt } | null,
//   wasSent: true once a save was tried,
// }
// weight, reps and rir are the text in the inputs. Times are in milliseconds.

const STORAGE_KEY = "ft_workout_draft";
const VERSION = 1;

// ---------- localStorage ----------

function isDraft(value) {
    return (
        value?.version === VERSION &&
        Number.isFinite(value.startedAt) &&
        Array.isArray(value.exercises) &&
        value.exercises.every((exercise) => Array.isArray(exercise.sets))
    );
}

// null when there is no draft, or it's damaged or from another version.
export function loadDraft() {
    try {
        const value = JSON.parse(localStorage.getItem(STORAGE_KEY));
        return isDraft(value) ? value : null;
    } catch {
        return null;
    }
}

// Returns false when the phone refuses to store it (full, or private browsing).
export function storeDraft(draft) {
    try {
        if (draft) localStorage.setItem(STORAGE_KEY, JSON.stringify(draft));
        else localStorage.removeItem(STORAGE_KEY);
        return true;
    } catch {
        return false;
    }
}

// ---------- starting ----------

function newSet(id) {
    return { id, weight: "", reps: "", rir: "", isDone: false };
}

// Adds an exercise with setCount blank sets. Ids only have to be different
// within one draft, so a counter is enough.
function withExercise(draft, exerciseName, setCount, target) {
    const id = draft.nextId;
    const sets = Array.from({ length: setCount }, (_, index) => newSet(id + 1 + index));
    return {
        ...draft,
        nextId: id + 1 + setCount,
        exercises: [...draft.exercises, { id, exerciseName, target, sets }],
    };
}

// day is a planned day from /api/program/today.
export function startDraft(day, workoutDate, now) {
    const empty = {
        version: VERSION,
        startedAt: now,
        workoutDate,
        programDayId: day.id,
        name: day.name,
        nextId: 1,
        exercises: [],
        rest: null,
        wasSent: false,
    };
    return day.exercises.reduce(
        (draft, planned) =>
            withExercise(draft, planned.exerciseName, planned.sets, {
                sets: planned.sets,
                repMin: planned.repMin,
                repMax: planned.repMax,
                rirMin: planned.rirMin,
                rirMax: planned.rirMax,
                startWeightLbs: planned.startWeightLbs,
            }),
        empty
    );
}

// ---------- changes ----------

export function addExercise(draft, exerciseName, setCount) {
    return withExercise(draft, exerciseName, setCount, null);
}

export function addSet(draft, exerciseId) {
    return {
        ...draft,
        nextId: draft.nextId + 1,
        exercises: draft.exercises.map((exercise) =>
            exercise.id === exerciseId
                ? { ...exercise, sets: [...exercise.sets, newSet(draft.nextId)] }
                : exercise
        ),
    };
}

// values is any part of a set, such as { reps: "8" }.
export function changeSet(draft, setId, values) {
    return {
        ...draft,
        exercises: draft.exercises.map((exercise) => ({
            ...exercise,
            sets: exercise.sets.map((set) => (set.id === setId ? { ...set, ...values } : set)),
        })),
    };
}

// Checks a set off and starts the rest timer, unless it was the last one.
export function completeSet(draft, setId, values, now) {
    const changed = changeSet(draft, setId, { ...values, isDone: true });
    const exerciseIndex = draft.exercises.findIndex((exercise) =>
        exercise.sets.some((set) => set.id === setId)
    );
    const isAllDone = changed.exercises.every((exercise) => exercise.sets.every((set) => set.isDone));
    const seconds = restSecondsFor(exerciseIndex);
    return { ...changed, rest: isAllDone ? null : { setId, seconds, endsAt: now + seconds * 1000 } };
}

// Unchecks a set. Its rest timer goes too, but not one from another set.
export function reopenSet(draft, setId) {
    const changed = changeSet(draft, setId, { isDone: false });
    return { ...changed, rest: draft.rest?.setId === setId ? null : draft.rest };
}

export function changeRest(draft, deltaSeconds, now) {
    if (!draft.rest) return draft;
    const endsAt = Math.max(now, draft.rest.endsAt + deltaSeconds * 1000);
    // The bar is full at `seconds`, so adding time may have to raise it.
    const seconds = Math.max(draft.rest.seconds, Math.ceil((endsAt - now) / 1000));
    return { ...draft, rest: { ...draft.rest, endsAt, seconds } };
}

export function skipRest(draft) {
    return { ...draft, rest: null };
}
