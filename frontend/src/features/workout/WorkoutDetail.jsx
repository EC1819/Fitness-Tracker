import { useState } from "react";
import Button from "../../ui/Button.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import Sheet from "../../ui/Sheet.jsx";
import { joinParts, plural } from "../plan/planFormat";
import { reasonText, tagsText } from "./exerciseTags";
import { deleteWorkout } from "./saveWorkout";
import { durationSeconds, exercisesOf, formatDuration, isImported, isSwapped, setText } from "./workoutLogic";
import "./WorkoutDetail.css";

// "60 × 12, 60 × 10 lb", or just "Bodyweight × 12"
function setsText(sets) {
    const unit = sets.some((set) => set.weightLbs > 0) ? " lb" : "";
    return sets.map((set) => setText(set.weightLbs, set.reps)).join(", ") + unit;
}

function ExerciseRow({ exercise }) {
    const isSkipped = exercise.status === "SKIPPED";
    const reason = reasonText(exercise.changeReason);
    const notes = joinParts(tagsText(exercise.tags), exercise.note);
    const swap = isSwapped(exercise) && `replaced ${exercise.plannedExerciseName}`;

    return (
        <li
            className={`workout-detail__exercise${isSkipped ? " workout-detail__exercise--skipped" : ""}`}
        >
            <p className="workout-detail__name">{joinParts(exercise.exerciseName, !isSkipped && swap)}</p>
            {isSkipped && <p className="workout-detail__line">{joinParts("Skipped", reason)}</p>}
            {!isSkipped && <p className="workout-detail__sets">{setsText(exercise.sets)}</p>}
            {!isSkipped && reason && <p className="workout-detail__line">{reason}</p>}
            {notes && <p className="workout-detail__line">{notes}</p>}
        </li>
    );
}

// One past workout. The list already loaded everything, so nothing is fetched.
export default function WorkoutDetail({ workout, title, open, onClose, onDeleted }) {
    const [isConfirmOpen, setIsConfirmOpen] = useState(false);
    const [isDeleting, setIsDeleting] = useState(false);
    const [errorMsg, setErrorMsg] = useState("");

    function handleDelete() {
        setErrorMsg("");
        setIsDeleting(true);
        deleteWorkout(workout.id)
            .then(onDeleted)
            .catch((err) => {
                setIsDeleting(false);
                setErrorMsg(err.message);
            });
    }

    return (
        <>
            <Sheet
                open={open}
                onClose={onClose}
                size="full"
                title={title}
                subtitle={joinParts(
                    isImported(workout) && "Imported",
                    formatDuration(durationSeconds(workout.startedAt, workout.finishedAt)),
                    plural(workout.sets.length, "set")
                )}
            >
                <div className="workout-detail">
                    <ListGroup>
                        {exercisesOf(workout).map((exercise) => (
                            <ExerciseRow key={exercise.id} exercise={exercise} />
                        ))}
                    </ListGroup>
                    {workout.notes && (
                        <div>
                            <SectionHeader>Notes</SectionHeader>
                            <p className="workout-detail__notes">{workout.notes}</p>
                        </div>
                    )}
                    <Button variant="destructive-plain" block onClick={() => setIsConfirmOpen(true)}>
                        Delete workout
                    </Button>
                </div>
            </Sheet>

            <Sheet
                open={isConfirmOpen}
                onClose={() => setIsConfirmOpen(false)}
                title="Delete workout?"
                closeLabel="Cancel"
            >
                <div className="workout-detail">
                    <p className="t-body">This deletes the workout and its sets. It can't be undone.</p>
                    <Button
                        variant="destructive"
                        size="large"
                        icon="trash"
                        block
                        disabled={isDeleting}
                        onClick={handleDelete}
                    >
                        {isDeleting ? "Deleting" : "Delete workout"}
                    </Button>
                    {errorMsg && (
                        <ListGroup>
                            <InlineError message={errorMsg} onRetry={handleDelete} />
                        </ListGroup>
                    )}
                </div>
            </Sheet>
        </>
    );
}
