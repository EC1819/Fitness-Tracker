import { formatFieldErrors } from "../../errorMessages";
import { jsonOptions, sendRequest } from "../../requests";
import { isSameSession } from "./climbLogic";

const LABELS = {
    sessionDate: "Date",
    gym: "Gym",
    durationMinutes: "Duration",
    notes: "Notes",
    climbs: "Climbs",
};

// Looks for a session with the same day, gym and climbs. undefined when there
// is none.
function findSaved(request) {
    const day = request.sessionDate;
    return sendRequest(`/api/climb-sessions?from=${day}&to=${day}`)
        .then((res) => {
            if (!res.ok) throw new Error("Couldn't check whether your session was saved. Try again.");
            return res.json();
        })
        .then((sessions) => sessions.find((session) => isSameSession(session, request)));
}

function post(request) {
    return sendRequest(`/api/climb-sessions`, jsonOptions("POST", request)).then((res) => {
        if (res.status === 201) return;
        if (res.status !== 400) throw new Error(`Server error: ${res.status}`);
        return res.json().then((errors) => {
            const error = new Error(formatFieldErrors(errors, LABELS).join(" "));
            // The server answered "no", so nothing was saved.
            error.isRefused = true;
            throw error;
        });
    });
}

// No answer doesn't mean not saved: look before reporting a failure. When the
// look fails too, the first message is the useful one.
function postAndCheck(request) {
    return post(request).catch((err) => {
        if (!err.isUnclear) throw err;
        return findSaved(request)
            .catch(() => undefined)
            .then((saved) => {
                if (!saved) throw err;
            });
    });
}

// Resolves when the session is saved, rejects with a readable message.
// sentRequest: what an earlier try sent, if it may have reached the server.
// When that one was saved but the draft was edited since, the error has
// olderId, so the sheet can offer to replace it.
// onSend runs just before a new request goes out, so the draft can remember it.
export function saveClimbSession(request, { sentRequest, onSend }) {
    function send() {
        onSend();
        return postAndCheck(request);
    }

    if (!sentRequest) return send();

    return findSaved(sentRequest).then((saved) => {
        if (!saved) return send();
        // Compared as text, so a changed note or duration counts as an edit too.
        if (JSON.stringify(sentRequest) === JSON.stringify(request)) return;
        const error = new Error(
            "An earlier version of this session was already saved. Replace it with this one?"
        );
        error.olderId = saved.id;
        throw error;
    });
}

// 404 counts as deleted: it's already gone.
export function deleteClimbSession(id) {
    return sendRequest(`/api/climb-sessions/${id}`, { method: "DELETE" }).then((res) => {
        if (!res.ok && res.status !== 404) throw new Error(`Server error: ${res.status}`);
    });
}
