import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import { joinParts, plural } from "../plan/planFormat";
import { formatSessionDate, gymLabel, summarizeHistory } from "./climbLogic";
import Grade from "./Grade.jsx";

export default function ClimbOverview({ sessions, today }) {
    const totals = summarizeHistory(sessions);
    const { hardestSession } = totals;

    return (
        <div>
            <SectionHeader>Overview</SectionHeader>
            <ListGroup>
                {hardestSession ? (
                    <ListRow
                        title="Hardest send"
                        subtitle={joinParts(
                            formatSessionDate(hardestSession.sessionDate, today),
                            gymLabel(hardestSession.gym)
                        )}
                        value={<Grade grade={totals.hardest} />}
                    />
                ) : (
                    <ListRow title="Hardest send" value="No sends yet" />
                )}
                <ListRow title="Sends" value={`${totals.sends} of ${plural(totals.climbs, "climb")}`} />
                <ListRow title="Flashes" value={totals.flashes} />
                <ListRow
                    title="Sessions"
                    subtitle={`Since ${formatSessionDate(totals.firstDate, today)}`}
                    value={totals.sessions}
                />
            </ListGroup>
        </div>
    );
}
