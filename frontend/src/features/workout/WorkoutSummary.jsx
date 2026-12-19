import Icon from "../../ui/Icon.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import StatRow from "../../ui/StatRow.jsx";
import { formatDuration } from "./workoutLogic";
import "./WorkoutSummary.css";

const PLAN_MESSAGES = { saving: "Updating your plan", saved: "Your plan is updated" };

// summary: { name, seconds, setCount, records: [{ id, exerciseName, weight, reps }] }
// planUpdate: { status: "saving" | "saved" | "error", errorMsg } for the swaps
// you made your plan, or null without any.
export default function WorkoutSummary({ summary, planUpdate, onRetryPlan }) {
    return (
        <div className="workout-summary">
            <div>
                <p className="workout-summary__saved">Saved</p>
                <h3 className="workout-summary__name">{summary.name}</h3>
            </div>
            <StatRow
                stats={[
                    { label: "Duration", value: formatDuration(summary.seconds) ?? "–" },
                    { label: "Sets", value: summary.setCount },
                    { label: "PRs", value: summary.records.length },
                ]}
            />
            {planUpdate && (
                <ListGroup>
                    {planUpdate.status === "error" ? (
                        <InlineError
                            message={`Saved your workout, but couldn't update the plan. ${planUpdate.errorMsg}`}
                            onRetry={onRetryPlan}
                        />
                    ) : (
                        <ListRow title={PLAN_MESSAGES[planUpdate.status]} role="status" />
                    )}
                </ListGroup>
            )}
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
