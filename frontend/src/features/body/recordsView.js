import { formatFriendlyDate, formatMonthDay } from "../../dateUtils";
import { joinParts } from "../plan/planFormat";
import { estimatedOneRepMax, isImported } from "../workout/workoutLogic";

// The text of the personal records section, as plain functions: no React, no
// requests. The scope values are the backend's ?scope= values.

export const SINCE_START = "current";
export const ALL_TIME = "all-time";

// planStartDate comes from the weekly report and is null until it has loaded
// (or when it failed), so the first label has a wording without the date.
export function recordScopeOptions(planStartDate) {
    return [
        { value: SINCE_START, label: planStartDate ? `Since ${formatMonthDay(planStartDate)}` : "Since plan start" },
        { value: ALL_TIME, label: "All-time incl. imported" },
    ];
}

// Switching the control changes the path, and useApi loads the new one.
export function bestSetsPath(scope) {
    return `/api/exercises/best-sets?scope=${scope}`;
}

// "Imported · Est. 1RM 240 lb · Thu, Oct 1, 2026". "Imported" only on a record
// from imported history, which only the all-time view has. 0 lb means
// bodyweight, which has no estimate.
export function recordSubtitle(record) {
    const estimate = Math.round(estimatedOneRepMax(record.weightLbs, record.reps));
    return joinParts(
        isImported(record) && "Imported",
        record.weightLbs !== 0 && `Est. 1RM ${estimate} lb`,
        formatFriendlyDate(record.workoutDate)
    );
}

// Nothing to show is not an error: before the first real workout there are
// simply no records since the start yet.
export function emptyRecordsMessage(scope, planStartDate) {
    if (scope === ALL_TIME) return "Log a workout to see your best sets.";
    return planStartDate
        ? `No records since ${formatMonthDay(planStartDate)} yet.`
        : "No records since the plan start yet.";
}
