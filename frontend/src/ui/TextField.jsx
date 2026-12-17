import { useId } from "react";
import "./NumberField.css";

// A text input with the same look as NumberField, so it shares its CSS.
export default function TextField({ label, value, onChange, ...rest }) {
    const id = useId();

    return (
        <div className="number-field">
            <label className="number-field__label" htmlFor={id}>
                {label}
            </label>
            <div className="number-field__box">
                <input
                    id={id}
                    className="number-field__input"
                    type="text"
                    autoComplete="off"
                    value={value}
                    onChange={(e) => onChange(e.target.value)}
                    {...rest}
                />
            </div>
        </div>
    );
}
