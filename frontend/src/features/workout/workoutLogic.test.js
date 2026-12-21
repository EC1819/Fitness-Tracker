import assert from "node:assert/strict";
import { describe, test } from "node:test";
import {
    bestOneRepMaxes,
    findRecords,
    knownExerciseNames,
    previousSets,
    recentExercises,
    suggestionFor,
} from "./workoutLogic.js";

// The logger asks the backend for ?scope=current, so these functions only get
// current training. The data below is what each scope returns for the same
// history (plan start: Jan 11, 2027), written out by hand like the backend's
// JSON. The tests show that with current-scope data, imported and pre-start
// workouts can't reach Previous, suggestions or PRs.

function set(id, exerciseName, weightLbs, reps, setNumber = 1) {
    return { id, exerciseName, weightLbs, reps, setNumber, repsLeft: null };
}

function workout(id, workoutDate, source, sets) {
    return { id, workoutDate, source, programDayId: null, notes: null, sets, exercises: [] };
}

// Newest first, as the backend sends them.
const IMPORTED_LATER = workout(4, "2027-01-20", "IMPORT", [set(41, "Bench", 300, 5)]);
const CURRENT = workout(3, "2027-01-12", "APP", [set(31, "Bench", 100, 8), set(32, "Bench", 100, 7, 2)]);
const PRE_START = workout(2, "2027-01-05", "APP", [set(21, "Bench", 150, 5), set(22, "Row", 80, 10)]);
const IMPORTED_OLD = workout(1, "2026-10-01", "IMPORT", [set(11, "Old lift", 50, 10)]);

const ALL_TIME_WORKOUTS = [IMPORTED_LATER, CURRENT, PRE_START, IMPORTED_OLD];
const CURRENT_WORKOUTS = [CURRENT];
const CURRENT_BEST_SETS = [
    { exerciseName: "Bench", weightLbs: 100, reps: 8, workoutDate: "2027-01-12", source: "APP" },
];

// A draft exercise as the logger holds it: text in the inputs.
function draftBench(weight, reps) {
    return {
        exerciseName: "Bench",
        plannedExerciseName: "Bench",
        status: "DONE",
        target: { startWeightLbs: 95, rirMin: 1 },
        sets: [{ id: "a", isDone: true, weight: String(weight), reps: String(reps), rir: "" }],
    };
}

describe("previousSets with current-scope data", () => {
    test("uses the last current workout, not a newer import or an older pre-start workout", () => {
        const previous = previousSets(CURRENT_WORKOUTS, "Bench");
        assert.deepEqual(previous.map((s) => s.id), [31, 32]);
        // The same call on all-time data would have picked the import:
        assert.deepEqual(previousSets(ALL_TIME_WORKOUTS, "Bench").map((s) => s.id), [41]);
    });

    test("an exercise only done before the start or in imports has no Previous", () => {
        assert.deepEqual(previousSets(CURRENT_WORKOUTS, "Row"), []);
        assert.deepEqual(previousSets(CURRENT_WORKOUTS, "Old lift"), []);
    });

    test("with no current training, suggestions fall back to the plan's start weight", () => {
        const previous = previousSets([], "Bench");
        assert.deepEqual(suggestionFor(draftBench(0, 0), 0, previous), { weight: 95, reps: null });
    });

    test("Recent only lists exercises from current training", () => {
        assert.deepEqual(recentExercises(CURRENT_WORKOUTS).map((e) => e.exerciseName), ["Bench"]);
    });
});

describe("bestOneRepMaxes and findRecords with current-scope data", () => {
    test("the bar is the best current set, not the heavier pre-start or imported ones", () => {
        const best = bestOneRepMaxes(CURRENT_WORKOUTS, CURRENT_BEST_SETS);
        // 100 × (1 + 8/30)
        assert.equal(Math.round(best.get("bench") * 100) / 100, 126.67);
        assert.equal(best.has("row"), false);
        assert.equal(best.has("old lift"), false);
    });

    test("110 × 8 is a PR against current training, though 150 × 5 was done before the start", () => {
        const records = findRecords([draftBench(110, 8)], bestOneRepMaxes(CURRENT_WORKOUTS, CURRENT_BEST_SETS));
        assert.equal(records.get("a"), "pr");
    });

    test("a set that doesn't beat current training is not a PR", () => {
        const records = findRecords([draftBench(100, 8)], bestOneRepMaxes(CURRENT_WORKOUTS, CURRENT_BEST_SETS));
        assert.equal(records.size, 0);
    });

    test("before the first real workout there is nothing to beat: no PRs", () => {
        const records = findRecords([draftBench(400, 10)], bestOneRepMaxes([], []));
        assert.equal(records.size, 0);
    });
});

describe("knownExerciseNames with all-time workouts", () => {
    const program = [{ exercises: [{ exerciseName: "Squat", alternatives: ["Leg press"] }] }];

    test("keeps every name ever logged, imported and pre-start ones included", () => {
        assert.deepEqual(knownExerciseNames(program, ALL_TIME_WORKOUTS), [
            "Bench",
            "Leg press",
            "Old lift",
            "Row",
            "Squat",
        ]);
    });

    // Why the logger still reads /api/workouts?scope=all-time for names and
    // not best-sets: the names come from sets, newest workout first, so the
    // newest spelling of a name wins. best-sets is sorted A to Z and would
    // pick "Bench press" here.
    test("the newest spelling wins, and an exercise without sets adds no name", () => {
        const workouts = [
            {
                ...workout(6, "2027-01-14", "APP", [set(61, "bench press", 100, 5)]),
                exercises: [{ exerciseName: "Skipped curl", status: "SKIPPED", sets: [] }],
            },
            workout(5, "2026-10-02", "IMPORT", [set(51, "Bench press", 90, 5)]),
        ];
        assert.deepEqual(knownExerciseNames([], workouts), ["bench press"]);
    });
});
