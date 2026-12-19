import { useState } from "react";
import { weekdayName } from "../dateUtils";
import ProposalCard from "../features/claude/ProposalCard.jsx";
import { useApi } from "../hooks/useApi";
import { sendRequest } from "../requests";
import EmptyState from "../ui/EmptyState.jsx";
import InlineError from "../ui/InlineError.jsx";
import ListGroup from "../ui/ListGroup.jsx";
import Skeleton from "../ui/Skeleton.jsx";
import "./ProposalsScreen.css";

// What to show for an answer that isn't a success. canReload: asking again
// won't help, the list has to be loaded again.
function describeFailure(status, action, proposedBy) {
    if (status === 409 && action === "approve") {
        return {
            message: `This plan changed after ${proposedBy === "CLAUDE" ? "Claude" : "you"} made this proposal. Reload to see the latest plan.`,
            hint: "If it still can't be approved after that, reject it.",
            canReload: true,
        };
    }
    if (status === 409 || status === 404) {
        return { message: "This proposal was already decided.", canReload: true };
    }
    return { message: "Something went wrong on the server. Try again." };
}

// Opens from Today. Approving changes the plan; rejecting changes nothing.
export default function ProposalsScreen() {
    const proposals = useApi(`/api/program/proposals?status=PROPOSED`);
    // One decision at a time: the list is loaded again after each.
    const [isBusy, setIsBusy] = useState(false);
    // { id, action, message, hint, canReload } | null
    const [failure, setFailure] = useState(null);
    const [confirmation, setConfirmation] = useState("");

    function reload() {
        setFailure(null);
        proposals.reload();
    }

    // action: "approve" | "reject", also the last part of the address.
    function decide(proposal, action) {
        setIsBusy(true);
        setFailure(null);
        setConfirmation("");

        sendRequest(`/api/program/proposals/${proposal.id}/${action}`, { method: "POST" })
            .then((res) => {
                if (!res.ok) {
                    const details = describeFailure(res.status, action, proposal.proposedBy);
                    setFailure({ id: proposal.id, action, ...details });
                    return;
                }
                const day = weekdayName(proposal.dayOfWeek);
                setConfirmation(
                    action === "approve"
                        ? `Approved. ${day}'s plan is updated.`
                        : `Rejected. ${day}'s plan stays as it is.`
                );
                reload();
            })
            // No answer: it may have gone through, so look instead of repeating.
            .catch(() =>
                setFailure({
                    id: proposal.id,
                    action,
                    message: "The server didn't answer. Reload to see if your choice was saved.",
                    canReload: true,
                })
            )
            .finally(() => setIsBusy(false));
    }

    function errorFor(proposal) {
        if (failure?.id !== proposal.id) return null;
        return {
            message: failure.message,
            hint: failure.hint,
            retryLabel: failure.canReload ? "Reload" : "Retry",
            onRetry: failure.canReload ? reload : () => decide(proposal, failure.action),
        };
    }

    return (
        <div className="proposals-screen">
            {/* role="status": screen readers read the text when it changes. */}
            <p className="proposals-screen__confirmation" role="status">
                {confirmation}
            </p>

            {proposals.status === "loading" && (
                <ListGroup aria-busy="true">
                    <Skeleton rows={3} subtitle />
                </ListGroup>
            )}
            {proposals.status === "error" && (
                <ListGroup>
                    <InlineError message={proposals.errorMsg} onRetry={proposals.reload} />
                </ListGroup>
            )}
            {proposals.data?.length === 0 && (
                <EmptyState icon="check" message="No changes waiting" />
            )}
            {proposals.data?.map((proposal) => (
                <ProposalCard
                    key={proposal.id}
                    proposal={proposal}
                    isBusy={isBusy}
                    error={errorFor(proposal)}
                    onApprove={() => decide(proposal, "approve")}
                    onReject={() => decide(proposal, "reject")}
                />
            ))}
        </div>
    );
}
