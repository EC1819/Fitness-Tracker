import { useState } from "react";
import { exerciseNameKey } from "../../exerciseNames";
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
import ExerciseSheets from "./ExerciseSheets.jsx";
import FinishSheet from "./FinishSheet.jsx";
import RestBar from "./RestBar.jsx";
import { deleteWorkout, saveWorkout } from "./saveWorkout";
import SkippedExercise from "./SkippedExercise.jsx";
import {
    addExercise,
    addSet,
    changeExercise,
    changeRest,
    changeSet,
    completeSet,
    reopenSet,
    skipRest,
    undoSkip,
} from "./workoutDraft";
import {
    bestOneRepMaxes,
    countSets,
    durationSeconds,
    findRecords,
    knownExerciseNames,
    loggedSwaps,
    previousSets,
    setName,
    toWorkoutRequest,
} from "./workoutLogic";

const DEFAULT_SET_COUNT = 3;

// Finds an exercise's row in a list that has exerciseName fields.
function byName(rows) {
    return new Map((rows ?? []).map((row) => [exerciseNameKey(row.exerciseName), row]));
}

// The workout in progress. It owns no workout data itself: everything you log
// is in the draft, which the phone keeps.
export default function WorkoutLogger({ open, draft, isStored, update, onHide, onSaved, onDiscard }) {
    // Previous, set suggestions, Recent, Last time and PRs only look at current
    // training (logged in the app from the plan start date on), so imported
    // history and earlier workouts never show up there. Before the first real
    // workout there is nothing: no PRs, and suggestions use the plan's weight.
    const workouts = useApi(`/api/workouts?scope=current`);
    const bestSets = useApi(`/api/exercises/best-sets?scope=current`);
    const lastNotes = useApi(`/api/exercises/last-notes?scope=current`);
    // Only for the list of names to add or swap: every name you've ever
    // logged, imported ones included. If it fails, the plan's names remain.
    const allWorkouts = useApi(`/api/workouts?scope=all-time`);
    const program = useApi(`/api/program`);
    const pinnedNotes = useApi(`/api/exercises/pinned-notes`);

    // "finish" | "discard" | "add" | null
    const [openSheet, setOpenSheet] = useState(null);
    // The "⋯" sheets: which one is open, for which exercise. The exercise stays
    // set while a sheet slides shut. count goes up with every opening and is
    // the key, so each sheet starts empty.
    const [exerciseSheet, setExerciseSheet] = useState({ name: null, exerciseId: null, count: 0 });
    const [finishedAt, setFinishedAt] = useState(draft.startedAt);
    const [isSaving, setIsSaving] = useState(false);
    // { message, olderId } | null
    const [saveError, setSaveError] = useState(null);

    const history = workouts.data ?? [];
    const day = program.data?.find(({ id }) => id === draft.programDayId) ?? null;
    const names = knownExerciseNames(program.data ?? [], allWorkouts.data ?? []);
    const pinnedByName = byName(pinnedNotes.data);
    const lastNoteByName = byName(lastNotes.data);

    const records = findRecords(draft.exercises, bestOneRepMaxes(history, bestSets.data ?? []));
    const recordSets = draft.exercises.flatMap((exercise) =>
        exercise.sets
            .filter((set) => records.get(set.id) === "pr")
            .map((set) => ({ ...set, exerciseName: setName(exercise, set) }))
    );
    const { total, done } = countSets(draft.exercises);

    // Logging works without the history, so a failed request is only a note.
    // Without the pinned and last notes, those lines are just missing.
    const failed = [workouts, bestSets].filter((request) => request.status === "error");

    const closeSheet = () => setOpenSheet(null);

    function openExerciseSheet(name, exerciseId) {
        setExerciseSheet((prev) => ({ name, exerciseId, count: prev.count + 1 }));
    }

    function handleAddExercise(name) {
        const setCount = previousSets(history, name).length || DEFAULT_SET_COUNT;
        update((current) => addExercise(current, name, setCount));
    }

    function handleFinish() {
        setFinishedAt(Date.now());
        setOpenSheet("finish");
    }

    // The plan changed on the server since this workout started. What no longer
    // exists is taken out of the draft, so that a retry can work.
    function handlePlanChanged(err) {
        if (err.isDayMissing) {
            update((current) => ({ ...current, programDayId: null }));
            return "This day is no longer in your plan. Retry saves the workout without linking it.";
        }
        update((current) => ({
            ...current,
            exercises: current.exercises.map((exercise) => ({ ...exercise, plannedExerciseId: null })),
        }));
        // With the new plan loaded, the exercises are found by name again.
        program.reload();
        return "Your plan changed during this workout. Retry links it to the new plan.";
    }

    // olderId: an earlier version on the server that this one replaces. It's
    // deleted first. If the save after that fails, everything is still here.
    function save(olderId) {
        // A retry keeps the time of the first try: that's when you finished.
        const end = draft.finishedAt ?? Date.now();
        const request = toWorkoutRequest(draft, day, end);
        const planSwaps = loggedSwaps(draft.exercises)
            .filter((exercise) => exercise.makePlan)
            .map(({ plannedExerciseId, plannedExerciseName, exerciseName }) => ({
                plannedExerciseId,
                plannedExerciseName,
                exerciseName,
            }));

        setSaveError(null);
        setIsSaving(true);
        // Noted before sending, so it's remembered even if the app dies now.
        update((current) => ({ ...current, finishedAt: end }));

        const start = olderId ? deleteWorkout(olderId) : Promise.resolve();
        start
            .then(() => saveWorkout(request))
            .then((saved) =>
                onSaved(
                    {
                        name: draft.name,
                        seconds: durationSeconds(saved.startedAt, saved.finishedAt),
                        setCount: done,
                        records: recordSets,
                    },
                    draft.programDayId !== null && planSwaps.length > 0
                        ? { programDayId: draft.programDayId, swaps: planSwaps }
                        : null
                )
            )
            .catch((err) => {
                setIsSaving(false);
                const message =
                    err.isDayMissing || err.isPlanChanged ? handlePlanChanged(err) : err.message;
                setSaveError({ message, olderId: err.olderId });
                // You may have closed the sheet while it was saving.
                setOpenSheet("finish");
            });
    }

    const footer = draft.rest && (
        <RestBar
            rest={draft.rest}
            onChangeRest={(seconds) => update((current) => changeRest(current, seconds, Date.now()))}
            onSkip={() => update(skipRest)}
        />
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
                    <Button variant="plain" disabled={isSaving} onClick={handleFinish}>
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

                    {draft.exercises.map((exercise) =>
                        exercise.status === "SKIPPED" ? (
                            <SkippedExercise
                                key={exercise.id}
                                exercise={exercise}
                                onUndo={() => update((current) => undoSkip(current, exercise.id))}
                            />
                        ) : (
                            <ExerciseBlock
                                key={exercise.id}
                                exercise={exercise}
                                previous={previousSets(history, exercise.exerciseName)}
                                records={records}
                                pinnedNote={pinnedByName.get(exerciseNameKey(exercise.exerciseName))}
                                lastNote={lastNoteByName.get(exerciseNameKey(exercise.exerciseName))}
                                onOpenMenu={() => openExerciseSheet("menu", exercise.id)}
                                onChangeTags={(tags) =>
                                    update((current) => changeExercise(current, exercise.id, { tags }))
                                }
                                onAddSet={() => update((current) => addSet(current, exercise.id))}
                                onChangeSet={(setId, values) =>
                                    update((current) => changeSet(current, setId, values))
                                }
                                onCompleteSet={(setId, values) =>
                                    update((current) => completeSet(current, setId, values, Date.now()))
                                }
                                onReopenSet={(setId) => update((current) => reopenSet(current, setId))}
                            />
                        )
                    )}

                    <Button variant="tinted" icon="plus" block onClick={() => setOpenSheet("add")}>
                        Add exercise
                    </Button>
                </div>
            </Sheet>

            <ExerciseSheets
                key={exerciseSheet.count}
                openName={exerciseSheet.name}
                exerciseId={exerciseSheet.exerciseId}
                draft={draft}
                update={update}
                day={day}
                names={names}
                workouts={workouts}
                pinnedNotes={pinnedNotes}
                onOpen={(name) => openExerciseSheet(name, exerciseSheet.exerciseId)}
                onClose={() => setExerciseSheet((prev) => ({ ...prev, name: null }))}
            />

            <AddExerciseSheet
                open={openSheet === "add"}
                names={names}
                onAdd={handleAddExercise}
                onClose={closeSheet}
            />

            <FinishSheet
                open={openSheet === "finish" || openSheet === "discard"}
                draft={draft}
                prCount={recordSets.length}
                finishedAt={finishedAt}
                isSaving={isSaving}
                saveError={saveError}
                update={update}
                onSave={save}
                onDiscard={() => setOpenSheet("discard")}
                onClose={closeSheet}
            />

            <Sheet
                open={openSheet === "discard"}
                onClose={() => setOpenSheet("finish")}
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
