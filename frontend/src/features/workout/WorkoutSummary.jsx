import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import Icon from "../../ui/Icon.jsx";
import "./WorkoutSummary.css";

// 3120 -> "52 min", 3840 -> "1 h 4 min"
function formatDuration(totalSeconds) {
    const minutes = Math.max(1, Math.round(totalSeconds / 60));
    if (minutes < 60) return `${minutes} min`;
    return `${Math.floor(minutes / 60)} h ${minutes % 60} min`;
}

function Stat({ label, value }) {
    return (
        <div className="workout-summary__stat">
            <span className="workout-summary__value">{value}</span>
            <span className="workout-summary__label">{label}</span>
        </div>
    );
}

// summary: { name, seconds, setCount, records: [{ id, exerciseName, weight, reps }] }
export default function WorkoutSummary({ summary }) {
    return (
        <div className="workout-summary">
            <div>
                <p className="workout-summary__saved">Saved</p>
                <h3 className="workout-summary__name">{summary.name}</h3>
            </div>
            <div className="workout-summary__stats">
                <Stat label="Duration" value={formatDuration(summary.seconds)} />
                <Stat label="Sets" value={summary.setCount} />
                <Stat label="PRs" value={summary.records.length} />
            </div>
            {summary.records.length > 0 && (
                <div>
                    <SectionHeader>Personal records</SectionHeader>
                    <ListGroup>
                        {summary.records.map((record) => (
                            <ListRow
                                key={record.id}
                                title={record.exerciseName}
                                value={
                                    <span className="workout-summary__record">
                                        <span className="workout-summary__trophy">
                                            <Icon name="trophy" weight="fill" size={16} />
                                        </span>
                                        PR · {record.weight} × {record.reps}
                                    </span>
                                }
                            />
                        ))}
                    </ListGroup>
                </div>
            )}
        </div>
    );
}
