import { formatFriendlyDate } from "../../dateUtils";
import Button from "../../ui/Button.jsx";
import InfoRow from "../../ui/InfoRow.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import SegmentedControl from "../../ui/SegmentedControl.jsx";
import Sheet from "../../ui/Sheet.jsx";
import StatRow from "../../ui/StatRow.jsx";
import TextArea from "../../ui/TextArea.jsx";
import { joinParts, plural } from "../plan/planFormat";
import { isEquipmentReason, isPainTag, reasonText } from "./exerciseTags";
import { changeExercise } from "./workoutDraft";
import { countSets, durationSeconds, formatDuration, loggedSwaps } from "./workoutLogic";
import "./FinishSheet.css";

const SWAP_CHOICES = [
    { value: "once", label: "This time only" },
    { value: "plan", label: "Make it my plan" },
];

// ["Face pull", "Leg curl"] -> "Face pull and Leg curl"
function joinNames(exercises) {
    return new Intl.ListFormat("en").format(exercises.map((exercise) => exercise.exerciseName));
}

function SwapRow({ exercise, canChangePlan, onChange }) {
    return (
        <li className="finish-sheet__swap">
            <div>
                <p className="finish-sheet__name">{exercise.exerciseName}</p>
                <p className="finish-sheet__detail">
                    {joinParts(
                        `Replaces ${exercise.plannedExerciseName}`,
                        reasonText(exercise.changeReason)
                    )}
                </p>
            </div>
            {canChangePlan && (
                <SegmentedControl
                    label={`Keep ${exercise.exerciseName}?`}
                    options={SWAP_CHOICES}
                    value={exercise.makePlan ? "plan" : "once"}
                    onChange={(choice) => onChange(choice === "plan")}
                />
            )}
        </li>
    );
}

// The last look before saving. finishedAt: when you tapped Finish.
// saveError: { message, olderId } | null. With an olderId, the button replaces
// the version that is already on the server.
export default function FinishSheet({
    open,
    draft,
    prCount,
    finishedAt,
    isSaving,
    saveError,
    update,
    onSave,
    onDiscard,
    onClose,
}) {
    const { exercises } = draft;
    const { total, done } = countSets(exercises);
    const skipped = exercises.filter((exercise) => exercise.status === "SKIPPED");
    const swaps = loggedSwaps(exercises);
    const unlogged = exercises.filter(
        (exercise) => exercise.status === "DONE" && !exercise.sets.some((set) => set.isDone)
    );
    const painful = exercises.filter((exercise) => exercise.tags.some(isPainTag));

    const footer = (
        <div className="finish-sheet__footer">
            {saveError && (
                <ListGroup>
                    <InlineError
                        message={saveError.message}
                        retryLabel={saveError.olderId ? "Replace" : "Retry"}
                        onRetry={isSaving ? undefined : () => onSave(saveError.olderId)}
                    />
                </ListGroup>
            )}
            <Button size="large" block disabled={done === 0 || isSaving} onClick={() => onSave()}>
                {isSaving ? "Saving" : "Save workout"}
            </Button>
        </div>
    );

    return (
        <Sheet
            open={open}
            onClose={onClose}
            size="full"
            title={draft.name}
            subtitle={joinParts(
                formatFriendlyDate(draft.workoutDate, { includeYear: false }),
                formatDuration(durationSeconds(draft.startedAt, draft.finishedAt ?? finishedAt))
            )}
            closeLabel="Back"
            footer={footer}
        >
            {/* inert: nothing can be changed while the workout is being sent. */}
            <div className="active-workout__sections" inert={isSaving}>
                <StatRow
                    stats={[
                        { label: "Sets", value: `${done} / ${total}` },
                        { label: "PRs", value: prCount },
                        { label: "Skipped", value: skipped.length },
                    ]}
                />

                {(done === 0 || total > done || draft.wasSentBefore) && (
                    <ListGroup>
                        {draft.wasSentBefore && (
                            <InfoRow>
                                You already tried to save this workout before the app was updated. Check
                                Strength first: if it's there, discard this one.
                            </InfoRow>
                        )}
                        {done === 0 ? (
                            <InfoRow>Check off at least one set to save this workout.</InfoRow>
                        ) : (
                            total > done && (
                                <InfoRow>
                                    {plural(total - done, "set")} not checked off won't be saved.
                                    {unlogged.length > 0 &&
                                        ` Nothing is logged for ${joinNames(unlogged)}. Skip instead to keep the reason and notes.`}
                                </InfoRow>
                            )
                        )}
                    </ListGroup>
                )}

                {(swaps.length > 0 || skipped.length > 0) && (
                    <div>
                        <SectionHeader>Changes today</SectionHeader>
                        <ListGroup>
                            {swaps.map((exercise) => (
                                <SwapRow
                                    key={exercise.id}
                                    exercise={exercise}
                                    canChangePlan={draft.programDayId !== null}
                                    onChange={(makePlan) =>
                                        update((current) =>
                                            changeExercise(current, exercise.id, { makePlan })
                                        )
                                    }
                                />
                            ))}
                            {skipped.map((exercise) => (
                                <ListRow
                                    key={exercise.id}
                                    title={exercise.exerciseName}
                                    subtitle={joinParts(
                                        "Skipped",
                                        reasonText(exercise.changeReason),
                                        isEquipmentReason(exercise.changeReason) &&
                                            "doesn't count against your week"
                                    )}
                                />
                            ))}
                        </ListGroup>
                    </div>
                )}

                <TextArea
                    label="Notes (optional)"
                    value={draft.notes}
                    onChange={(notes) => update((current) => ({ ...current, notes }))}
                />

                {/* Fixed text (DESIGN.md, "Pain safety line"). Never generated. */}
                {painful.length > 0 && (
                    <ListGroup>
                        <InfoRow>
                            You tagged pain on {joinNames(painful)}. If it's sharp, getting worse, or
                            doesn't go away, stop that exercise and check with a qualified health
                            professional.
                        </InfoRow>
                    </ListGroup>
                )}

                <Button variant="destructive-plain" block onClick={onDiscard}>
                    Discard workout
                </Button>
            </div>
        </Sheet>
    );
}
