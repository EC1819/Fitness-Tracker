import { useState } from "react";
import { addDays, formatFriendlyDate, weekDates } from "../../dateUtils";
import { formatFieldErrors } from "../../errorMessages";
import { useApi } from "../../hooks/useApi";
import { useToday } from "../../hooks/useToday";
import { jsonOptions, sendRequest } from "../../requests";
import Button from "../../ui/Button.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import NumberField from "../../ui/NumberField.jsx";
import SegmentedControl from "../../ui/SegmentedControl.jsx";
import Sheet from "../../ui/Sheet.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import TextArea from "../../ui/TextArea.jsx";
import {
    describeWeightChange,
    measureProblem,
    toCheckInForm,
    toCheckInRequest,
} from "./checkInLogic";
import "./CheckInSheet.css";

const WEEKS = [
    { value: "this", label: "This week" },
    { value: "last", label: "Last week" },
];
const LABELS = { averageWeightLbs: "Average weight", waistInches: "Waist", notes: "Notes" };

function saveCheckIn(monday, request) {
    return sendRequest(`/api/check-ins/${monday}`, jsonOptions("PUT", request)).then((res) => {
        if (res.ok) return;
        if (res.status !== 400) throw new Error(`Server error: ${res.status}`);
        return res.json().then((errors) => {
            throw new Error(formatFieldErrors(errors, LABELS).join(" "));
        });
    });
}

function CheckInForm({ onSaved }) {
    const thisMonday = weekDates(useToday())[0];
    const [week, setWeek] = useState("this");
    const monday = week === "this" ? thisMonday : addDays(thisMonday, -7);
    const report = useApi(`/api/check-ins/weekly?weekStart=${monday}`);

    // Only what you typed, per week, so switching weeks loses nothing. A week
    // you haven't touched shows what the server has.
    const [edits, setEdits] = useState({});
    const [isSaving, setIsSaving] = useState(false);
    const [errorMsg, setErrorMsg] = useState("");
    const [savedMonday, setSavedMonday] = useState(null);

    // While loading, nothing can be typed or saved: PUT replaces the whole
    // check-in, so saving before seeing it could wipe its notes.
    const isReady = report.status === "ready";
    const checkIn = report.data?.checkIn ?? null;
    const form = edits[monday] ?? toCheckInForm(checkIn);
    const weightProblem = measureProblem(form.weight);
    const waistProblem = measureProblem(form.waist);
    const isBlank = [form.weight, form.waist, form.notes].every((text) => text.trim() === "");
    const canSave = isReady && !isSaving && !weightProblem && !waistProblem && !(isBlank && !checkIn);
    const weightChange = describeWeightChange(checkIn?.weightChange);

    function change(values) {
        setErrorMsg("");
        setSavedMonday(null);
        setEdits((prev) => ({ ...prev, [monday]: { ...form, ...values } }));
    }

    function handleWeekChange(nextWeek) {
        setErrorMsg("");
        setWeek(nextWeek);
    }

    function handleSave() {
        setErrorMsg("");
        setIsSaving(true);
        saveCheckIn(monday, toCheckInRequest(form))
            .then(() => {
                // Back to what the server has, loaded again with the new change.
                setEdits((prev) => ({ ...prev, [monday]: undefined }));
                setSavedMonday(monday);
                report.reload();
                onSaved();
            })
            .catch((err) => setErrorMsg(err.message))
            .finally(() => setIsSaving(false));
    }

    return (
        <div className="check-in-sheet">
            <SegmentedControl
                label="Week"
                options={WEEKS}
                value={week}
                onChange={handleWeekChange}
                disabled={isSaving}
            />
            <div className="check-in-sheet__status">
                <p>Week of {formatFriendlyDate(monday, { includeYear: false })}</p>
                {weightChange && <p>{weightChange}</p>}
            </div>

            {report.status === "loading" && (
                <ListGroup aria-busy="true">
                    <Skeleton rows={4} />
                </ListGroup>
            )}
            {report.status === "error" && (
                <ListGroup>
                    <InlineError message={report.errorMsg} onRetry={report.reload} />
                </ListGroup>
            )}
            {isReady && (
                <div className="check-in-sheet__fields" inert={isSaving}>
                    <NumberField
                        label="Average weight"
                        unit="lb"
                        decimal
                        hint="From MacroFactor: More → Data Management"
                        error={weightProblem}
                        value={form.weight}
                        onChange={(weight) => change({ weight })}
                    />
                    <NumberField
                        label="Waist"
                        unit="in"
                        decimal
                        error={waistProblem}
                        value={form.waist}
                        onChange={(waist) => change({ waist })}
                    />
                    <TextArea
                        label="Notes"
                        value={form.notes}
                        onChange={(notes) => change({ notes })}
                    />
                    <Button size="large" block disabled={!canSave} onClick={handleSave}>
                        {isSaving ? "Saving" : "Save check-in"}
                    </Button>
                </div>
            )}

            {/* role="status": screen readers read the text when it changes. */}
            <p className="check-in-sheet__saved" role="status">
                {savedMonday === monday && "Check-in saved."}
            </p>
            {errorMsg && (
                <ListGroup>
                    <InlineError message={errorMsg} onRetry={canSave ? handleSave : undefined} />
                </ListGroup>
            )}
        </div>
    );
}

export default function CheckInSheet({ open, onClose, onSaved }) {
    // The form loads its data the first time the sheet opens, not with the
    // screen. After that it stays, so closing by accident loses no typing.
    const [hasOpened, setHasOpened] = useState(false);
    if (open && !hasOpened) setHasOpened(true);

    return (
        <Sheet open={open} onClose={onClose} title="Weekly check-in">
            {hasOpened && <CheckInForm onSaved={onSaved} />}
        </Sheet>
    );
}
