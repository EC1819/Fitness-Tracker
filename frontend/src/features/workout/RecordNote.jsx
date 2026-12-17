import Icon from "../../ui/Icon.jsx";
import "./RecordNote.css";

// record is "pr", or "pastTarget" for a record that went past the planned
// effort. That one is stated without a trophy, so it isn't a reward.
export default function RecordNote({ record, set }) {
    if (record === "pastTarget") {
        return <span className="record-note">PR, but past today's target effort</span>;
    }
    return (
        <span className="record-note record-note--pr">
            <span className="record-note__trophy">
                <Icon name="trophy" weight="fill" size={16} />
            </span>
            PR · {set.weight} × {set.reps}
        </span>
    );
}
