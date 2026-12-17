import { useEffect, useState } from "react";

// The current time in milliseconds, refreshed twice a second. Only use it to
// redraw a clock: the time shown must be worked out from a saved start or end
// time, because a locked phone pauses this.
export function useNow() {
    const [now, setNow] = useState(() => Date.now());

    useEffect(() => {
        const tick = () => setNow(Date.now());
        const interval = setInterval(tick, 500);
        // Correct at once when the phone is unlocked.
        document.addEventListener("visibilitychange", tick);
        return () => {
            clearInterval(interval);
            document.removeEventListener("visibilitychange", tick);
        };
    }, []);

    return now;
}
