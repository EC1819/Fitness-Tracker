import { useRef, useState } from "react";
import { loadDraft, storeDraft } from "./workoutDraft";

// The draft, plus update(change), where change turns the old draft into the
// new one. It's written to localStorage before React even draws the change, so
// closing the app right after a tap loses nothing.
export function useWorkoutDraft() {
    const [state, setState] = useState(() => ({ draft: loadDraft(), isStored: true }));

    // Always the newest draft. Two changes in a row would otherwise both start
    // from the one on screen, and the second would undo the first.
    const latestRef = useRef(state.draft);

    function update(change) {
        const next = change(latestRef.current);
        latestRef.current = next;
        setState({ draft: next, isStored: storeDraft(next) });
    }

    return { draft: state.draft, isStored: state.isStored, update };
}
