import { isSwapped, restSecondsFor } from "./workoutLogic";

// The workout in progress, and every change you can make to it. Each change
// returns a new draft and leaves the old one alone, which is what React needs
// to notice that something changed.
//
// draft = {
//   version, startedAt, workoutDate, programDayId, name, nextId,
//   clientId: made up by the phone. The server saves each one only once.
//   exercises: see below,
//   notes: the workout note, typed on the Finish sheet,
//   rest: { setId, seconds, endsAt } | null,
//   finishedAt: when you first tried to save it | null. A retry sends it again.
//   wasSentBefore: true for an upgraded draft that was already sent without a clientId,
// }
// exercise = {
//   id, exerciseName, target,
//   plannedExerciseId, plannedExerciseName: the plan's slot, null for extras,
//   alternatives: the names the plan suggests for this slot,
//   status: "DONE" | "SKIPPED",
//   changeReason: why it was swapped or skipped | null,
//   reasonBeforeSkip: what Undo puts back,
//   note, tags,
//   makePlan: true when the swap should become the plan on save,
//   sets: [{ id, weight, reps, rir, isDone, doneAs }],
// }
// doneAs is null, or the name a set was done under before the exercise was replaced.
// weight, reps and rir are the text in the inputs. Times are in milliseconds.

const STORAGE_KEY = "ft_workout_draft";
const VERSION = 2;

// ---------- the phone's own id ----------

// crypto.randomUUID() only exists on https and localhost, not when the phone
// opens the dev server at http://192.168.x.x. Then the same kind of id (a
// version 4 UUID) is built from random bytes.
function newClientId() {
    if (crypto.randomUUID) return crypto.randomUUID();
    const bytes = crypto.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 0x0f) | 0x40; // version 4
    bytes[8] = (bytes[8] & 0x3f) | 0x80; // the standard variant
    const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, "0")).join("");
    return hex.replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, "$1-$2-$3-$4-$5");
}

// ---------- localStorage ----------

function isDraft(value) {
    return (
        Number.isFinite(value?.startedAt) &&
        Array.isArray(value.exercises) &&
        value.exercises.every((exercise) => Array.isArray(exercise.sets))
    );
}

// Version 1 knew only names and sets. Everything it had is kept. It gave a
// target only to planned exercises, which is how they're told from extras.
// Their plannedExerciseId is looked up by name once the plan has loaded.
function upgradeFromVersion1({ wasSent, ...draft }) {
    return {
        ...draft,
        version: VERSION,
        clientId: newClientId(),
        notes: "",
        finishedAt: null,
        wasSentBefore: Boolean(wasSent),
        exercises: draft.exercises.map((exercise) => ({
            ...newSlot(exercise.target ? { exerciseName: exercise.exerciseName } : null),
            ...exercise,
            sets: exercise.sets.map((set) => ({ ...set, doneAs: null })),
        })),
    };
}

