import Icon from "./Icon.jsx";
import "./ChipGroup.css";

// A row of small buttons that can be on or off. options: [{ value, label }],
// selected: the values that are on. onToggle(value) asks the parent to change
// one, so the parent decides whether several can be on at once.
// tone: "neutral" (tags, with a check when on) | "accent" (reasons, blue when on)
// An option with isExpanded (true or false) opens more choices below the row.
export default function ChipGroup({ label, options, selected, onToggle, tone = "neutral" }) {
    return (
        <div className={`chip-group chip-group--${tone}`} role="group" aria-label={label}>
            {options.map((option) => {
                const isOn = selected.includes(option.value);
                return (
                    <button
                        key={option.value}
                        type="button"
                        className={`chip-group__chip${isOn ? " chip-group__chip--on" : ""}`}
                        aria-pressed={isOn}
                        aria-expanded={option.isExpanded}
                        onClick={() => onToggle(option.value)}
                    >
                        {isOn && tone === "neutral" && <Icon name="check" size={16} />}
                        {option.label}
                    </button>
                );
            })}
        </div>
    );
}
