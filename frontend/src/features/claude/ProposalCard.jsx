import { weekdayName } from "../../dateUtils";
import Button from "../../ui/Button.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import { joinParts } from "../plan/planFormat";
import { diffPlans } from "./planDiff";
import "./ProposalCard.css";

const KINDS = { added: "Added", removed: "Removed", changed: "Changed" };

function ChangeRow({ title, lines, kind }) {
    return (
        <li className="proposal-card__change">
            <span className="proposal-card__change-text">
                <span>{title}</span>
                {lines.map((line) => (
                    <span key={line} className="proposal-card__line">
                        {line}
                    </span>
                ))}
            </span>
            {kind && <span className="proposal-card__kind">{KINDS[kind]}</span>}
        </li>
    );
}

// One pending proposal: who, why, what changes, and the two buttons.
// error: { message, hint, retryLabel, onRetry } | null
export default function ProposalCard({ proposal, isBusy, error, onApprove, onReject }) {
    const { isNew, day, exercises, isReordered } = diffPlans(proposal.previousPlan, proposal.newPlan);
    const isEmpty = !isNew && day.length === 0 && exercises.length === 0 && !isReordered;

    return (
        <section className="proposal-card">
            <div>
                {proposal.proposedBy === "CLAUDE" && (
                    <p className="proposal-card__claude">
                        <span className="proposal-card__dot" /> Claude
                    </p>
                )}
                <h2 className="proposal-card__title">
                    {joinParts(weekdayName(proposal.dayOfWeek), proposal.newPlan.name)}
                </h2>
                {isNew && <p className="proposal-card__note">New day</p>}
                {proposal.changeReason && (
                    <p className="proposal-card__reason">{proposal.changeReason}</p>
                )}
            </div>

            <ListGroup>
                {day.map(({ label, text }) => (
                    <ChangeRow key={label} title={label} lines={[text]} />
                ))}
                {exercises.map(({ key, kind, name, lines }) => (
                    <ChangeRow key={`${kind} ${key}`} title={name} lines={lines} kind={kind} />
                ))}
                {isReordered && (
                    <ChangeRow title="Exercise order" lines={["The exercises are in a new order"]} />
                )}
                {isEmpty && <ChangeRow title="Nothing changes on this day" lines={[]} />}
            </ListGroup>

            {error && (
                <div>
                    <ListGroup>
                        <InlineError
                            message={error.message}
                            retryLabel={error.retryLabel}
                            onRetry={error.onRetry}
                        />
                    </ListGroup>
                    {error.hint && <p className="proposal-card__hint">{error.hint}</p>}
                </div>
            )}

            <div className="proposal-card__actions">
                <Button block disabled={isBusy} onClick={onApprove}>
                    Approve
                </Button>
                <Button variant="plain" block disabled={isBusy} onClick={onReject}>
                    Reject
                </Button>
            </div>
        </section>
    );
}
