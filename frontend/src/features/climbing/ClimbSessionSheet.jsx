import { useState } from "react";
import { useToday } from "../../hooks/useToday";
import Button from "../../ui/Button.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import NumberField from "../../ui/NumberField.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import SegmentedControl from "../../ui/SegmentedControl.jsx";
import Sheet from "../../ui/Sheet.jsx";
import Stepper from "../../ui/Stepper.jsx";
import TextArea from "../../ui/TextArea.jsx";
import TextField from "../../ui/TextField.jsx";
import { joinParts, plural } from "../plan/planFormat";
import { addClimb, changeClimbDraft, removeClimb } from "./climbDraft";
import {
    climbResult,
    findProblem,
    flashesLabel,
    gradeLabel,
    GYMS,
    summarizeClimbs,
    toClimbRequest,
    triesLabel,
} from "./climbLogic";
import ClimbRow from "./ClimbRow.jsx";
import GradeGrid from "./GradeGrid.jsx";
import { deleteClimbSession, saveClimbSession } from "./saveClimbSession";
import "./ClimbSessionSheet.css";

const RESULTS = [
    { value: "sent", label: "Sent" },
    { value: "notYet", label: "Not yet" },
];

// "Add V3 · 2 tries · Sent"
function addLabel({ grade, attempts, sent }) {
    if (grade === null) return "Choose a grade";
    return `Add ${joinParts(gradeLabel(grade), triesLabel(attempts), climbResult({ attempts, sent }))}`;
}

