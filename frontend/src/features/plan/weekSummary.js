import { formatFriendlyDate } from "../../dateUtils";
import { plural } from "./planFormat";

// The "Lifts" line of "This week", as a plain function: no React, no requests.
// summary is the weekly report (GET /api/check-ins/weekly). Its planStartDate
// comes from the backend, so the start date is never written in the frontend.

// Counts days, not rows: a day with two linked workouts is listed twice.
export function countDays(lifts) {
    return new Set(lifts.map((lift) => lift.dayOfWeek)).size;
}

// Dates are "YYYY-MM-DD" text, which sorts like the dates themselves.
export function hasPlanStarted(today, planStartDate) {
    return today >= planStartDate;
}

// Before the start: "Plan starts Mon, Jan 11" instead of "0 of 0".
// From the start on: "1 of 3 · 4 of 12 sets". The backend already leaves out
// the lift days before the start, so the week that holds the start date only
// counts the days from it on.
export function liftsValue(summary, today) {
    if (!hasPlanStarted(today, summary.planStartDate)) {
        return `Plan starts ${formatFriendlyDate(summary.planStartDate, { includeYear: false })}`;
    }
    const { lifts, sets } = summary;
    const done = countDays(lifts.filter((lift) => lift.status === "done"));
    return `${done} of ${countDays(lifts)} · ${sets.doneSets} of ${plural(sets.plannedSets, "set")}`;
}
