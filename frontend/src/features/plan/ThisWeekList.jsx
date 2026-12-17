import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import { plural } from "./planFormat";

// Counts days, not rows: a day with two linked workouts is listed twice.
function countDays(lifts) {
    return new Set(lifts.map((lift) => lift.dayOfWeek)).size;
}

function WeekRows({ summary }) {
    const { lifts, sets, climbing } = summary;
    const done = countDays(lifts.filter((lift) => lift.status === "done"));

    return (
        <>
            <ListRow
                title="Lifts"
                value={`${done} of ${countDays(lifts)} · ${sets.doneSets} of ${plural(sets.plannedSets, "set")}`}
            />
            <ListRow
                title="Climbing"
                value={`${plural(climbing.sessions, "session")} · ${plural(climbing.sends, "send")}`}
            />
        </>
    );
}

export default function ThisWeekList({ weekly }) {
    return (
        <div>
            <SectionHeader>This week</SectionHeader>
            <ListGroup aria-busy={weekly.status === "loading"}>
                {weekly.status === "loading" && <Skeleton rows={2} />}
                {weekly.status === "error" && (
                    <InlineError message={weekly.errorMsg} onRetry={weekly.reload} />
                )}
                {weekly.status === "ready" && <WeekRows summary={weekly.data} />}
            </ListGroup>
        </div>
    );
}
