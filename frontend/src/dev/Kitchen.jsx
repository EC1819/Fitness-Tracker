import { useState } from "react";
import { applyTheme } from "../theme";
import Avatar from "../ui/Avatar.jsx";
import Button from "../ui/Button.jsx";
import Card from "../ui/Card.jsx";
import CheckButton from "../ui/CheckButton.jsx";
import ChipGroup from "../ui/ChipGroup.jsx";
import EmptyState from "../ui/EmptyState.jsx";
import ExpandableRows from "../ui/ExpandableRows.jsx";
import Icon from "../ui/Icon.jsx";
import InfoRow from "../ui/InfoRow.jsx";
import InlineError from "../ui/InlineError.jsx";
import ListGroup from "../ui/ListGroup.jsx";
import ListRow from "../ui/ListRow.jsx";
import NavBar from "../ui/NavBar.jsx";
import NumberField from "../ui/NumberField.jsx";
import ProgressLine from "../ui/ProgressLine.jsx";
import SectionHeader from "../ui/SectionHeader.jsx";
import SegmentedControl from "../ui/SegmentedControl.jsx";
import Sheet from "../ui/Sheet.jsx";
import Skeleton from "../ui/Skeleton.jsx";
import SkeletonCircle from "../ui/SkeletonCircle.jsx";
import StatRow from "../ui/StatRow.jsx";
import Stepper from "../ui/Stepper.jsx";
import TabBar from "../ui/TabBar.jsx";
import TextArea from "../ui/TextArea.jsx";
import TextField from "../ui/TextField.jsx";
import "./Kitchen.css";

