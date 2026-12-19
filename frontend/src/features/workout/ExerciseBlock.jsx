import { useState } from "react";
import Button from "../../ui/Button.jsx";
import Icon from "../../ui/Icon.jsx";
import { effortTarget, joinParts, plural } from "../plan/planFormat";
import ExerciseNotes from "./ExerciseNotes.jsx";
import { reasonText } from "./exerciseTags";
import RecordNote from "./RecordNote.jsx";
import SetRow from "./SetRow.jsx";
import { isSameExercise, isSwapped, setName, suggestionFor } from "./workoutLogic";
import "./ExerciseBlock.css";

// One exercise: its name, target, notes and set table. When every set is done
// it folds into a single row, which you can tap to open again.
// previous: the sets from last time. pinnedNote and lastNote may be missing.
export default function ExerciseBlock({
    exercise,
    previous,
    records,
    pinnedNote,
    lastNote,
    onOpenMenu,
    onChangeTags,
    onAddSet,
    onChangeSet,
    onCompleteSet,
    onReopenSet,
}) {
    const [isUnfolded, setIsUnfolded] = useState(false);

    const isFinished = exercise.sets.every((set) => set.isDone);
    const recordSets = exercise.sets.filter((set) => records.has(set.id));
    // Sets done before a swap belong to the old exercise. The others line up
    // with the new one's own history, so they're counted from its first set.
    const ownSets = exercise.sets.filter((set) =>
        isSameExercise(setName(exercise, set), exercise.exerciseName)
    );

    if (isFinished && !isUnfolded) {
        return (
            <button
                type="button"
                className="exercise-block__folded"
                aria-expanded={false}
                onClick={() => setIsUnfolded(true)}
            >
                <span className="exercise-block__tick">
                    <Icon name="check" size={16} />
                </span>
                <span className="exercise-block__folded-text">
                    <span className="exercise-block__folded-name">{exercise.exerciseName}</span>
                    {recordSets.map((set) => (
                        <RecordNote key={set.id} record={records.get(set.id)} set={set} />
                    ))}
                </span>
                <span className="exercise-block__count">{plural(exercise.sets.length, "set")}</span>
            </button>
        );
    }

    function handleComplete(setId, values) {
        setIsUnfolded(false);
        onCompleteSet(setId, values);
    }

    return (
        <section className="exercise-block" aria-label={exercise.exerciseName}>
            <div className="exercise-block__header">
                <h3 className="exercise-block__name">{exercise.exerciseName}</h3>
                <div className="exercise-block__actions">
                    {isFinished && (
                        <Button variant="plain" size="small" onClick={() => setIsUnfolded(false)}>
                            Hide sets
                        </Button>
                    )}
                    <Button
                        variant="plain"
                        icon="dots-three"
                        aria-label={`Options for ${exercise.exerciseName}`}
                        onClick={onOpenMenu}
                    />
                </div>
            </div>
            {isSwapped(exercise) && (
                <p className="exercise-block__swap">
                    <Icon name="arrows-left-right" size={16} />
                    {joinParts(
                        `Replaces ${exercise.plannedExerciseName}`,
                        reasonText(exercise.changeReason)
                    )}
                </p>
            )}
            {exercise.target && (
                <p className="exercise-block__target">{effortTarget(exercise.target)}</p>
            )}

            <ExerciseNotes
                exercise={exercise}
                pinnedNote={pinnedNote}
                lastNote={lastNote}
                onChangeTags={onChangeTags}
            />

            <div className="set-table">
                <div className="set-table__row set-table__head" aria-hidden="true">
                    <span className="set-table__number">Set</span>
                    <span>Previous</span>
                    <span>lb</span>
                    <span>Reps</span>
                    <span>RIR</span>
                    <Icon name="check" size={16} />
                </div>
                {exercise.sets.map((set, index) => {
                    // -1 for a set of the old exercise: it has no Previous.
                    const ownIndex = ownSets.indexOf(set);
                    return (
                        <SetRow
                            key={set.id}
                            set={set}
                            number={index + 1}
                            previous={previous[ownIndex]}
                            suggestion={suggestionFor(exercise, ownIndex, previous)}
                            record={records.get(set.id)}
                            doneAs={ownIndex === -1 ? set.doneAs : null}
                            onChange={(values) => onChangeSet(set.id, values)}
                            onComplete={(values) => handleComplete(set.id, values)}
                            onReopen={() => onReopenSet(set.id)}
                        />
                    );
                })}
            </div>

            <Button variant="tinted" icon="plus" block onClick={onAddSet}>
                Add set
            </Button>
        </section>
    );
}
