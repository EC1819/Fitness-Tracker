import { useState } from "react";
import CheckButton from "../../ui/CheckButton.jsx";
import NumberField from "../../ui/NumberField.jsx";
import RecordNote from "./RecordNote.jsx";
import { isValidReps, isValidRir, isValidWeight, parseNumber } from "./workoutLogic";

// One line of the set table. previous is last time's same set, or undefined.
// suggestion is what blank cells show in grey and what the tick accepts.
// doneAs: the exercise's old name, when this set was done before a swap.
export default function SetRow({
    set,
    number,
    previous,
    suggestion,
    record,
    doneAs,
    onChange,
    onComplete,
    onReopen,
}) {
    const [isTried, setIsTried] = useState(false);

    const weight = parseNumber(set.weight === "" ? (suggestion.weight ?? "") : set.weight);
    const reps = parseNumber(set.reps === "" ? (suggestion.reps ?? "") : set.reps);
    const rir = parseNumber(set.rir);

    // Cells only turn red after you tried to check the set off.
    const isWeightBad = isTried && !isValidWeight(weight);
    const isRepsBad = isTried && !isValidReps(reps);
    const isRirBad = isTried && !isValidRir(set.rir);

    const previousText = previous ? `${previous.weightLbs} × ${previous.reps}` : "—";

    const doneAsNote = doneAs && <p className="set-table__note">Logged as {doneAs}</p>;

    function handleComplete() {
        if (!isValidWeight(weight) || !isValidReps(reps) || !isValidRir(set.rir)) {
            setIsTried(true);
            return;
        }
        setIsTried(false);
        onComplete({
            weight: String(weight),
            reps: String(reps),
            rir: rir === null ? "" : String(rir),
        });
    }

    // Done sets are plain text, so a stray tap can't change a logged number.
    if (set.isDone) {
        return (
            <div className="set-table__set" role="group" aria-label={`Set ${number}, done`}>
                <div className="set-table__row set-table__row--done">
                    <span className="set-table__number">{number}</span>
                    <span className="set-table__previous">{previousText}</span>
                    <span className="set-table__value">{set.weight}</span>
                    <span className="set-table__value">{set.reps}</span>
                    <span className="set-table__value">{set.rir || "–"}</span>
                    <CheckButton checked label={`Undo set ${number}`} onClick={onReopen} />
                </div>
                {doneAsNote}
                {record && (
                    <div className="set-table__note" role="status">
                        <RecordNote record={record} set={set} />
                    </div>
                )}
            </div>
        );
    }

    return (
        <div className="set-table__set" role="group" aria-label={`Set ${number}`}>
            <div className="set-table__row">
                <span className="set-table__number">{number}</span>
                {previous ? (
                    <button
                        type="button"
                        className="set-table__previous set-table__previous--button"
                        aria-label={`Copy last time: ${previousText}`}
                        onClick={() =>
                            onChange({ weight: String(previous.weightLbs), reps: String(previous.reps) })
                        }
                    >
                        {previousText}
                    </button>
                ) : (
                    <span className="set-table__previous">{previousText}</span>
                )}
                <NumberField
                    compact
                    decimal
                    label={`Weight in pounds, set ${number}`}
                    placeholder={suggestion.weight === null ? "" : String(suggestion.weight)}
                    value={set.weight}
                    onChange={(text) => onChange({ weight: text })}
                    isInvalid={isWeightBad}
                />
                <NumberField
                    compact
                    label={`Reps, set ${number}`}
                    placeholder={suggestion.reps === null ? "" : String(suggestion.reps)}
                    value={set.reps}
                    onChange={(text) => onChange({ reps: text })}
                    isInvalid={isRepsBad}
                />
                <NumberField
                    compact
                    label={`Reps in reserve, set ${number}`}
                    placeholder="–"
                    value={set.rir}
                    onChange={(text) => onChange({ rir: text })}
                    isInvalid={isRirBad}
                />
                <CheckButton checked={false} label={`Complete set ${number}`} onClick={handleComplete} />
            </div>
            {doneAsNote}
            {(isWeightBad || isRepsBad || isRirBad) && (
                <p className="set-table__note set-table__note--error" role="alert">
                    {isWeightBad
                        ? "Enter a weight (0 for bodyweight)."
                        : isRepsBad
                          ? "Enter the reps you did."
                          : "Reps in reserve must be a whole number, or blank."}
                </p>
            )}
        </div>
    );
}