const VARIANTS = ["filled", "tinted", "plain", "destructive", "destructive-plain"];
const SIZES = [
    { size: "large", label: "Large" },
    { size: "regular", label: "Regular" },
    { size: "small", label: "Small" },
];
const ICON_NAMES = [
    "calendar",
    "barbell",
    "mountains",
    "trend-up",
    "user",
    "caret-left",
    "caret-right",
    "plus",
    "minus",
    "check",
    "x",
    "warning-circle",
    "trash",
    "caret-down",
    "caret-up",
    "trophy",
    "dots-three",
    "arrows-left-right",
    "skip-forward",
    "push-pin",
    "info",
];
const THEMES = [
    { value: "dark", label: "Dark" },
    { value: "light", label: "Light" },
];
const RANGES = ["1M", "3M", "6M", "1Y"].map((range) => ({ value: range, label: range }));
const TAGS = ["Straps", "Belt", "Chalk", "Felt strong"].map((tag) => ({ value: tag, label: tag }));
const REASONS = ["Equipment busy", "Preference", "Other"].map((reason) => ({
    value: reason,
    label: reason,
}));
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
    const [name, setName] = useState("");
    const [note, setNote] = useState("");
    const [count, setCount] = useState(1);
    const [isChecked, setIsChecked] = useState(false);
    const [openSheet, setOpenSheet] = useState(null);
    const [taps, setTaps] = useState(0);
    const [tags, setTags] = useState(["Straps"]);
    const [reason, setReason] = useState("Equipment busy");

    const countTap = () => setTaps((prev) => prev + 1);
    const closeSheet = () => setOpenSheet(null);

    function handleTagToggle(tag) {
        setTags((prev) => (prev.includes(tag) ? prev.filter((on) => on !== tag) : [...prev, tag]));
    }

    // Changes this page only: the saved theme stays as it was.
    function handleThemeChange(nextTheme) {
        applyTheme(nextTheme);
        setTheme(nextTheme);
    }

    return (
        <div className="kitchen">
            <NavBar
                title="Kitchen"
                eyebrow="Eyebrow, above the title"
                subtitle={`Every primitive in every state · ${taps} taps`}
                trailing={<Avatar initials="M" label="Profile" onClick={countTap} />}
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

                <Section title="Avatar">
                    <div className="kitchen__row">
                        <Avatar initials="M" label="One initial" onClick={countTap} />
                        <Avatar initials="EC" label="Two initials" onClick={countTap} />
                        <Avatar initials="" label="No name" onClick={countTap} />
                    </div>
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
                    <ListGroup>
                        <ListRow dot="lift" title="Lift dot" />
                        <ListRow dot="climb" title="Climb dot" />
                        <ListRow
                            dot="claude"
                            title="Claude dot"
                            subtitle="A long subtitle stops after two lines, so a reason or a note that goes on and on can't push everything else off the screen."
                        />
                        <ListRow action title="Action row" onClick={countTap} />
                        <ListRow title="Disabled" onClick={countTap} disabled />
                    </ListGroup>
                </Section>

                <Section title="Expandable rows">
                    <ListGroup>
                        <ExpandableRows
                            items={["First", "Second", "Third", "Fourth"]}
                            limit={2}
                            renderRow={(item) => <ListRow key={item} title={item} />}
                        />
                    </ListGroup>
                </Section>

                <Section title="Card">
                    <Card>
                        <h3 className="t-title3">One unit you act on</h3>
                        <p className="t-subhead">At most one per screen.</p>
                        <ListGroup plain>
                            <ListRow title="A plain group" subtitle="No background of its own" />
                            <ListRow title="Inside the card" />
                        </ListGroup>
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

                <Section title="Chips · neutral, many at once">
                    <ChipGroup label="Tags" options={TAGS} selected={tags} onToggle={handleTagToggle} />
                </Section>

                <Section title="Chips · accent, one at a time">
                    <ChipGroup
                        tone="accent"
                        label="Reason"
                        options={REASONS}
                        selected={[reason]}
                        onToggle={(next) => setReason(next === reason ? null : next)}
                    />
                </Section>

                <Section title="Stat row">
                    <StatRow
                        stats={[
                            { label: "First", value: "12 / 18" },
                            { label: "Second", value: 2 },
                            { label: "Third", value: 0 },
                        ]}
                    />
                </Section>

                <Section title="Info row">
                    <ListGroup>
                        <InfoRow>Something to know. It is neutral, and it can wrap onto a second line.</InfoRow>
                    </ListGroup>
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
                    <NumberField
                        label="Waist (hint)"
                        hint="A line of help under the box"
                        value={weight}
                        onChange={setWeight}
                    />
                    <NumberField label="Disabled" unit="lb" value="45" onChange={setWeight} disabled />
                </Section>

                <Section title="Number field · compact">
                    <div className="kitchen__row">
                        <NumberField compact decimal label="Weight" value={weight} onChange={setWeight} />
                        <NumberField compact label="Reps" placeholder="10" value={reps} onChange={setReps} />
                        <NumberField compact isInvalid label="Invalid" value={badReps} onChange={setBadReps} />
                    </div>
                </Section>

                <Section title="Text field">
                    <TextField label="Name" placeholder="Placeholder" value={name} onChange={setName} />
                </Section>

                <Section title="Text area">
                    <TextArea label="Notes" placeholder="Placeholder" value={note} onChange={setNote} />
                </Section>

                <Section title="Stepper">
                    <Stepper label="Attempts" min={1} value={count} onChange={setCount} />
                </Section>

                <Section title="Check button">
                    <div className="kitchen__row">
                        <CheckButton checked={false} label="Always off" onClick={countTap} />
                        <CheckButton checked label="Always on" onClick={countTap} />
                        <CheckButton
                            checked={isChecked}
                            label="Try it"
                            onClick={() => setIsChecked((prev) => !prev)}
                        />
                    </div>
                </Section>

                <Section title="Progress line · thin and thick">
                    <ProgressLine label="Thin example" value={4} max={19} />
                    <ProgressLine thick label="Thick example" value={72} max={150} />
                </Section>

                <Section title="Skeleton">
                    <ListGroup aria-busy="true">
                        <Skeleton rows={2} />
                    </ListGroup>
                    <ListGroup aria-busy="true">
                        <Skeleton rows={2} subtitle />
                    </ListGroup>
                    <SkeletonCircle />
                </Section>

                <Section title="Empty state">
                    <EmptyState
                        icon="barbell"
                        message="No workouts yet."
                        actionLabel="Log a workout"
                        onAction={countTap}
                    />
                    <EmptyState icon="trend-up" message="Log one more session to see a trend." />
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
                        <InlineError
                            message="A button with another label."
                            retryLabel="Reload"
                            onRetry={countTap}
                        />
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

            <Sheet
                open={openSheet === "full"}
                onClose={closeSheet}
                title="Full height"
                subtitle="Subtitle"
                size="full"
                leading={
                    <Button variant="plain" icon="caret-down" aria-label="Hide" onClick={closeSheet} />
                }
                trailing={
                    <Button variant="plain" onClick={closeSheet}>
                        Finish
                    </Button>
                }
                progress={<ProgressLine label="Progress example" value={4} max={19} />}
                footer={<p className="kitchen__note">The footer stays in view. Swipe the header down to close.</p>}
            >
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
