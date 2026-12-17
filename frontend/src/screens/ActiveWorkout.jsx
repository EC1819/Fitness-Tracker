import { useState } from "react";
import WorkoutBar from "../features/workout/WorkoutBar.jsx";
import WorkoutLogger from "../features/workout/WorkoutLogger.jsx";
import WorkoutSummary from "../features/workout/WorkoutSummary.jsx";
import Sheet from "../ui/Sheet.jsx";
import "./ActiveWorkout.css";

// Sits next to the screens rather than inside Today, so a workout keeps going
// when you switch tabs. workout comes from useWorkoutDraft.
export default function ActiveWorkout({ workout, isOpen, onOpen, onHide, onSaved }) {
    const { draft, isStored, update } = workout;
    const [summary, setSummary] = useState(null);
    const [isSummaryOpen, setIsSummaryOpen] = useState(false);

    function handleSaved(newSummary) {
        setSummary(newSummary);
        setIsSummaryOpen(true);
        onHide();
        update(() => null);
        onSaved();
    }

    function handleDiscard() {
        onHide();
        update(() => null);
    }

    return (
        <>
            {draft && (
                <WorkoutLogger
                    key={draft.startedAt}
                    open={isOpen}
                    draft={draft}
                    isStored={isStored}
                    update={update}
                    onHide={onHide}
                    onSaved={handleSaved}
                    onDiscard={handleDiscard}
                />
            )}
            {draft && !isOpen && <WorkoutBar draft={draft} onOpen={onOpen} />}

            <Sheet
                open={isSummaryOpen}
                onClose={() => setIsSummaryOpen(false)}
                title="Workout summary"
                size="full"
            >
                {summary && <WorkoutSummary summary={summary} />}
            </Sheet>
        </>
    );
}
