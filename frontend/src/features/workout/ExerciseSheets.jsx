import { exerciseNameKey } from "../../exerciseNames";
import Button from "../../ui/Button.jsx";
import Sheet from "../../ui/Sheet.jsx";
import { plural } from "../plan/planFormat";
import ExerciseMenuSheet from "./ExerciseMenuSheet.jsx";
import NoteSheet from "./NoteSheet.jsx";
import PinnedNoteSheet from "./PinnedNoteSheet.jsx";
import ReplaceExerciseSheet from "./ReplaceExerciseSheet.jsx";
import SkipExerciseSheet from "./SkipExerciseSheet.jsx";
import {
    changeExercise,
    moveExercise,
    removeExercise,
    replaceExercise,
    skipExercise,
} from "./workoutDraft";
import { findPlanned, isSameExercise } from "./workoutLogic";

// What can stand in for this slot: the planned exercise itself once it's
// swapped out (to go back), then the plan's alternatives. The plan as it is
// now wins from the copy in the draft, which an upgraded draft doesn't have.
function alternativesFor(exercise, day) {
    const planned = findPlanned(day, exercise);
    const names = [exercise.plannedExerciseName, ...(planned?.alternatives ?? exercise.alternatives)];
    const byKey = new Map(names.filter(Boolean).map((name) => [exerciseNameKey(name), name]));
    return [...byKey.values()].filter((name) => !isSameExercise(name, exercise.exerciseName));
}

// The "⋯" menu of one exercise and every sheet behind it. openName is
// "menu" | "replace" | "skip" | "note" | "pinned" | "remove" | null.
export default function ExerciseSheets({
    openName,
    exerciseId,
    draft,
    update,
    day,
    names,
    workouts,
    pinnedNotes,
    onOpen,
    onClose,
}) {
    const index = draft.exercises.findIndex(({ id }) => id === exerciseId);
    if (index === -1) return null;

    const exercise = draft.exercises[index];
    const doneCount = exercise.sets.filter((set) => set.isDone).length;

    function remove() {
        onClose();
        update((current) => removeExercise(current, exerciseId));
    }

    return (
        <>
            <ExerciseMenuSheet
                open={openName === "menu"}
                exercise={exercise}
                position={index + 1}
                count={draft.exercises.length}
                onOpen={onOpen}
                onMove={(step) => update((current) => moveExercise(current, exerciseId, step))}
                onRemove={() => (doneCount > 0 ? onOpen("remove") : remove())}
                onClose={onClose}
            />
            <ReplaceExerciseSheet
                open={openName === "replace"}
                exercise={exercise}
                alternatives={alternativesFor(exercise, day)}
                names={names}
                workouts={workouts}
                onReplace={(name, reason) => {
                    update((current) => replaceExercise(current, exerciseId, name, reason));
                    onClose();
                }}
                onClose={onClose}
            />
            <SkipExerciseSheet
                open={openName === "skip"}
                exercise={exercise}
                onSkip={(reason) => {
                    update((current) => skipExercise(current, exerciseId, reason));
                    onClose();
                }}
                onClose={onClose}
            />
            <NoteSheet
                open={openName === "note"}
                exercise={exercise}
                onChange={(note) => update((current) => changeExercise(current, exerciseId, { note }))}
                onClose={onClose}
            />
            <PinnedNoteSheet
                open={openName === "pinned"}
                exerciseName={exercise.exerciseName}
                pinnedNotes={pinnedNotes}
                onClose={onClose}
            />
            <Sheet
                open={openName === "remove"}
                onClose={onClose}
                title="Remove exercise?"
                subtitle={exercise.exerciseName}
                closeLabel="Cancel"
            >
                <div className="active-workout__stack">
                    <p className="t-body">
                        This deletes the {plural(doneCount, "set")} you logged for it. It can't be undone.
                    </p>
                    <Button variant="destructive" size="large" icon="trash" block onClick={remove}>
                        Remove exercise
                    </Button>
                </div>
            </Sheet>
        </>
    );
}
