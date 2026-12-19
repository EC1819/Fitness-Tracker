import { useState } from "react";
import ExpandableRows from "../../ui/ExpandableRows.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import { joinParts } from "../plan/planFormat";
import { describeCounts, formatSessionDate, gymLabel, summarizeClimbs } from "./climbLogic";
import ClimbSessionDetail from "./ClimbSessionDetail.jsx";
import Grade from "./Grade.jsx";

const ROWS_SHOWN = 10;

export default function RecentSessions({ sessions, today, onDeleted }) {
    // The session stays set while the sheet slides shut, so it doesn't go blank.
    const [selected, setSelected] = useState(null);
    const [isOpen, setIsOpen] = useState(false);

    function handleSelect(session) {
        setSelected(session);
        setIsOpen(true);
    }

    function renderSession(session) {
        const totals = summarizeClimbs(session.climbs);
        return (
            <ListRow
                key={session.id}
                title={joinParts(formatSessionDate(session.sessionDate, today), gymLabel(session.gym))}
                subtitle={describeCounts(totals)}
                value={totals.hardest === null ? undefined : <Grade grade={totals.hardest} />}
                navigates
                onClick={() => handleSelect(session)}
            />
        );
    }

    return (
        <div>
            <SectionHeader>Recent sessions</SectionHeader>
            <ListGroup>
                <ExpandableRows items={sessions} limit={ROWS_SHOWN} renderRow={renderSession} />
            </ListGroup>

            {selected && (
                <ClimbSessionDetail
                    key={selected.id}
                    session={selected}
                    today={today}
                    open={isOpen}
                    onClose={() => setIsOpen(false)}
                    onDeleted={onDeleted}
                />
            )}
        </div>
    );
}
