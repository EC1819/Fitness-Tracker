import { useState } from "react";
import Button from "../../ui/Button.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import Sheet from "../../ui/Sheet.jsx";
import { describeCounts, formatSessionDate, gymLabel, summarizeClimbs } from "./climbLogic";
import ClimbRow from "./ClimbRow.jsx";
import { deleteClimbSession } from "./saveClimbSession";
import "./ClimbSessionDetail.css";

// One past session. The list already loaded its climbs, so nothing is fetched.
export default function ClimbSessionDetail({ session, today, open, onClose, onDeleted }) {
    const [isConfirmOpen, setIsConfirmOpen] = useState(false);
    const [isDeleting, setIsDeleting] = useState(false);
    const [errorMsg, setErrorMsg] = useState("");

    function handleDelete() {
        setErrorMsg("");
        setIsDeleting(true);
        deleteClimbSession(session.id)
            .then(onDeleted)
            .catch((err) => {
                setIsDeleting(false);
                setErrorMsg(err.message);
            });
    }

    return (
        <>
            <Sheet
                open={open}
                onClose={onClose}
                size="full"
                title={gymLabel(session.gym)}
                subtitle={formatSessionDate(session.sessionDate, today)}
            >
                <div className="climb-session-detail">
                    <div>
                        <SectionHeader>{describeCounts(summarizeClimbs(session.climbs))}</SectionHeader>
                        {session.climbs.length > 0 && (
                            <ListGroup>
                                {session.climbs.map((climb) => (
                                    <ClimbRow key={climb.id} climb={climb} />
                                ))}
                            </ListGroup>
                        )}
                    </div>
                    {session.durationMinutes !== null && (
                        <ListGroup>
                            <ListRow title="Duration" value={`${session.durationMinutes} min`} />
                        </ListGroup>
                    )}
                    {session.notes && (
                        <div>
                            <SectionHeader>Notes</SectionHeader>
                            <p className="climb-session-detail__notes">{session.notes}</p>
                        </div>
                    )}
                    <Button variant="plain" block onClick={() => setIsConfirmOpen(true)}>
                        Delete session
                    </Button>
                </div>
            </Sheet>

            <Sheet
                open={isConfirmOpen}
                onClose={() => setIsConfirmOpen(false)}
                title="Delete session?"
                closeLabel="Cancel"
            >
                <div className="climb-session-detail">
                    <p className="t-body">This deletes the session and its climbs. It can't be undone.</p>
                    <Button
                        variant="destructive"
                        size="large"
                        icon="trash"
                        block
                        disabled={isDeleting}
                        onClick={handleDelete}
                    >
                        {isDeleting ? "Deleting" : "Delete session"}
                    </Button>
                    {errorMsg && (
                        <ListGroup>
                            <InlineError message={errorMsg} onRetry={handleDelete} />
                        </ListGroup>
                    )}
                </div>
            </Sheet>
        </>
    );
}
