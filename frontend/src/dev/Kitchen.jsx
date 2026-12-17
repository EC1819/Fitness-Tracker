import { useState } from "react";
import { applyTheme } from "../theme";
import Button from "../ui/Button.jsx";
import Card from "../ui/Card.jsx";
import EmptyState from "../ui/EmptyState.jsx";
import Icon from "../ui/Icon.jsx";
import InlineError from "../ui/InlineError.jsx";
import ListGroup from "../ui/ListGroup.jsx";
import ListRow from "../ui/ListRow.jsx";
import NavBar from "../ui/NavBar.jsx";
import NumberField from "../ui/NumberField.jsx";
import SectionHeader from "../ui/SectionHeader.jsx";
import SegmentedControl from "../ui/SegmentedControl.jsx";
import Sheet from "../ui/Sheet.jsx";
import Skeleton from "../ui/Skeleton.jsx";
import TabBar from "../ui/TabBar.jsx";
import "./Kitchen.css";

const VARIANTS = ["filled", "tinted", "plain", "destructive"];
const SIZES = [
    { size: "large", label: "Large" },
    { size: "regular", label: "Regular" },
    { size: "small", label: "Small" },
];
const ICON_NAMES = [
    "calendar-blank",
    "barbell",
    "chart-line-up",
    "person",
    "user",
    "caret-left",
    "caret-right",
    "plus",
    "check",
    "x",
    "warning-circle",
    "trash",
];
const THEMES = [
    { value: "dark", label: "Dark" },
    { value: "light", label: "Light" },
];
const RANGES = ["1M", "3M", "6M", "1Y"].map((range) => ({ value: range, label: range }));
const KINDS = [
    { value: "lifts", label: "Lifts" },
    { value: "climbs", label: "Climbs" },
];

function Section({ title, children }) {
    return (
        <div>
            <SectionHeader>{title}</SectionHeader>
            <div className="kitchen__stack">{children}</div>
        </div>
    );
}

