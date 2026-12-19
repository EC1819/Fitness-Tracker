import ClimbOverview from "../features/climbing/ClimbOverview.jsx";
import GradePyramid from "../features/climbing/GradePyramid.jsx";
import RecentSessions from "../features/climbing/RecentSessions.jsx";
import { useApi } from "../hooks/useApi";
import { useToday } from "../hooks/useToday";
import Button from "../ui/Button.jsx";
import EmptyState from "../ui/EmptyState.jsx";
import InlineError from "../ui/InlineError.jsx";
import ListGroup from "../ui/ListGroup.jsx";
import Skeleton from "../ui/Skeleton.jsx";
import "./ClimbingScreen.css";

// The backend needs a first date. This is before any session.
const START_OF_HISTORY = "2000-01-01";

// hasClimbDraft: a session is being logged, so the button goes back to it.
export default function ClimbingScreen({ hasClimbDraft, onLogClimb }) {
    const today = useToday();
    // One request for the whole tab: the sections only count it differently.
    const history = useApi(`/api/climb-sessions?from=${START_OF_HISTORY}&to=${today}`);

    const sessions = history.data ?? [];
    const logLabel = hasClimbDraft ? "Resume climbing session" : "Log climbing session";

    if (history.status === "ready" && sessions.length === 0) {
        return (
            <div className="climbing-screen">
                <EmptyState
                    icon="mountains"
                    message="No climbing sessions yet."
                    actionLabel={logLabel}
                    onAction={onLogClimb}
                />
            </div>
        );
    }

    return (
        <div className="climbing-screen">
            <Button size="large" block onClick={onLogClimb}>
                {logLabel}
            </Button>
            {history.status === "loading" && (
                <ListGroup aria-busy="true">
                    <Skeleton rows={4} />
                </ListGroup>
            )}
            {history.status === "error" && (
                <ListGroup>
                    <InlineError message={history.errorMsg} onRetry={history.reload} />
                </ListGroup>
            )}
            {history.status === "ready" && (
                <>
                    <ClimbOverview sessions={sessions} today={today} />
                    <GradePyramid sessions={sessions} />
                    <RecentSessions sessions={sessions} today={today} onDeleted={history.reload} />
                </>
            )}
        </div>
    );
}
