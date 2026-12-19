import { useId } from "react";
import "./NumberField.css";

// Several lines of text, with the same look as NumberField and TextField.
export default function TextArea({ label, value, onChange, rows = 3, ...rest }) {
    const id = useId();

    return (
        <div className="number-field">
            <label className="number-field__label" htmlFor={id}>
                {label}
            </label>
            <div className="number-field__box">
                <textarea
                    id={id}
                    className="number-field__input number-field__input--area"
                    rows={rows}
                    value={value}
                    onChange={(e) => onChange(e.target.value)}
                    {...rest}
                />
            </div>
        </div>
    );
}
