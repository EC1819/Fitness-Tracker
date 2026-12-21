import assert from "node:assert/strict";
import { describe, test } from "node:test";
import { hasPlanStarted, liftsValue } from "./weekSummary.js";

// The "Lifts" line of the Today screen's "This week". summary is shaped like
// GET /api/check-ins/weekly; planStartDate comes from the backend.

function summary(planStartDate, lifts, plannedSets, doneSets) {
    return { planStartDate, lifts, sets: { plannedSets, doneSets } };
}

describe("before the plan start date", () => {
    // The week before a Monday start: the backend lists no lifts (0 of 0).
    test("shows when the plan starts instead of 0 of 0", () => {
        assert.equal(liftsValue(summary("2027-01-11", [], 0, 0), "2027-01-08"), "Plan starts Mon, Jan 11");
    });

    // A mid-week start: on Monday the report already lists Wednesday's and
    // Friday's lifts, but the plan hasn't started yet.
    test("in the start week, the days before the start still say Plan starts", () => {
        const lifts = [
            { dayOfWeek: 3, status: "missed" },
            { dayOfWeek: 5, status: "missed" },
        ];
        assert.equal(liftsValue(summary("2027-01-13", lifts, 7, 0), "2027-01-11"), "Plan starts Wed, Jan 13");
    });
});

describe("from the plan start date on", () => {
    test("the start day itself shows x of y", () => {
        const lifts = [
            { dayOfWeek: 1, status: "done" },
            { dayOfWeek: 3, status: "missed" },
            { dayOfWeek: 5, status: "missed" },
        ];
        assert.equal(liftsValue(summary("2027-01-11", lifts, 12, 4), "2027-01-11"), "1 of 3 · 4 of 12 sets");
    });

    // The backend only lists the lift days from the start on, so a Wednesday
    // start counts 2 days, not 3.
    test("the start week counts only the days from the start", () => {
        const lifts = [
            { dayOfWeek: 3, status: "done" },
            { dayOfWeek: 5, status: "missed" },
        ];
        assert.equal(liftsValue(summary("2027-01-13", lifts, 7, 4), "2027-01-14"), "1 of 2 · 4 of 7 sets");
    });

    test("a day with two linked workouts counts once", () => {
        const lifts = [
            { dayOfWeek: 1, status: "done" },
            { dayOfWeek: 1, status: "done" },
        ];
        assert.equal(liftsValue(summary("2027-01-11", lifts, 5, 1), "2027-01-20"), "1 of 1 · 1 of 5 sets");
    });

    test("hasPlanStarted compares the dates, the start day included", () => {
        assert.equal(hasPlanStarted("2027-01-10", "2027-01-11"), false);
        assert.equal(hasPlanStarted("2027-01-11", "2027-01-11"), true);
        assert.equal(hasPlanStarted("2027-02-01", "2027-01-11"), true);
    });
});
