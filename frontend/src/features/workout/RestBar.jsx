import { useNow } from "../../hooks/useNow";
import Button from "../../ui/Button.jsx";
import ProgressLine from "../../ui/ProgressLine.jsx";
import { formatClock, restSecondsLeft } from "./workoutLogic";
import "./RestBar.css";

// How long "Rest over" stays before the bar goes away by itself.
const DONE_SECONDS = 60;

export default function RestBar({ rest, onChangeRest, onSkip }) {
    const now = useNow();
    const secondsLeft = restSecondsLeft(rest, now);

    if (secondsLeft <= -DONE_SECONDS) return null;

    if (secondsLeft <= 0) {
        return (
            <div className="rest-bar" role="status">
                <span className="rest-bar__done">Rest over</span>
                <Button variant="plain" onClick={onSkip}>
                    Hide
                </Button>
            </div>
        );
    }

    return (
        <div className="rest-bar">
            <div className="rest-bar__clock">
                <span className="rest-bar__label">Rest</span>
                <span className="rest-bar__time">{formatClock(secondsLeft)}</span>
            </div>
            <div className="rest-bar__line">
                <ProgressLine thick label="Rest left" value={secondsLeft} max={rest.seconds} />
            </div>
            <Button variant="tinted" size="small" aria-label="15 seconds less" onClick={() => onChangeRest(-15)}>
                −15
            </Button>
            <Button variant="tinted" size="small" aria-label="15 seconds more" onClick={() => onChangeRest(15)}>
                +15
            </Button>
            <Button variant="plain" size="small" onClick={onSkip}>
                Skip
            </Button>
        </div>
    );
}
