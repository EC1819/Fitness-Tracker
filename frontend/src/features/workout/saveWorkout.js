import { apiFetch } from "../../api";
import { describeFetchError, formatFieldErrors } from "../../errorMessages";
import { isSameWorkout } from "./workoutLogic";

const LABELS = { workoutDate: "Date", programDayId: "The planned day", sets: "Sets" };

// Gym wifi can hang without ever failing. Give up after this long, so you get
// a Retry button instead of waiting forever.
const TIMEOUT_MS = 30_000;

function send(path, options) {
    return apiFetch(path, { ...options, signal: AbortSignal.timeout(TIMEOUT_MS) }).catch((err) => {
        throw err.name === "TimeoutError"
            ? new Error("The server didn't answer. Check your connection and try again.")
            : new Error(describeFetchError(err));
    });
}

function isAlreadySaved(request) {
    return send(`/api/workouts`)
        .then((res) => {
            if (!res.ok) throw new Error(`Server error: ${res.status}`);
            return res.json();
        })
        .then((workouts) => workouts.some((workout) => isSameWorkout(workout, request)));
}

function post(request) {
    return send(`/api/workouts`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(request),
    }).then((res) => {
        if (res.status === 201) return;
        if (res.status !== 400) throw new Error(`Server error: ${res.status}`);
        return res.json().then((errors) => {
            const error = new Error(formatFieldErrors(errors, LABELS).join(" "));
            // The day was deleted from the plan in the meantime.
            error.isDayMissing = Boolean(errors.programDayId);
            throw error;
        });
    });
}

// Resolves when the workout is saved, rejects with a readable message.
// wasSent: an earlier try may have reached the server even though its answer
// got lost, so look for it first instead of logging the workout twice.
export function saveWorkout(request, { wasSent }) {
    if (!wasSent) return post(request);
    return isAlreadySaved(request).then((isSaved) => (isSaved ? undefined : post(request)));
}
