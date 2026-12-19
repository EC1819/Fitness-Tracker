import ChipGroup from "../../ui/ChipGroup.jsx";
import { REASON_OPTIONS } from "./exerciseTags";

// Why an exercise was replaced or skipped. One at most; tapping it again
// clears it. value is the reason, or null.
export default function ReasonChips({ value, onChange }) {
    return (
        <ChipGroup
            tone="accent"
            label="Reason (optional)"
            options={REASON_OPTIONS}
            selected={[value]}
            onToggle={(reason) => onChange(reason === value ? null : reason)}
        />
    );
}
