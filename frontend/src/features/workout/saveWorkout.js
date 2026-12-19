import { formatFieldErrors } from "../../errorMessages";
import { jsonOptions, sendRequest } from "../../requests";
import { isSameWorkout } from "./workoutLogic";

const LABELS = {
    workoutDate: "Date",
    programDayId: "The planned day",
    timeRangeValid: "The time",
    exercises: "Exercises",
};

// Turns a 400 into an Error the logger can show and act on.
function toFieldError(errors) {
    const error = new Error(formatFieldErrors(errors, LABELS).join(" "));
    const fields = Object.keys(errors);
    // The day was deleted from the plan, or edited, since the workout started.
    error.isDayMissing = fields.includes("programDayId");
    error.isPlanChanged = fields.some((field) => field.endsWith(".plannedExerciseId"));
    return error;
}

// Resolves with the saved workout, rejects with a readable message.
// Sending the same request again is always safe: the server knows its clientId
// and answers 200 with the workout it already has, instead of 201. If you
// changed something after that first save, the error has olderId, so the sheet
// can offer to replace it.
export function saveWorkout(request) {
    return sendRequest(`/api/workouts`, jsonOptions("POST", request)).then((res) => {
        if (res.status === 400) {
            return res.json().then((errors) => {
                throw toFieldError(errors);
            });
        }
        if (!res.ok) throw new Error(`Server error: ${res.status}`);
        return res.json().then((saved) => {
            if (res.status === 201 || isSameWorkout(saved, request)) return saved;
            const error = new Error(
                "An earlier version of this workout was already saved. Replace it with this one?"
            );
            error.olderId = saved.id;
            throw error;
        });
    });
}

// 404 counts as deleted: it's already gone.
export function deleteWorkout(id) {
    return sendRequest(`/api/workouts/${id}`, { method: "DELETE" }).then((res) => {
        if (!res.ok && res.status !== 404) throw new Error(`Server error: ${res.status}`);
    });
}
