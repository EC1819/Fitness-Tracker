import Button from "../../ui/Button.jsx";
import { climbResult, gradeLabel, triesLabel } from "./climbLogic";
import Grade from "./Grade.jsx";
import "./ClimbRow.css";

// One climb in a <ListGroup>. With onRemove it has a remove button. isNew
// flashes the background once, to show where the climb went.
export default function ClimbRow({ climb, isNew = false, onRemove }) {
    return (
        <li className={`climb-row${isNew ? " climb-row--new" : ""}`}>
            <span className="climb-row__grade">
                <Grade grade={climb.grade} />
            </span>
            <span className="climb-row__tries">{triesLabel(climb.attempts)}</span>
            <span>{climbResult(climb)}</span>
            {onRemove && (
                <Button
                    variant="plain"
                    icon="x"
                    aria-label={`Remove ${gradeLabel(climb.grade)}, ${triesLabel(climb.attempts)}`}
                    onClick={onRemove}
                />
            )}
        </li>
    );
}
