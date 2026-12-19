import { formatTime } from "../../dateUtils";

const SESSION_LABELS = { LIFT: "Lift", CLIMB: "Climb", REST: "Rest" };

export function sessionLabel(sessionType) {
    return SESSION_LABELS[sessionType] ?? sessionType;
}

// plural(1, "set") -> "1 set", plural(3, "set") -> "3 sets"
// Words that don't just add an s need the third argument:
// plural(2, "try", "tries") -> "2 tries"
export function plural(count, word, many = `${word}s`) {
    return `${count} ${count === 1 ? word : many}`;
}

// Joins the parts that exist. Time and location are optional in the plan.
export function joinParts(...parts) {
    return parts.filter(Boolean).join(" · ");
}

export function timeAndPlace(day) {
    return joinParts(day.startTime && formatTime(day.startTime), day.location);
}

// range(8, 12) -> "8–12", range(5, 5) -> "5"
export function range(min, max) {
    return min === max ? `${min}` : `${min}–${max}`;
}

// "3 × 8–12 · 135 lb". The weight is left out when the plan has none.
export function exerciseTarget(exercise) {
    const weight = exercise.startWeightLbs === null ? null : `${exercise.startWeightLbs} lb`;
    return joinParts(`${exercise.sets} × ${range(exercise.repMin, exercise.repMax)}`, weight);
}

// "3 × 8–12 · leave 1–2 reps"
export function effortTarget(target) {
    const { sets, repMin, repMax, rirMin, rirMax } = target;
    const unit = rirMax === 1 ? "rep" : "reps";
    return joinParts(`${sets} × ${range(repMin, repMax)}`, `leave ${range(rirMin, rirMax)} ${unit}`);
}
