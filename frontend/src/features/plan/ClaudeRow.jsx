import { weekdayName } from "../../dateUtils";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import { joinParts, plural } from "./planFormat";

// Shows nothing while loading: most days there are no proposals, and a
// placeholder that then disappears would make the page jump. onOpen goes to the
// screen where you approve or reject them.
export default function ClaudeRow({ proposals, onOpen }) {
    if (proposals.status === "error") {
        return (
            <ListGroup>
                <InlineError message={proposals.errorMsg} onRetry={proposals.reload} />
            </ListGroup>
        );
    }

    // I can make proposals too (proposedBy "ME").
    const pending = proposals.data ?? [];
    if (pending.length === 0) return null;

    // Only mine are waiting: a plain row, because purple means Claude.
    const fromClaude = pending.filter((p) => p.proposedBy === "CLAUDE");
    if (fromClaude.length === 0) {
        return (
            <ListGroup>
                <ListRow
                    title={`${plural(pending.length, "plan change")} waiting`}
                    navigates
                    onClick={onOpen}
                />
            </ListGroup>
        );
    }

    const [first] = fromClaude;
    return (
        <ListGroup>
            <ListRow
                dot="claude"
                title={`Claude has ${plural(fromClaude.length, "proposal")}`}
                subtitle={joinParts(first.dayOfWeek && weekdayName(first.dayOfWeek), first.changeReason)}
                navigates
                onClick={onOpen}
            />
        </ListGroup>
    );
}
