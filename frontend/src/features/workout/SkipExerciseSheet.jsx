import { useState } from "react";
import Button from "../../ui/Button.jsx";
import Sheet from "../../ui/Sheet.jsx";
import { plural } from "../plan/planFormat";
import ReasonChips from "./ReasonChips.jsx";

export default function SkipExerciseSheet({ open, exercise, onSkip, onClose }) {
    const [reason, setReason] = useState(null);
    const doneCount = exercise.sets.filter((set) => set.isDone).length;

    return (
        <Sheet
            open={open}
            onClose={onClose}
            title="Skip exercise?"
            subtitle={exercise.exerciseName}
            closeLabel="Cancel"
        >
            <div className="active-workout__sections">
                {doneCount > 0 && (
                    <p className="t-body">
                        You already did {plural(doneCount, "set")}. A skipped exercise is saved without its
                        sets. You can undo this until you save the workout.
                    </p>
                )}
                <div className="active-workout__stack">
                    <p className="active-workout__footnote">Why? (optional)</p>
                    <ReasonChips value={reason} onChange={setReason} />
                </div>
                <Button size="large" block onClick={() => onSkip(reason)}>
                    {doneCount > 0 ? `Skip and leave out ${plural(doneCount, "set")}` : "Skip exercise"}
                </Button>
            </div>
        </Sheet>
    );
}
