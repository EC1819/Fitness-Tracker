import { useState } from "react";
import { formatFriendlyDate, todayIso } from "../../dateUtils";
import ExpandableRows from "../../ui/ExpandableRows.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import { joinParts, plural } from "../plan/planFormat";
import WorkoutDetail from "./WorkoutDetail.jsx";
import { durationSeconds, exercisesOf, formatDuration, isImported } from "./workoutLogic";

const ROWS_SHOWN = 10;

// "Thu, Jan 7", with the year when it isn't this one.
function formatWorkoutDate(isoDate) {
    return formatFriendlyDate(isoDate, { includeYear: isoDate.slice(0, 4) !== todayIso().slice(0, 4) });
}

// workouts comes newest first from the backend: every workout (all-time), so
// imported history is listed too, with "Imported" before its exercises.
export default function WorkoutHistory({ workouts, onDeleted }) {
    // The workout stays set while the sheet slides shut, so it doesn't go blank.
    const [selected, setSelected] = useState(null);
    const [isOpen, setIsOpen] = useState(false);

    function handleSelect(workout) {
        setSelected(workout);
        setIsOpen(true);
    }

    function renderWorkout(workout) {
        const done = exercisesOf(workout).filter((exercise) => exercise.status === "DONE");
        return (
            <ListRow
                key={workout.id}
                title={joinParts(
                    formatWorkoutDate(workout.workoutDate),
                    formatDuration(durationSeconds(workout.startedAt, workout.finishedAt))
                )}
                subtitle={joinParts(
                    isImported(workout) && "Imported",
                    done.map((exercise) => exercise.exerciseName).join(", ")
                )}
                value={plural(workout.sets.length, "set")}
                navigates
                onClick={() => handleSelect(workout)}
            />
        );
    }

    return (
        <div>
            <SectionHeader>History</SectionHeader>
            <ListGroup>
                <ExpandableRows items={workouts} limit={ROWS_SHOWN} renderRow={renderWorkout} />
            </ListGroup>

            {selected && (
                <WorkoutDetail
                    key={selected.id}
                    workout={selected}
                    title={formatWorkoutDate(selected.workoutDate)}
                    open={isOpen}
                    onClose={() => setIsOpen(false)}
                    onDeleted={onDeleted}
                />
            )}
        </div>
    );
}
