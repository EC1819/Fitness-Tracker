import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import Sheet from "../../ui/Sheet.jsx";
import { joinParts } from "../plan/planFormat";

// The "⋯" menu of one exercise. onOpen opens the sheet behind a row.
export default function ExerciseMenuSheet({
    open,
    exercise,
    position,
    count,
    onOpen,
    onMove,
    onRemove,
    onClose,
}) {
    const isPlanned = exercise.plannedExerciseName !== null;

    return (
        <Sheet
            open={open}
            onClose={onClose}
            title={exercise.exerciseName}
            subtitle={joinParts(
                `Exercise ${position} of ${count}`,
                isPlanned ? "from your plan" : "added by you"
            )}
        >
            <div className="active-workout__stack">
                <ListGroup>
                    <ListRow title="Replace exercise" navigates onClick={() => onOpen("replace")} />
                    <ListRow title="Skip exercise" navigates onClick={() => onOpen("skip")} />
                    <ListRow
                        title={exercise.note.trim() ? "Edit note" : "Add note"}
                        navigates
                        onClick={() => onOpen("note")}
                    />
                    <ListRow
                        title="Edit pinned note"
                        navigates
                        onClick={() => onOpen("pinned")}
                    />
                </ListGroup>
                {/* The menu stays open, so you can move it several places. */}
                <ListGroup>
                    <ListRow title="Move up" disabled={position === 1} onClick={() => onMove(-1)} />
                    <ListRow title="Move down" disabled={position === count} onClick={() => onMove(1)} />
                </ListGroup>
                {isPlanned ? (
                    <p className="active-workout__footnote">
                        Planned exercises can be skipped but not removed, so your history shows what the
                        plan asked for.
                    </p>
                ) : (
                    <ListGroup>
                        <ListRow title="Remove exercise" onClick={onRemove} />
                    </ListGroup>
                )}
            </div>
        </Sheet>
    );
}
