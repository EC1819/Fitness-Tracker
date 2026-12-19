import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import { gymLabel } from "./climbLogic";
import Grade from "./Grade.jsx";
import "./ClimbSummary.css";

// Shown once after saving. summary: { gym, climbs, sends, flashes, hardest }
export default function ClimbSummary({ summary }) {
    return (
        <div className="climb-summary">
            <div>
                <p className="climb-summary__saved">Saved</p>
                <h3 className="climb-summary__gym">{gymLabel(summary.gym)}</h3>
            </div>
            <ListGroup>
                <ListRow title="Climbs" value={summary.climbs} />
                <ListRow title="Sends" value={summary.sends} />
                <ListRow title="Flashes" value={summary.flashes} />
                <ListRow
                    title="Hardest send"
                    value={summary.hardest === null ? "No sends yet" : <Grade grade={summary.hardest} />}
                />
            </ListGroup>
        </div>
    );
}
