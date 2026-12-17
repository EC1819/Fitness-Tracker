import { useId } from "react";
import "./NumberField.css";

// value and onChange use text, like the current forms: "" means empty, and
// the form turns it into a number when it saves.
// decimal picks the iPhone keypad with a decimal point; without it, digits only.
export default function NumberField({
    label,
    value,
    onChange,
    unit,
    decimal = false,
    error,
    ...rest
}) {
    const id = useId();
    const errorId = `${id}-error`;

    return (
        <div className={`number-field${error ? " number-field--error" : ""}`}>
            <label className="number-field__label" htmlFor={id}>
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
                    aria-invalid={error ? true : undefined}
                    aria-describedby={error ? errorId : undefined}
                    {...rest}
                />
                {unit && <span className="number-field__unit">{unit}</span>}
            </div>
            {error && (
                <p className="number-field__error" id={errorId}>
                    {error}
                </p>
            )}
        </div>
    );
}