// null when there is no draft, or it's damaged or from an unknown version.
export function loadDraft() {
    try {
        const value = JSON.parse(localStorage.getItem(STORAGE_KEY));
        if (!isDraft(value)) return null;
        if (value.version === VERSION) return value;
        if (value.version !== 1) return null;
        // Stored at once, so the new clientId is the same next time.
        const upgraded = upgradeFromVersion1(value);
        storeDraft(upgraded);
        return upgraded;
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
    return { id, weight: "", reps: "", rir: "", isDone: false, doneAs: null };
}

// What every exercise has besides its name, target and sets. planned is the
// exercise from the plan, or null for one you added.
function newSlot(planned) {
    return {
        plannedExerciseId: planned?.id ?? null,
        plannedExerciseName: planned?.exerciseName ?? null,
        alternatives: planned?.alternatives ?? [],
        status: "DONE",
        changeReason: null,
        reasonBeforeSkip: null,
        note: "",
        tags: [],
        makePlan: false,
    };
}

// Adds an exercise with setCount blank sets. Ids only have to be different
// within one draft, so a counter is enough.
function withExercise(draft, exerciseName, setCount, target, planned) {
    const id = draft.nextId;
    const sets = Array.from({ length: setCount }, (_, index) => newSet(id + 1 + index));
    return {
        ...draft,
        nextId: id + 1 + setCount,
        exercises: [...draft.exercises, { ...newSlot(planned), id, exerciseName, target, sets }],
    };
}

// day is a planned day from /api/program/today.
export function startDraft(day, workoutDate, now) {
    const empty = {
        version: VERSION,
        clientId: newClientId(),
        startedAt: now,
        workoutDate,
        programDayId: day.id,
        name: day.name,
        nextId: 1,
        exercises: [],
        notes: "",
        rest: null,
        finishedAt: null,
        wasSentBefore: false,
    };
    return day.exercises.reduce(
        (draft, planned) =>
            withExercise(
                draft,
                planned.exerciseName,
                planned.sets,
                {
                    sets: planned.sets,
                    repMin: planned.repMin,
                    repMax: planned.repMax,
                    rirMin: planned.rirMin,
                    rirMax: planned.rirMax,
                    startWeightLbs: planned.startWeightLbs,
                },
                planned
            ),
        empty
    );
}

// ---------- changing exercises ----------

export function addExercise(draft, exerciseName, setCount) {
    return withExercise(draft, exerciseName, setCount, null, null);
}

// values is any part of an exercise, such as { note: "Felt easy" }.
export function changeExercise(draft, exerciseId, values) {
    return {
        ...draft,
        exercises: draft.exercises.map((exercise) =>
            exercise.id === exerciseId ? { ...exercise, ...values } : exercise
        ),
    };
}

// The rest timer, or null when it belongs to this exercise.
function restWithout(draft, exerciseId) {
    const exercise = draft.exercises.find(({ id }) => id === exerciseId);
    return exercise.sets.some((set) => set.id === draft.rest?.setId) ? null : draft.rest;
}

// Puts another exercise in the slot. Its place, target, plan link, note and
// tags stay. Sets already done keep the name they were done under.
export function replaceExercise(draft, exerciseId, exerciseName, changeReason) {
    const exercise = draft.exercises.find(({ id }) => id === exerciseId);
    const sets = exercise.sets.map((set) =>
        set.isDone && !set.doneAs ? { ...set, doneAs: exercise.exerciseName } : set
    );
    // With every set already done there would be nothing to log it in.
    const needsSet = sets.every((set) => set.isDone);
    const replaced = { ...exercise, exerciseName };
    return {
        ...changeExercise(draft, exerciseId, {
            exerciseName,
            // Back to the planned exercise: no swap, so no reason either.
            changeReason: isSwapped(replaced) ? changeReason : null,
            makePlan: false,
            sets: needsSet ? [...sets, newSet(draft.nextId)] : sets,
        }),
        nextId: needsSet ? draft.nextId + 1 : draft.nextId,
    };
}

// The sets stay in the draft, so Undo brings them back.
export function skipExercise(draft, exerciseId, changeReason) {
    const { changeReason: reasonBeforeSkip } = draft.exercises.find(({ id }) => id === exerciseId);
    return {
        ...changeExercise(draft, exerciseId, { status: "SKIPPED", changeReason, reasonBeforeSkip }),
        rest: restWithout(draft, exerciseId),
    };
}

export function undoSkip(draft, exerciseId) {
    const { reasonBeforeSkip } = draft.exercises.find(({ id }) => id === exerciseId);
    return changeExercise(draft, exerciseId, {
        status: "DONE",
        changeReason: reasonBeforeSkip,
        reasonBeforeSkip: null,
    });
}

// step is -1 for up and 1 for down.
export function moveExercise(draft, exerciseId, step) {
    const from = draft.exercises.findIndex(({ id }) => id === exerciseId);
    const to = from + step;
    if (to < 0 || to >= draft.exercises.length) return draft;
    const exercises = [...draft.exercises];
    [exercises[from], exercises[to]] = [exercises[to], exercises[from]];
    return { ...draft, exercises };
}

export function removeExercise(draft, exerciseId) {
    return {
        ...draft,
        rest: restWithout(draft, exerciseId),
        exercises: draft.exercises.filter(({ id }) => id !== exerciseId),
    };
}

// ---------- changing sets ----------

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
// The workout goes on, so an earlier try to save it no longer marks its end.
export function completeSet(draft, setId, values, now) {
    const changed = changeSet(draft, setId, { ...values, isDone: true });
    const exerciseIndex = draft.exercises.findIndex((exercise) =>
        exercise.sets.some((set) => set.id === setId)
    );
    const isAllDone = changed.exercises.every(
        (exercise) => exercise.status === "SKIPPED" || exercise.sets.every((set) => set.isDone)
    );
    const seconds = restSecondsFor(exerciseIndex);
    return {
        ...changed,
        finishedAt: null,
        rest: isAllDone ? null : { setId, seconds, endsAt: now + seconds * 1000 },
    };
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
