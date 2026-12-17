import { weekdayName } from "../../dateUtils";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import { joinParts, plural } from "./planFormat";

// Shows nothing while loading: most days there are no proposals, and a
// placeholder that then disappears would make the page jump.
export default function ClaudeRow({ proposals }) {
    if (proposals.status === "error") {
        return (
            <ListGroup>
                <InlineError message={proposals.errorMsg} onRetry={proposals.reload} />
            </ListGroup>
        );
    }

    // I can make proposals too (proposedBy "ME"); those aren't Claude's.
    const fromClaude = (proposals.data ?? []).filter((p) => p.proposedBy === "CLAUDE");
    if (fromClaude.length === 0) return null;

    const [first] = fromClaude;
    return (
        <ListGroup>
            <ListRow
                dot="claude"
                title={`Claude has ${plural(fromClaude.length, "proposal")}`}
                subtitle={joinParts(first.dayOfWeek && weekdayName(first.dayOfWeek), first.changeReason)}
            />
        </ListGroup>
    );
}