// Every primitive in every state, opened with ?kitchen=1. It breaks the
// "one filled button" and "one card" rules on purpose, to show them all.
export default function Kitchen() {
    const [theme, setTheme] = useState(() => document.documentElement.dataset.theme);
    const [activeTab, setActiveTab] = useState("today");
    const [range, setRange] = useState("3M");
    const [kind, setKind] = useState("lifts");
    const [weight, setWeight] = useState("185.5");
    const [reps, setReps] = useState("");
    const [badReps, setBadReps] = useState("-2");
    const [openSheet, setOpenSheet] = useState(null);
    const [taps, setTaps] = useState(0);

    const countTap = () => setTaps((prev) => prev + 1);
    const closeSheet = () => setOpenSheet(null);

    // Changes this page only: the saved theme stays as it was.
    function handleThemeChange(nextTheme) {
        applyTheme(nextTheme);
        setTheme(nextTheme);
    }

    return (
        <div className="kitchen">
            <NavBar
                title="Kitchen"
                subtitle={`Every primitive in every state · ${taps} taps`}
                trailing={<Button variant="plain" icon="user" aria-label="Profile" onClick={countTap} />}
            />

            <div className="kitchen__content">
                <Section title="Theme">
                    <SegmentedControl
                        label="Theme"
                        options={THEMES}
                        value={theme}
                        onChange={handleThemeChange}
                    />
                </Section>

                {VARIANTS.map((variant) => (
                    <Section key={variant} title={`Button · ${variant}`}>
                        {SIZES.map(({ size, label }) => (
                            <div key={size} className="kitchen__row">
                                <Button variant={variant} size={size} onClick={countTap}>
                                    {label}
                                </Button>
                                <Button variant={variant} size={size} data-pressed="">
                                    Pressed
                                </Button>
                                <Button variant={variant} size={size} disabled>
                                    Disabled
                                </Button>
                            </div>
                        ))}
                    </Section>
                ))}

                <Section title="Button · icon and full width">
                    <div className="kitchen__row">
                        <Button variant="tinted" icon="plus" onClick={countTap}>
                            Add set
                        </Button>
                        <Button variant="tinted" size="small" icon="plus" onClick={countTap}>
                            Log climb
                        </Button>
                        <Button variant="plain" icon="x" aria-label="Close" onClick={countTap} />
                    </div>
                    <Button size="large" block onClick={countTap}>
                        Start workout
                    </Button>
                </Section>

                <Section title="Icon · regular and fill">
                    <div className="kitchen__icons">
                        {ICON_NAMES.map((name) => (
                            <div key={name} className="kitchen__icon">
                                <span className="kitchen__icon-pair">
                                    <Icon name={name} />
                                    <Icon name={name} weight="fill" />
                                </span>
                                {name}
                            </div>
                        ))}
                    </div>
                </Section>

                <Section title="List group and rows">
                    <ListGroup>
                        <ListRow title="Title only" />
                        <ListRow title="With a value" value="180.5 lb" />
                        <ListRow title="With a subtitle" subtitle="Second line in footnote" />
                        <ListRow strong title="Strong title" subtitle="Headline weight" value="3 sets" />
                        <ListRow icon="barbell" title="Tappable" value="3" navigates onClick={countTap} />
                        <ListRow title="Pressed" navigates onClick={countTap} data-pressed="" />
                        <ListRow
                            title="A long title that wraps onto a second line instead of pushing the value away"
                            value="12"
                        />
                    </ListGroup>
                    <ListGroup>
                        <ListRow title="A group with one row" />
                    </ListGroup>
                </Section>

                <Section title="Card">
                    <Card>
                        <h3 className="t-title3">One unit you act on</h3>
                        <p className="t-subhead">At most one per screen.</p>
                        <Button size="large" block onClick={countTap}>
                            Start workout
                        </Button>
                    </Card>
                </Section>

                <Section title="Segmented control">
                    <SegmentedControl label="Range" options={RANGES} value={range} onChange={setRange} />
                    <SegmentedControl label="Kind" options={KINDS} value={kind} onChange={setKind} />
                    <SegmentedControl
                        label="Disabled example"
                        options={KINDS}
                        value="lifts"
                        onChange={setKind}
                        disabled
                    />
                </Section>

                <Section title="Number field">
                    <NumberField label="Weight" unit="lb" decimal value={weight} onChange={setWeight} />
                    <NumberField label="Reps (empty)" placeholder="0" value={reps} onChange={setReps} />
                    <NumberField
                        label="Reps (error)"
                        value={badReps}
                        onChange={setBadReps}
                        error="Reps must be greater than 0."
                    />
                    <NumberField label="Disabled" unit="lb" value="45" onChange={setWeight} disabled />
                </Section>

                <Section title="Skeleton">
                    <ListGroup aria-busy="true">
                        <Skeleton rows={2} />
                    </ListGroup>
                    <ListGroup aria-busy="true">
                        <Skeleton rows={2} subtitle />
                    </ListGroup>
                </Section>

                <Section title="Empty state">
                    <EmptyState
                        icon="barbell"
                        message="No workouts yet."
                        actionLabel="Log a workout"
                        onAction={countTap}
                    />
                    <EmptyState icon="chart-line-up" message="Log one more session to see a trend." />
                </Section>

                <Section title="Inline error">
                    <ListGroup>
                        <ListRow title="A row that loaded" />
                        <InlineError
                            message="Can't reach the server. Check your connection and try again."
                            onRetry={countTap}
                        />
                    </ListGroup>
                    <ListGroup>
                        <InlineError message="An error with no retry." />
                    </ListGroup>
                </Section>

                <Section title="Nav bar · with back">
                    <div className="kitchen__frame">
                        <NavBar
                            title="Bench press"
                            backLabel="Progress"
                            onBack={countTap}
                            trailing={
                                <Button variant="plain" onClick={countTap}>
                                    Edit
                                </Button>
                            }
                        />
                        <div className="kitchen__frame-body">
                            <p className="kitchen__note">Scroll this box to collapse the title.</p>
                        </div>
                    </div>
                </Section>

                <Section title="Sheet">
                    <div className="kitchen__row">
                        <Button variant="tinted" onClick={() => setOpenSheet("medium")}>
                            Medium
                        </Button>
                        <Button variant="tinted" onClick={() => setOpenSheet("full")}>
                            Full
                        </Button>
                        <Button variant="tinted" onClick={() => setOpenSheet("confirm")}>
                            Confirm
                        </Button>
                    </div>
                </Section>
            </div>

            <Sheet open={openSheet === "medium"} onClose={closeSheet} title="Add measurement">
                <div className="kitchen__stack">
                    <NumberField label="Weight" unit="lb" decimal value={weight} onChange={setWeight} />
                    <Button size="large" block onClick={closeSheet}>
                        Save
                    </Button>
                </div>
            </Sheet>

            <Sheet open={openSheet === "full"} onClose={closeSheet} title="Full height" size="full">
                <ListGroup>
                    {Array.from({ length: 24 }, (_, index) => (
                        <ListRow key={index} title={`Row ${index + 1}`} navigates onClick={countTap} />
                    ))}
                </ListGroup>
            </Sheet>

            <Sheet
                open={openSheet === "confirm"}
                onClose={closeSheet}
                title="Delete workout?"
                closeLabel="Cancel"
            >
                <div className="kitchen__stack">
                    <p className="t-body">This can't be undone.</p>
                    <Button variant="destructive" size="large" icon="trash" block onClick={closeSheet}>
                        Delete workout
                    </Button>
                </div>
            </Sheet>

            <TabBar activeTab={activeTab} onTabChange={setActiveTab} />
        </div>
    );
}
