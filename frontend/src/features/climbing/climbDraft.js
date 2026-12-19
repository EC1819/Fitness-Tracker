// The climbing session being logged, and every change you can make to it. Works
// like workoutDraft.js: each change returns a new draft.
//
// draft = {
//   version, sessionDate, gym, nextId,
//   duration, notes: the text in the inputs,
//   grade, attempts, sent: the climb being entered (grade is null at first),
//   climbs: [{ id, grade, attempts, sent }] in the order they were added,
//   isTouched: true after the first change,
//   sentRequest: the body of a save that may have reached the server, or null,
// }

const STORAGE_KEY = "ft_climb_draft";
const VERSION = 1;

// ---------- localStorage ----------

function isDraft(value) {
    return (
        value?.version === VERSION &&
        typeof value.sessionDate === "string" &&
        typeof value.duration === "string" &&
        typeof value.notes === "string" &&
        Array.isArray(value.climbs)
    );
}

// null when there is no draft, or it's damaged or from another version.
export function loadClimbDraft() {
    try {
        const value = JSON.parse(localStorage.getItem(STORAGE_KEY));
        return isDraft(value) ? value : null;
    } catch {
        return null;
    }
}

// Returns false when the phone refuses to store it (full, or private browsing).
export function storeClimbDraft(draft) {
    try {
        if (draft) localStorage.setItem(STORAGE_KEY, JSON.stringify(draft));
        else localStorage.removeItem(STORAGE_KEY);
        return true;
    } catch {
        return false;
    }
}

// ---------- changes ----------

// gym may be null: then it's picked in the sheet.
export function startClimbDraft(sessionDate, gym) {
    return {
        version: VERSION,
        sessionDate,
        gym,
        nextId: 1,
        duration: "",
        notes: "",
        grade: null,
        attempts: 1,
        sent: true,
        climbs: [],
        isTouched: false,
        sentRequest: null,
    };
}

// values is any part of the draft, such as { gym: "BROOKLINE" }.
export function changeClimbDraft(draft, values) {
    return { ...draft, ...values, isTouched: true };
}

// Adds the climb being entered. Attempts go back to 1 and the grade stays,
// because the next climb is often the same grade.
export function addClimb(draft) {
    const { nextId, grade, attempts, sent } = draft;
    return changeClimbDraft(draft, {
        nextId: nextId + 1,
        attempts: 1,
        climbs: [...draft.climbs, { id: nextId, grade, attempts, sent }],
    });
}

export function removeClimb(draft, climbId) {
    return changeClimbDraft(draft, {
        climbs: draft.climbs.filter((climb) => climb.id !== climbId),
    });
}
