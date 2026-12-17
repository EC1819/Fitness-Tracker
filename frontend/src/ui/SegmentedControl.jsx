import { useId } from "react";
import "./SegmentedControl.css";

// options: [{ value, label }]. These are radio buttons underneath, so the
// arrow keys and screen readers work without extra code.
export default function SegmentedControl({ label, options, value, onChange, disabled = false }) {
    const name = useId();
    const selectedIndex = options.findIndex((option) => option.value === value);

    return (
        <div
            className="segmented-control"
            role="radiogroup"
            aria-label={label}
            style={{ "--count": options.length, "--index": selectedIndex }}
        >
            {selectedIndex >= 0 && <span className="segmented-control__thumb" />}
            {options.map((option) => (
                <label key={option.value} className="segmented-control__option">
                    <input
                        type="radio"
                        className="segmented-control__input"
                        name={name}
                        value={option.value}
                        checked={option.value === value}
                        disabled={disabled}
                        onChange={() => onChange(option.value)}
                    />
                    <span className="segmented-control__label">{option.label}</span>
                </label>
            ))}
        </div>
    );
}
