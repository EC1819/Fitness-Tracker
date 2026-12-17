import { useState } from "react";
import { applyTheme, storeTheme } from "../theme";
import SectionHeader from "../ui/SectionHeader.jsx";
import SegmentedControl from "../ui/SegmentedControl.jsx";

const THEMES = [
    { value: "dark", label: "Dark" },
    { value: "light", label: "Light" },
];

export default function ThemePicker() {
    const [theme, setTheme] = useState(() => document.documentElement.dataset.theme);

    function handleChange(nextTheme) {
        applyTheme(nextTheme);
        storeTheme(nextTheme);
        setTheme(nextTheme);
    }

    return (
        <div>
            <SectionHeader>Theme</SectionHeader>
            <SegmentedControl label="Theme" options={THEMES} value={theme} onChange={handleChange} />
        </div>
    );
}
