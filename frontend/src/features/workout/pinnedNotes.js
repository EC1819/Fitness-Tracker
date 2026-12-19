import { formatFieldErrors } from "../../errorMessages";
import { jsonOptions, sendRequest } from "../../requests";

const LABELS = { exerciseName: "Exercise name", note: "Note" };

// Both resolve when it worked and reject with a readable message. Sending
// either one twice does no harm.

export function savePinnedNote(exerciseName, note) {
    return sendRequest(`/api/exercises/pinned-notes`, jsonOptions("PUT", { exerciseName, note })).then(
        (res) => {
            if (res.ok) return;
            if (res.status !== 400) throw new Error(`Server error: ${res.status}`);
            return res.json().then((errors) => {
                throw new Error(formatFieldErrors(errors, LABELS).join(" "));
            });
        }
    );
}

// 404 counts as cleared: there was no note.
export function clearPinnedNote(exerciseName) {
    const query = `exerciseName=${encodeURIComponent(exerciseName)}`;
    return sendRequest(`/api/exercises/pinned-notes?${query}`, { method: "DELETE" }).then((res) => {
        if (!res.ok && res.status !== 404) throw new Error(`Server error: ${res.status}`);
    });
}
