import { formatTime } from "../../dateUtils";

const SESSION_LABELS = { LIFT: "Lift", CLIMB: "Climb", REST: "Rest" };

export function sessionLabel(sessionType) {
    return SESSION_LABELS[sessionType] ?? sessionType;
}

// plural(1, "set") -> "1 set", plural(3, "set") -> "3 sets"
export function plural(count, word) {
    return `${count} ${word}${count === 1 ? "" : "s"}`;
}

// Joins the parts that exist. Time and location are optional in the plan.
export function joinParts(...parts) {
    return parts.filter(Boolean).join(" · ");
}

export function timeAndPlace(day) {
    return joinParts(day.startTime && formatTime(day.startTime), day.location);
}

// "3 × 8–12 · 135 lb". The weight is left out when the plan has none.
export function exerciseTarget(exercise) {
    const reps =
        exercise.repMin === exercise.repMax
            ? exercise.repMin
            : `${exercise.repMin}–${exercise.repMax}`;
    const weight = exercise.startWeightLbs === null ? null : `${exercise.startWeightLbs} lb`;
    return joinParts(`${exercise.sets} × ${reps}`, weight);
}
