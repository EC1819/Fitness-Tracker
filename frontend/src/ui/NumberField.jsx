import { useId } from "react";
import "./NumberField.css";

// value and onChange use text, like the current forms: "" means empty, and
// the form turns it into a number when it saves.
// decimal picks the iPhone keypad with a decimal point; without it, digits only.
// compact is for table cells: centered, with the label only for screen readers.
// hint is a line of help under the box; an error takes its place.
// isInvalid shows the red outline without a message under it.
export default function NumberField({
    label,
    value,
    onChange,
    unit,
    decimal = false,
    hint,
    error,
    compact = false,
    isInvalid = false,
    ...rest
}) {
    const id = useId();
    const messageId = `${id}-message`;

    const classes = ["number-field"];
    if (error || isInvalid) classes.push("number-field--error");
    if (compact) classes.push("number-field--compact");

    return (
        <div className={classes.join(" ")}>
            <label className={compact ? "visually-hidden" : "number-field__label"} htmlFor={id}>
                {label}
            </label>
            <div className="number-field__box">
                <input
                    id={id}
                    className="number-field__input"
                    type="text"
                    inputMode={decimal ? "decimal" : "numeric"}
                    autoComplete="off"
                    value={value}
                    onChange={(e) => onChange(e.target.value)}
                    aria-invalid={error || isInvalid ? true : undefined}
                    aria-describedby={error || hint ? messageId : undefined}
                    {...rest}
                />
                {unit && <span className="number-field__unit">{unit}</span>}
            </div>
            {error && (
                <p className="number-field__error" id={messageId}>
                    {error}
                </p>
            )}
            {hint && !error && (
                <p className="number-field__hint" id={messageId}>
                    {hint}
                </p>
            )}
        </div>
    );
}
