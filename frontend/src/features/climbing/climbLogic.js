import { formatFriendlyDate } from "../../dateUtils";
import { joinParts, plural } from "../plan/planFormat";
import { parseNumber } from "../workout/workoutLogic";

// The rules of the climbing tab, as plain functions: no React, no requests.

export const GYMS = [
    { value: "BROOKLINE", label: "Brookline" },
    { value: "SOUTH_BOSTON", label: "South Boston" },
];

// ---------- words ----------

// The backend stores grades as numbers: -1 is VB, 0 is V0, up to 17.
export function gradeLabel(grade) {
    return grade === -1 ? "VB" : `V${grade}`;
}

export function gymLabel(gym) {
    return GYMS.find((option) => option.value === gym)?.label ?? gym;
}

// The plan's location is free text ("Brookline, after work"). null when it
// names neither gym.
export function gymFromLocation(location) {
    const text = (location ?? "").toLowerCase();
    return GYMS.find((option) => text.includes(option.label.toLowerCase()))?.value ?? null;
}

export function triesLabel(count) {
    return plural(count, "try", "tries");
}

export function flashesLabel(count) {
    return plural(count, "flash", "flashes");
}

// attempts includes the sending one, so a flash is a send on attempt 1.
export function isFlash(climb) {
    return climb.sent && climb.attempts === 1;
}

export function climbResult(climb) {
    if (!climb.sent) return "Not yet";
    return isFlash(climb) ? "Flash" : "Sent";
}

// Leaves the year out when it's this year.
export function formatSessionDate(isoDate, today) {
    return formatFriendlyDate(isoDate, { includeYear: isoDate.slice(0, 4) !== today.slice(0, 4) });
}

// ---------- counting ----------

// hardest is the highest grade sent, or null when nothing was sent.
export function summarizeClimbs(climbs) {
    const sent = climbs.filter((climb) => climb.sent);
    return {
        climbs: climbs.length,
        sends: sent.length,
        flashes: sent.filter(isFlash).length,
        hardest: sent.length === 0 ? null : Math.max(...sent.map((climb) => climb.grade)),
    };
}

// "5 climbs · 3 sends · 1 flash"
export function describeCounts({ climbs, sends, flashes }) {
    return joinParts(plural(climbs, "climb"), plural(sends, "send"), flashesLabel(flashes));
}

// sessions comes newest first from the backend.
export function summarizeHistory(sessions) {
    const totals = summarizeClimbs(sessions.flatMap((session) => session.climbs));
    // The first time that grade was sent: the last match, because the oldest
    // session is at the end.
    const hardestSession = sessions.findLast((session) =>
        session.climbs.some((climb) => climb.sent && climb.grade === totals.hardest)
    );
    return {
        ...totals,
        hardestSession: hardestSession ?? null,
        sessions: sessions.length,
        firstDate: sessions.at(-1)?.sessionDate ?? null,
    };
}

// One row for each grade that was tried, hardest first. tries is only shown
// for a grade without a send.
export function pyramidRows(sessions) {
    const rows = new Map();
    for (const climb of sessions.flatMap((session) => session.climbs)) {
        const row = rows.get(climb.grade) ?? { grade: climb.grade, sends: 0, flashes: 0, tries: 0 };
        rows.set(climb.grade, {
            ...row,
            sends: row.sends + (climb.sent ? 1 : 0),
            flashes: row.flashes + (isFlash(climb) ? 1 : 0),
            tries: row.tries + climb.attempts,
        });
    }
    return [...rows.values()].sort((a, b) => b.grade - a.grade);
}

// ---------- saving ----------

// Returns a message when the draft can't be saved yet, or null when it can.
export function findProblem(draft, today) {
    if (draft.sessionDate === "") return "Choose a date.";
    if (draft.sessionDate > today) return "The date can't be in the future.";
    if (draft.gym === null) return "Choose a gym.";
    if (draft.duration.trim() !== "") {
        const minutes = parseNumber(draft.duration);
        if (!Number.isInteger(minutes) || minutes <= 0) {
            return "Duration must be a whole number of minutes, or empty.";
        }
    }
    return null;
}

// The body for POST /api/climb-sessions.
export function toClimbRequest(draft) {
    return {
        sessionDate: draft.sessionDate,
        gym: draft.gym,
        durationMinutes: parseNumber(draft.duration),
        notes: draft.notes.trim() || null,
        climbs: draft.climbs.map(({ grade, attempts, sent }) => ({ grade, attempts, sent })),
    };
}

// True when a saved session has the same day, gym and climbs, in any order.
export function isSameSession(saved, request) {
    const describe = (session) =>
        JSON.stringify([
            session.sessionDate,
            session.gym,
            session.climbs
                .map((climb) => [climb.grade, climb.attempts, climb.sent].join("|"))
                .sort(),
        ]);
    return describe(saved) === describe(request);
}
