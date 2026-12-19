import { useState } from "react";
import ClimbSessionSheet from "../features/climbing/ClimbSessionSheet.jsx";
import ClimbSummary from "../features/climbing/ClimbSummary.jsx";
import Sheet from "../ui/Sheet.jsx";

// The climbing log and the summary after it. It sits next to the screens, like
// ActiveWorkout, because it opens from both Today and Climbing.
// climb comes from useClimbDraft.
export default function ActiveClimbSession({ climb, isOpen, onHide, onSaved }) {
    const { draft, isStored, update } = climb;
    const [summary, setSummary] = useState(null);
    const [isSummaryOpen, setIsSummaryOpen] = useState(false);

    function close() {
        onHide();
        update(() => null);
    }

    function handleSaved(newSummary) {
        setSummary(newSummary);
        setIsSummaryOpen(true);
        close();
        onSaved();
    }

    return (
        <>
            {draft && (
                <ClimbSessionSheet
                    open={isOpen}
                    draft={draft}
                    isStored={isStored}
                    update={update}
                    onHide={onHide}
                    onSaved={handleSaved}
                    onDiscard={close}
                />
            )}

            <Sheet
                open={isSummaryOpen}
                onClose={() => setIsSummaryOpen(false)}
                title="Climbing summary"
            >
                {summary && <ClimbSummary summary={summary} />}
            </Sheet>
        </>
    );
}
