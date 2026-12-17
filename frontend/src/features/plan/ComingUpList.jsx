import { dayOfWeek, weekdayName } from "../../dateUtils";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import { joinParts, timeAndPlace } from "./planFormat";

const SUNDAY = 7;

// The planned days after today, Monday-based week. Rest days are left out, and
// the whole section is hidden when nothing is left.
export default function ComingUpList({ today, program }) {
    const todayNumber = dayOfWeek(today);
    const isSunday = todayNumber === SUNDAY;
    const remaining = (program.data ?? []).filter(
        (day) => day.dayOfWeek > todayNumber && day.sessionType !== "REST"
    );

    if (program.status === "ready" && remaining.length === 0 && !isSunday) return null;

    return (
        <div>
            <SectionHeader>Coming up</SectionHeader>
            <ListGroup aria-busy={program.status === "loading"}>
                {program.status === "loading" && !isSunday && <Skeleton rows={2} subtitle />}
                {program.status === "error" && (
                    <InlineError message={program.errorMsg} onRetry={program.reload} />
                )}
                {remaining.map((day) => (
                    <ListRow
                        key={day.id}
                        title={day.name}
                        subtitle={joinParts(weekdayName(day.dayOfWeek), timeAndPlace(day))}
                    />
                ))}
                {isSunday && <ListRow title="Weekly check-in" />}
            </ListGroup>
        </div>
    );
}
