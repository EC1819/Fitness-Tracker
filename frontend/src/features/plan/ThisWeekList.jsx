import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import { plural } from "./planFormat";
import { liftsValue } from "./weekSummary";

function WeekRows({ summary, today }) {
    const { climbing } = summary;

    return (
        <>
            <ListRow title="Lifts" value={liftsValue(summary, today)} />
            <ListRow
                title="Climbing"
                value={`${plural(climbing.sessions, "session")} · ${plural(climbing.sends, "send")}`}
            />
        </>
    );
}

// today: "YYYY-MM-DD". Before the plan start date, Lifts says when it starts.
export default function ThisWeekList({ weekly, today }) {
    return (
        <div>
            <SectionHeader>This week</SectionHeader>
            <ListGroup aria-busy={weekly.status === "loading"}>
                {weekly.status === "loading" && <Skeleton rows={2} />}
                {weekly.status === "error" && (
                    <InlineError message={weekly.errorMsg} onRetry={weekly.reload} />
                )}
                {weekly.status === "ready" && <WeekRows summary={weekly.data} today={today} />}
            </ListGroup>
        </div>
    );
}
