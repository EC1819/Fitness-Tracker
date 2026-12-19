import { useState } from "react";
import { updatePlan } from "../features/workout/updatePlan";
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
    // { change, status, errorMsg } | null. The logger is gone once the workout
    // is saved, so the plan is updated from here.
    const [planUpdate, setPlanUpdate] = useState(null);

    // change: { programDayId, swaps }, the swaps that should become the plan.
    function changePlan(change) {
        setPlanUpdate({ change, status: "saving" });
        updatePlan(change.programDayId, change.swaps)
            .then(() => {
                setPlanUpdate({ change, status: "saved" });
                // Loads the screens again, so Today shows the new exercise.
                onSaved();
            })
            .catch((err) => setPlanUpdate({ change, status: "error", errorMsg: err.message }));
    }

    function handleSaved(newSummary, planChange) {
        setSummary(newSummary);
        setIsSummaryOpen(true);
        setPlanUpdate(null);
        onHide();
        update(() => null);
        onSaved();
        if (planChange) changePlan(planChange);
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
                {summary && (
                    <WorkoutSummary
                        summary={summary}
                        planUpdate={planUpdate}
                        onRetryPlan={() => changePlan(planUpdate.change)}
                    />
                )}
            </Sheet>
        </>
    );
}
