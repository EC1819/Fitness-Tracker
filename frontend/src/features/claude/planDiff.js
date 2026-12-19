import { formatTime } from "../../dateUtils";
import { exerciseNameKey } from "../../exerciseNames";
import { effortTarget, joinParts, range, sessionLabel } from "../plan/planFormat";

// Compares the plan before and after a proposal, as plain functions. Both plans
// have the PUT /api/program/days shape.

function weightText(weight) {
    return weight === null || weight === undefined ? "none" : `${weight} lb`;
}

// What can change on a day or an exercise: a label, and how to show the value.
// Two values are the same when they show the same.
const DAY_FIELDS = [
    ["Name", (plan) => plan.name],
    ["Type", (plan) => sessionLabel(plan.sessionType)],
    ["Time", (plan) => (plan.startTime ? formatTime(plan.startTime) : "none")],
    ["Place", (plan) => plan.location || "none"],
];
const EXERCISE_FIELDS = [
    ["Sets", (exercise) => `${exercise.sets}`],
    ["Reps", (exercise) => range(exercise.repMin, exercise.repMax)],
    ["RIR", (exercise) => range(exercise.rirMin, exercise.rirMax)],
    ["Start weight", (exercise) => weightText(exercise.startWeightLbs)],
];

// "135 lb" and "140 lb" -> "135 → 140 lb"
function arrow(before, after) {
    const isSameUnit = before.endsWith(" lb") && after.endsWith(" lb");
    return `${isSameUnit ? before.slice(0, -" lb".length) : before} → ${after}`;
}

function changedFields(fields, before, after) {
    return fields
        .filter(([, show]) => show(before) !== show(after))
        .map(([label, show]) => ({ label, text: arrow(show(before), show(after)) }));
}

// A Map from a key to each exercise, in plan order. The same exercise can be in
// a day twice, so the key also says which one it is: "squat #1", "squat #2".
function byName(exercises) {
    const counts = new Map();
    const result = new Map();
    for (const exercise of exercises.toSorted((a, b) => a.position - b.position)) {
        const name = exerciseNameKey(exercise.exerciseName);
        const count = (counts.get(name) ?? 0) + 1;
        counts.set(name, count);
        result.set(`${name} #${count}`, exercise);
    }
    return result;
}

// "3 × 8–12 · leave 1–2 reps · 135 lb"
function fullTarget(exercise) {
    const weight = exercise.startWeightLbs ?? null;
    return joinParts(effortTarget(exercise), weight !== null && `${weight} lb`);
}

// previous is null when the day is new. Returns
// {
//   isNew,
//   day: [{ label, text }],
//   exercises: [{ key, kind: "added" | "removed" | "changed", name, lines }],
//   isReordered: the exercises in both plans are in another order,
// }
export function diffPlans(previous, next) {
    const before = byName(previous?.exercises ?? []);
    const after = byName(next.exercises);
    const exercises = [];

    for (const [key, exercise] of after) {
        const name = exercise.exerciseName;
        if (!before.has(key)) {
            exercises.push({ key, kind: "added", name, lines: [fullTarget(exercise)] });
            continue;
        }
        const fields = changedFields(EXERCISE_FIELDS, before.get(key), exercise);
        if (fields.length === 0) continue;
        const lines = fields.map(({ label, text }) => `${label} ${text}`);
        exercises.push({ key, kind: "changed", name, lines });
    }
    for (const [key, exercise] of before) {
        if (after.has(key)) continue;
        const name = exercise.exerciseName;
        exercises.push({ key, kind: "removed", name, lines: [fullTarget(exercise)] });
    }

    const keptBefore = [...before.keys()].filter((key) => after.has(key));
    const keptAfter = [...after.keys()].filter((key) => before.has(key));

    return {
        isNew: !previous,
        day: previous
            ? changedFields(DAY_FIELDS, previous, next)
            : DAY_FIELDS.map(([label, show]) => ({ label, text: show(next) })),
        exercises,
        isReordered: keptBefore.join("|") !== keptAfter.join("|"),
    };
}
