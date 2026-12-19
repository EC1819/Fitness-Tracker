import { useState } from "react";
import Button from "../../ui/Button.jsx";
import Card from "../../ui/Card.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import { exerciseTarget, joinParts, plural, sessionLabel, timeAndPlace } from "./planFormat";
import "./TodayCard.css";

const ROWS_SHOWN = 3;

function PlannedExercises({ exercises }) {
    const [isExpanded, setIsExpanded] = useState(false);

    const hiddenCount = exercises.length - ROWS_SHOWN;
    const shown = isExpanded ? exercises : exercises.slice(0, ROWS_SHOWN);

    return (
        <ListGroup plain>
            {shown.map((exercise) => (
                <ListRow
                    key={exercise.id}
                    title={exercise.exerciseName}
                    subtitle={exerciseTarget(exercise)}
                />
            ))}
            {hiddenCount > 0 && (
                <ListRow
                    action
                    title={isExpanded ? "Show less" : `${hiddenCount} more`}
                    aria-expanded={isExpanded}
                    onClick={() => setIsExpanded((prev) => !prev)}
                />
            )}
        </ListGroup>
    );
}

// program is the useApi result for /api/program/today. Its data is null when
// nothing is planned (the backend answers 404), which counts as a rest day.
// hasDraft: a workout is in progress, maybe from an earlier day, so the button
// to get back to it shows on every kind of day.
// hasClimbDraft: the same for a climbing session, which also has the Climbing
// tab to get back to, so that button only shows on a climbing day.
export default function TodayCard({
    program,
    hasDraft,
    hasClimbDraft,
    onStartWorkout,
    onResumeWorkout,
    onLogClimb,
}) {
    const resumeButton = hasDraft && (
        <Button size="large" block onClick={onResumeWorkout}>
            Resume workout
        </Button>
    );

    if (program.status === "error") {
        return (
            <ListGroup>
                <InlineError message={program.errorMsg} onRetry={program.reload} />
            </ListGroup>
        );
    }

    if (program.status === "loading") {
        return (
            <Card>
                <ListGroup plain aria-busy="true">
                    <Skeleton rows={4} subtitle />
                </ListGroup>
            </Card>
        );
    }

    const day = program.data;

    if (!day || day.sessionType === "REST") {
        return (
            <Card>
                <div>
                    <h2 className="today-card__name">Rest day</h2>
                    <p className="today-card__meta">No training planned today.</p>
                </div>
                {resumeButton}
            </Card>
        );
    }

    const setCount = day.exercises.reduce((total, exercise) => total + exercise.sets, 0);
    const isLift = day.sessionType === "LIFT";

    return (
        <Card>
            <div>
                <p className="today-card__meta">
                    {joinParts(sessionLabel(day.sessionType), timeAndPlace(day))}
                </p>
                <h2 className="today-card__name">{day.name}</h2>
                {isLift && (
                    <p className="today-card__meta">
                        {plural(day.exercises.length, "exercise")} · {plural(setCount, "set")}
                    </p>
                )}
            </div>
            {isLift && day.exercises.length > 0 && <PlannedExercises exercises={day.exercises} />}
            {resumeButton}
            {isLift && !hasDraft && (
                <Button size="large" block onClick={() => onStartWorkout(day)}>
                    Start workout
                </Button>
            )}
            {day.sessionType === "CLIMB" && (
                // One filled button per screen: "Resume workout" goes first.
                <Button
                    variant={hasDraft ? "tinted" : "filled"}
                    size="large"
                    block
                    onClick={() => onLogClimb(day)}
                >
                    {hasClimbDraft ? "Resume climbing session" : "Log climbing session"}
                </Button>
            )}
        </Card>
    );
}
