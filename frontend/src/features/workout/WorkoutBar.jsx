import { useNow } from "../../hooks/useNow";
import Icon from "../../ui/Icon.jsx";
import ElapsedTime from "./ElapsedTime.jsx";
import { formatClock, restSecondsLeft } from "./workoutLogic";
import "./WorkoutBar.css";

function RestLeft({ rest }) {
    const secondsLeft = restSecondsLeft(rest, useNow());
    return secondsLeft > 0 ? <> · Rest {formatClock(secondsLeft)}</> : null;
}

// The hidden workout: a bar above the tab bar, on every tab. Tap to reopen.
export default function WorkoutBar({ draft, onOpen }) {
    return (
        <button type="button" className="workout-bar" onClick={onOpen}>
            <span className="workout-bar__text">
                <span className="workout-bar__name">{draft.name}</span>
                <span className="workout-bar__time">
                    <ElapsedTime startedAt={draft.startedAt} />
                    {draft.rest && <RestLeft rest={draft.rest} />}
                </span>
            </span>
            <Icon name="caret-up" size={20} />
            <span className="visually-hidden">Open workout</span>
        </button>
    );
}
