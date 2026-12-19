import { joinParts } from "../plan/planFormat";

// The fixed words for tags and reasons. The values are the backend's own;
// anything else is refused with a 400.

export const TAGS = [
    { value: "wrist_wraps", label: "Wrist wraps" },
    { value: "belt", label: "Belt" },
    { value: "straps", label: "Straps" },
    { value: "sleeves", label: "Sleeves" },
    { value: "chalk", label: "Chalk" },
    { value: "felt_strong", label: "Felt strong" },
    { value: "felt_off", label: "Felt off" },
];

// Pain is always saved with a body area: "pain:wrist".
export const PAIN_AREAS = [
    { value: "pain:wrist", label: "Wrist" },
    { value: "pain:elbow", label: "Elbow" },
    { value: "pain:shoulder", label: "Shoulder" },
    { value: "pain:low_back", label: "Low back" },
    { value: "pain:knee", label: "Knee" },
    { value: "pain:finger", label: "Finger" },
    { value: "pain:other", label: "Other" },
];

export function isPainTag(tag) {
    return tag.startsWith("pain:");
}

// ["pain:low_back", "pain:knee"] -> "Pain: low back, knee", and [] -> "Pain"
export function painLabel(tags) {
    const areas = PAIN_AREAS.filter((area) => tags.includes(area.value)).map((area) =>
        area.label.toLowerCase()
    );
    return areas.length === 0 ? "Pain" : `Pain: ${areas.join(", ")}`;
}

// "Straps · Pain: wrist", or "" without tags.
export function tagsText(tags) {
    const labels = TAGS.filter((tag) => tags.includes(tag.value)).map((tag) => tag.label);
    return joinParts(...labels, tags.some(isPainTag) && painLabel(tags));
}

// label is short, for the chips. text is for a line of its own.
const REASONS = [
    { value: "EQUIPMENT_BUSY", label: "Equipment busy", text: "Equipment busy" },
    { value: "EQUIPMENT_UNAVAILABLE", label: "Unavailable", text: "Equipment unavailable" },
    { value: "PAIN", label: "Pain", text: "Pain" },
    { value: "PREFERENCE", label: "Preference", text: "Preference" },
    { value: "OTHER", label: "Other", text: "Other reason" },
];

export const REASON_OPTIONS = REASONS.map(({ value, label }) => ({ value, label }));

// null without a reason.
export function reasonText(reason) {
    return REASONS.find(({ value }) => value === reason)?.text ?? null;
}

export function isEquipmentReason(reason) {
    return reason === "EQUIPMENT_BUSY" || reason === "EQUIPMENT_UNAVAILABLE";
}
