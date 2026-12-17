import { useNow } from "../../hooks/useNow";
import { formatClock } from "./workoutLogic";
import "./ElapsedTime.css";

// Its own component so that only this text redraws every second, not the
// whole workout.
export default function ElapsedTime({ startedAt }) {
    const now = useNow();
    return <span className="elapsed-time">{formatClock((now - startedAt) / 1000)}</span>;
}
