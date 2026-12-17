import Icon from "./Icon.jsx";
import "./CheckButton.css";

// A square tick box you can press. aria-pressed tells screen readers whether
// it's on.
export default function CheckButton({ checked, label, onClick }) {
    return (
        <button
            type="button"
            className={`check-button${checked ? " check-button--checked" : ""}`}
            aria-pressed={checked}
            aria-label={label}
            onClick={onClick}
        >
            <span className="check-button__box">
                <Icon name="check" size={20} />
            </span>
        </button>
    );
}
