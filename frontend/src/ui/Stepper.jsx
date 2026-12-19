import Button from "./Button.jsx";
import "./Stepper.css";

// A whole number with a minus and a plus button, for small counts you change
// by one or two.
export default function Stepper({ label, value, onChange, min = 0, max = 99 }) {
    return (
        <div className="stepper" role="group" aria-label={label}>
            <span className="stepper__label">{label}</span>
            <Button
                variant="tinted"
                icon="minus"
                aria-label={`Fewer: ${label}`}
                disabled={value <= min}
                onClick={() => onChange(value - 1)}
            />
            {/* aria-live: screen readers say the new number after each tap. */}
            <span className="stepper__value" aria-live="polite">
                {value}
            </span>
            <Button
                variant="tinted"
                icon="plus"
                aria-label={`More: ${label}`}
                disabled={value >= max}
                onClick={() => onChange(value + 1)}
            />
        </div>
    );
}
