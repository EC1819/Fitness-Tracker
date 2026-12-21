import assert from "node:assert/strict";
import { describe, test } from "node:test";
import { mergeBestSets } from "./checkInLogic.js";
import {
    ALL_TIME,
    bestSetsPath,
    emptyRecordsMessage,
    recordScopeOptions,
    recordSubtitle,
    SINCE_START,
} from "./recordsView.js";

// The personal records section on Progress: a "Since Jan 11" / "All-time incl.
// imported" control, an "Imported" label, and an empty state. The start date
// comes from the backend (the weekly report's planStartDate), never from here.

describe("the scope control", () => {
    test("two options, Since <start> first, built from the backend's start date", () => {
        assert.deepEqual(recordScopeOptions("2027-01-11"), [
            { value: "current", label: "Since Jan 11" },
            { value: "all-time", label: "All-time incl. imported" },
        ]);
    });

    test("before the start date has loaded, the first label has no date", () => {
        assert.equal(recordScopeOptions(null)[0].label, "Since plan start");
    });

    test("switching the control switches the request between the two scopes", () => {
        assert.equal(bestSetsPath(SINCE_START), "/api/exercises/best-sets?scope=current");
        assert.equal(bestSetsPath(ALL_TIME), "/api/exercises/best-sets?scope=all-time");
    });
});

describe("the Imported label", () => {
    test("a record from an imported workout says Imported", () => {
        const record = { exerciseName: "Bench", weightLbs: 200, reps: 5, workoutDate: "2026-10-01", source: "IMPORT" };
        assert.match(recordSubtitle(record), /^Imported · Est\. 1RM 233 lb · /);
    });

    test("a record logged in the app has no label", () => {
        const record = { exerciseName: "Bench", weightLbs: 100, reps: 8, workoutDate: "2027-01-12", source: "APP" };
        assert.match(recordSubtitle(record), /^Est\. 1RM 127 lb · /);
    });

    test("merging names that differ in case keeps the source of the better set", () => {
        const merged = mergeBestSets([
            { exerciseName: "Bench", weightLbs: 200, reps: 5, workoutDate: "2026-10-01", source: "IMPORT" },
            { exerciseName: "bench", weightLbs: 150, reps: 5, workoutDate: "2027-01-05", source: "APP" },
        ]);
        assert.equal(merged.length, 1);
        assert.equal(merged[0].source, "IMPORT");
    });
});

describe("the empty state", () => {
    test("no records since the start yet is a plain message, not an error", () => {
        assert.equal(emptyRecordsMessage(SINCE_START, "2027-01-11"), "No records since Jan 11 yet.");
        assert.equal(emptyRecordsMessage(SINCE_START, null), "No records since the plan start yet.");
    });

    test("an empty all-time view asks for a first workout", () => {
        assert.equal(emptyRecordsMessage(ALL_TIME, "2027-01-11"), "Log a workout to see your best sets.");
    });
});
