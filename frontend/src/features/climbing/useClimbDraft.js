import { useRef, useState } from "react";
import { loadClimbDraft, storeClimbDraft } from "./climbDraft";

// The climbing draft, plus update(change), the same way useWorkoutDraft does
// it: stored on the phone before React draws the change.
export function useClimbDraft() {
    const [state, setState] = useState(() => ({ draft: loadClimbDraft(), isStored: true }));

    // Always the newest draft, so two quick changes don't undo each other.
    const latestRef = useRef(state.draft);

    function update(change) {
        const next = change(latestRef.current);
        latestRef.current = next;
        setState({ draft: next, isStored: storeClimbDraft(next) });
    }

    return { draft: state.draft, isStored: state.isStored, update };
}
