import { useState } from "react";
import { useApi } from "../../hooks/useApi";
import Button from "../../ui/Button.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ProgressLine from "../../ui/ProgressLine.jsx";
import Sheet from "../../ui/Sheet.jsx";
import { plural } from "../plan/planFormat";
import AddExerciseSheet from "./AddExerciseSheet.jsx";
import ElapsedTime from "./ElapsedTime.jsx";
import ExerciseBlock from "./ExerciseBlock.jsx";
import RestBar from "./RestBar.jsx";
import { saveWorkout } from "./saveWorkout";
import {
    addExercise,
    addSet,
    changeRest,
    changeSet,
    completeSet,
    reopenSet,
    skipRest,
} from "./workoutDraft";
import {
    bestOneRepMaxes,
    countSets,
    findRecords,
    knownExerciseNames,
    previousSets,
    toWorkoutRequest,
} from "./workoutLogic";

const DEFAULT_SET_COUNT = 3;

// The workout in progress. It owns no workout data itself: everything you log
// is in the draft, which the phone keeps.
export default function WorkoutLogger({ open, draft, isStored, update, onHide, onSaved, onDiscard }) {
    const workouts = useApi(`/api/workouts`);
    const bestSets = useApi(`/api/exercises/best-sets`);
    const program = useApi(`/api/program`);

    // "finish" | "discard" | "add" | null
    const [openSheet, setOpenSheet] = useState(null);
    const [isSaving, setIsSaving] = useState(false);
    const [saveErrorMsg, setSaveErrorMsg] = useState("");

    const history = workouts.data ?? [];
    const records = findRecords(draft.exercises, bestOneRepMaxes(history, bestSets.data ?? []));
    const { total, done } = countSets(draft.exercises);
    const uncheckedCount = total - done;

    // Logging works without the history, so a failed request is only a note.
    const failed = [workouts, bestSets].filter((request) => request.status === "error");

    const closeSheet = () => setOpenSheet(null);

    function handleAddExercise(name) {
        const setCount = previousSets(history, name).length || DEFAULT_SET_COUNT;
        update((current) => addExercise(current, name, setCount));
    }

    function handleFinish() {
        if (uncheckedCount > 0) setOpenSheet("finish");
        else save();
    }

    function save() {
        const finishedAt = Date.now();
        const { wasSent } = draft;
        closeSheet();
        setSaveErrorMsg("");
        setIsSaving(true);
        // Noted before sending, so it's remembered even if the app dies now.
        update((current) => ({ ...current, wasSent: true }));

        saveWorkout(toWorkoutRequest(draft), { wasSent })
            .then(() =>
                onSaved({
                    name: draft.name,
                    seconds: (finishedAt - draft.startedAt) / 1000,
                    setCount: done,
                    records: draft.exercises.flatMap((exercise) =>
                        exercise.sets
                            .filter((set) => records.get(set.id) === "pr")
                            .map((set) => ({ ...set, exerciseName: exercise.exerciseName }))
                    ),
                })
            )
            .catch((err) => {
                setIsSaving(false);
                if (err.isDayMissing) {
                    update((current) => ({ ...current, programDayId: null }));
                    setSaveErrorMsg(
                        "This day is no longer in your plan. Retry saves the workout without linking it."
                    );
                } else {
                    setSaveErrorMsg(err.message);
                }
            });
    }

    const footer = (saveErrorMsg || draft.rest) && (
        <div className="active-workout__footer">
            {saveErrorMsg && (
                <ListGroup>
                    <InlineError message={saveErrorMsg} onRetry={isSaving ? undefined : save} />
                </ListGroup>
            )}
            {draft.rest && (
                <RestBar
                    rest={draft.rest}
                    onChangeRest={(seconds) =>
                        update((current) => changeRest(current, seconds, Date.now()))
                    }
                    onSkip={() => update(skipRest)}
                />
            )}
        </div>
    );

    return (
        <>
            <Sheet
                open={open}
                onClose={onHide}
                size="full"
                title={draft.name}
                subtitle={
                    <>
                        <ElapsedTime startedAt={draft.startedAt} /> · {done} of {plural(total, "set")}
                    </>
                }
                leading={
                    <Button variant="plain" icon="caret-down" aria-label="Hide workout" onClick={onHide} />
                }
                trailing={
                    <Button variant="plain" disabled={done === 0 || isSaving} onClick={handleFinish}>
                        {isSaving ? "Saving" : "Finish"}
                    </Button>
                }
                progress={<ProgressLine label="Sets done" value={done} max={total} />}
                footer={footer}
            >
                {/* inert: nothing can be changed while the workout is being sent. */}
                <div className="active-workout__exercises" inert={isSaving}>
                    {(!isStored || failed.length > 0) && (
                        <ListGroup>
                            {!isStored && (
                                <InlineError message="This phone isn't saving your workout. Keep the app open until you finish." />
                            )}
                            {failed.length > 0 && (
                                <InlineError
                                    message="Couldn't load your past workouts, so Previous and PRs are missing. You can still log."
                                    onRetry={() => failed.forEach((request) => request.reload())}
                                />
                            )}
                        </ListGroup>
                    )}

                    {draft.exercises.map((exercise) => (
                        <ExerciseBlock
                            key={exercise.id}
                            exercise={exercise}
                            previous={previousSets(history, exercise.exerciseName)}
                            records={records}
                            onAddSet={() => update((current) => addSet(current, exercise.id))}
                            onChangeSet={(setId, values) =>
                                update((current) => changeSet(current, setId, values))
                            }
                            onCompleteSet={(setId, values) =>
                                update((current) => completeSet(current, setId, values, Date.now()))
                            }
                            onReopenSet={(setId) => update((current) => reopenSet(current, setId))}
                        />
                    ))}

                    <div className="active-workout__stack">
                        <Button variant="tinted" icon="plus" block onClick={() => setOpenSheet("add")}>
                            Add exercise
                        </Button>
                        <Button variant="plain" block onClick={() => setOpenSheet("discard")}>
                            Discard workout
                        </Button>
                    </div>
                </div>
            </Sheet>

            <AddExerciseSheet
                open={openSheet === "add"}
                names={knownExerciseNames(program.data ?? [], history)}
                onAdd={handleAddExercise}
                onClose={closeSheet}
            />

            <Sheet
                open={openSheet === "finish"}
                onClose={closeSheet}
                title="Finish workout?"
                closeLabel="Cancel"
            >
                <div className="active-workout__stack">
                    <p className="t-body">
                        {plural(uncheckedCount, "set")} not checked off won't be saved.
                    </p>
                    <Button size="large" block onClick={save}>
                        Save {plural(done, "set")}
                    </Button>
                </div>
            </Sheet>

            <Sheet
                open={openSheet === "discard"}
                onClose={closeSheet}
                title="Discard workout?"
                closeLabel="Cancel"
            >
                <div className="active-workout__stack">
                    <p className="t-body">
                        {done > 0
                            ? `This deletes the ${plural(done, "set")} you logged. It can't be undone.`
                            : "You haven't logged any sets yet."}
                    </p>
                    <Button variant="destructive" size="large" icon="trash" block onClick={onDiscard}>
                        Discard workout
                    </Button>
                </div>
            </Sheet>
        </>
    );
}
