import Button from "../../ui/Button.jsx";
import Icon from "../../ui/Icon.jsx";
import { joinParts } from "../plan/planFormat";
import { reasonText } from "./exerciseTags";
import "./SkippedExercise.css";

// A skipped exercise, folded into one grey row. Never green or red: skipping
// is neither done nor failed.
export default function SkippedExercise({ exercise, onUndo }) {
    return (
        <div className="skipped-exercise">
            <Icon name="skip-forward" size={20} />
            <span className="skipped-exercise__text">
                <span className="skipped-exercise__name">{exercise.exerciseName}</span>
                <span>{joinParts("Skipped", reasonText(exercise.changeReason))}</span>
            </span>
            <Button
                variant="plain"
                aria-label={`Undo skipping ${exercise.exerciseName}`}
                onClick={onUndo}
            >
                Undo
            </Button>
        </div>
    );
}