// The climbing session being logged. Like the workout logger it owns no data:
// everything is in the draft, which the phone keeps.
export default function ClimbSessionSheet({
    open,
    draft,
    isStored,
    update,
    onHide,
    onSaved,
    onDiscard,
}) {
    const today = useToday();
    const [isSaving, setIsSaving] = useState(false);
    // { message, olderId, isFieldProblem } | null
    const [saveError, setSaveError] = useState(null);
    const [isDiscardOpen, setIsDiscardOpen] = useState(false);
    // The climb to highlight: only one added just now, not a restored one.
    const [newestId, setNewestId] = useState(null);

    const totals = summarizeClimbs(draft.climbs);

    function change(values) {
        // A message about a wrong field goes away once you change something.
        // After a failed save the Retry button has to stay.
        if (saveError?.isFieldProblem) setSaveError(null);
        update((current) => changeClimbDraft(current, values));
    }

    function handleAdd() {
        setNewestId(draft.nextId);
        update(addClimb);
    }

    // olderId: an earlier version on the server that this one replaces. It's
    // deleted first, so the session is never there twice. If the save after it
    // fails, everything is still in the draft.
    function save(olderId) {
        const problem = findProblem(draft, today);
        if (problem) {
            setSaveError({ message: problem, isFieldProblem: true });
            return;
        }

        const request = toClimbRequest(draft);
        setSaveError(null);
        setIsSaving(true);

        const start = olderId ? deleteClimbSession(olderId) : Promise.resolve();
        start
            .then(() =>
                saveClimbSession(request, {
                    sentRequest: olderId ? null : draft.sentRequest,
                    // Noted before sending, so it's remembered even if the app
                    // dies now.
                    onSend: () => update((current) => ({ ...current, sentRequest: request })),
                })
            )
            .then(() => onSaved({ ...totals, gym: draft.gym }))
            .catch((err) => {
                setIsSaving(false);
                if (err.isRefused) update((current) => ({ ...current, sentRequest: null }));
                setSaveError({ message: err.message, olderId: err.olderId });
            });
    }

    const footer = saveError && (
        <ListGroup>
            <InlineError
                message={saveError.message}
                retryLabel={saveError.olderId ? "Replace" : "Retry"}
                onRetry={saveError.isFieldProblem ? undefined : () => save(saveError.olderId)}
            />
        </ListGroup>
    );

    return (
        <>
            <Sheet
                open={open}
                onClose={onHide}
                size="full"
                title="Climbing session"
                leading={
                    <Button
                        variant="plain"
                        icon="caret-down"
                        aria-label="Hide climbing session"
                        onClick={onHide}
                    />
                }
                trailing={
                    <Button
                        variant="plain"
                        disabled={draft.climbs.length === 0 || isSaving}
                        onClick={() => save()}
                    >
                        {isSaving ? "Saving" : "Save"}
                    </Button>
                }
                footer={footer}
            >
                {/* inert: nothing can be changed while the session is being sent. */}
                <div className="climb-session-sheet" inert={isSaving}>
                    {!isStored && (
                        <ListGroup>
                            <InlineError message="This phone isn't saving your session. Keep the app open until you save it." />
                        </ListGroup>
                    )}

                    <div className="climb-session-sheet__stack">
                        <TextField
                            label="Date"
                            type="date"
                            max={today}
                            value={draft.sessionDate}
                            onChange={(sessionDate) => change({ sessionDate })}
                        />
                        <SegmentedControl
                            label="Gym"
                            options={GYMS}
                            value={draft.gym}
                            onChange={(gym) => change({ gym })}
                        />
                    </div>

                    <div>
                        <SectionHeader>Add a climb</SectionHeader>
                        <div className="climb-session-sheet__stack">
                            <GradeGrid value={draft.grade} onChange={(grade) => change({ grade })} />
                            <Stepper
                                label="Attempts"
                                min={1}
                                value={draft.attempts}
                                onChange={(attempts) => change({ attempts })}
                            />
                            <SegmentedControl
                                label="Result"
                                options={RESULTS}
                                value={draft.sent ? "sent" : "notYet"}
                                onChange={(result) => change({ sent: result === "sent" })}
                            />
                            <Button
                                variant="tinted"
                                size="large"
                                block
                                disabled={draft.grade === null}
                                onClick={handleAdd}
                            >
                                {addLabel(draft)}
                            </Button>
                        </div>
                    </div>

                    <div>
                        <SectionHeader>This session</SectionHeader>
                        {draft.climbs.length === 0 ? (
                            <p className="climb-session-sheet__note">No climbs added yet.</p>
                        ) : (
                            <>
                                <p className="climb-session-sheet__note">
                                    {joinParts(
                                        plural(totals.sends, "send"),
                                        flashesLabel(totals.flashes),
                                        totals.hardest !== null && `hardest ${gradeLabel(totals.hardest)}`
                                    )}
                                </p>
                                <ListGroup>
                                    {draft.climbs.toReversed().map((climb) => (
                                        <ClimbRow
                                            key={climb.id}
                                            climb={climb}
                                            isNew={climb.id === newestId}
                                            onRemove={() =>
                                                update((current) => removeClimb(current, climb.id))
                                            }
                                        />
                                    ))}
                                </ListGroup>
                            </>
                        )}
                    </div>

                    <div className="climb-session-sheet__stack">
                        <NumberField
                            label="Duration (optional)"
                            unit="min"
                            maxLength={4}
                            value={draft.duration}
                            onChange={(duration) => change({ duration })}
                        />
                        <TextArea
                            label="Notes (optional)"
                            value={draft.notes}
                            onChange={(notes) => change({ notes })}
                        />
                        <Button variant="plain" block onClick={() => setIsDiscardOpen(true)}>
                            Discard session
                        </Button>
                    </div>
                </div>
            </Sheet>

            <Sheet
                open={isDiscardOpen}
                onClose={() => setIsDiscardOpen(false)}
                title="Discard session?"
                closeLabel="Cancel"
            >
                <div className="climb-session-sheet__stack">
                    <p className="t-body">
                        {draft.climbs.length > 0
                            ? `This deletes the ${plural(draft.climbs.length, "climb")} you added. It can't be undone.`
                            : "You haven't added any climbs yet."}
                    </p>
                    <Button variant="destructive" size="large" icon="trash" block onClick={onDiscard}>
                        Discard session
                    </Button>
                </div>
            </Sheet>
        </>
    );
}
