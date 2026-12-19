import { useState } from "react";
import { formatShortDate } from "../../dateUtils";
import { exerciseNameKey } from "../../exerciseNames";
import Button from "../../ui/Button.jsx";
import EmptyState from "../../ui/EmptyState.jsx";
import Icon from "../../ui/Icon.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import Sheet from "../../ui/Sheet.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import TextField from "../../ui/TextField.jsx";
import { joinParts, plural, range } from "../plan/planFormat";
import ReasonChips from "./ReasonChips.jsx";
import { isSameExercise, recentExercises, setText, topSet } from "./workoutLogic";
import "./ReplaceExerciseSheet.css";

// The backend allows exercise names up to 100 characters.
const MAX_NAME_LENGTH = 100;
const RECENT_SHOWN = 10;

// Pick another exercise for a slot.
// alternatives: names the plan suggests. names: everything to search in.
// workouts: the useApi result for the history.
export default function ReplaceExerciseSheet({
    open,
    exercise,
    alternatives,
    names,
    workouts,
    onReplace,
    onClose,
}) {
    const [search, setSearch] = useState("");
    const [picked, setPicked] = useState(null);
    const [reason, setReason] = useState(null);

    const { target } = exercise;
    const doneCount = exercise.sets.filter((set) => set.isDone && !set.doneAs).length;
    const isCurrent = (name) => isSameExercise(name, exercise.exerciseName);

    const history = recentExercises(workouts.data ?? []);
    const lastByName = new Map(history.map((last) => [exerciseNameKey(last.exerciseName), last]));
    const recent = history
        .map((last) => last.exerciseName)
        .filter((name) => !isCurrent(name) && !alternatives.some((other) => isSameExercise(other, name)))
        .slice(0, RECENT_SHOWN);

    const typed = search.trim().replace(/\s+/g, " ");
    const key = exerciseNameKey(search);
    const matches = names.filter((name) => exerciseNameKey(name).includes(key) && !isCurrent(name));
    const isNew = typed !== "" && !names.some((name) => isSameExercise(name, typed));

    function renderRow(name, title = name) {
        const last = lastByName.get(exerciseNameKey(name));
        const top = last && topSet(last.sets);
        const isPicked = picked !== null && isSameExercise(picked, name);
        return (
            <ListRow
                key={name}
                title={title}
                subtitle={
                    last &&
                    `Last: ${setText(top.weightLbs, top.reps)} · ${formatShortDate(last.workoutDate)}`
                }
                value={
                    isPicked ? (
                        <span className="replace-exercise__check">
                            <Icon name="check" size={20} />
                        </span>
                    ) : undefined
                }
                aria-pressed={isPicked}
                onClick={() => setPicked(name)}
            />
        );
    }

    const footer = (
        <div className="replace-exercise__footer">
            {/* Only a planned exercise has a plan to differ from. */}
            {exercise.plannedExerciseName !== null && <ReasonChips value={reason} onChange={setReason} />}
            <Button
                size="large"
                block
                disabled={picked === null}
                onClick={() => onReplace(picked, reason)}
            >
                <span className="replace-exercise__label">
                    {picked === null ? "Choose an exercise" : `Replace with ${picked}`}
                </span>
            </Button>
        </div>
    );

    return (
        <Sheet
            open={open}
            onClose={onClose}
            title="Replace exercise"
            subtitle={joinParts(
                `For ${exercise.exerciseName}`,
                target && `${target.sets} × ${range(target.repMin, target.repMax)}`
            )}
            size="full"
            closeLabel="Cancel"
            footer={footer}
        >
            <div className="active-workout__sections">
                <TextField
                    label="Find or type a name"
                    maxLength={MAX_NAME_LENGTH}
                    value={search}
                    onChange={setSearch}
                />
                {doneCount > 0 && (
                    <p className="active-workout__footnote">
                        The {plural(doneCount, "set")} you did will stay logged as {exercise.exerciseName}.
                    </p>
                )}

                {typed !== "" && (isNew || matches.length > 0) && (
                    <div>
                        <SectionHeader>Results</SectionHeader>
                        <ListGroup>
                            {isNew && renderRow(typed, `Use "${typed}"`)}
                            {matches.map((name) => renderRow(name))}
                        </ListGroup>
                    </div>
                )}
                {typed !== "" && !isNew && matches.length === 0 && (
                    <p className="active-workout__footnote">That's the exercise you're replacing.</p>
                )}

                {typed === "" && alternatives.length > 0 && (
                    <div>
                        <SectionHeader>Your alternatives</SectionHeader>
                        <ListGroup>{alternatives.map((name) => renderRow(name))}</ListGroup>
                    </div>
                )}

                {/* "Suggested by Claude" goes here, between the alternatives and
                    Recent, with a purple header and dot (DESIGN.md, "Replace
                    picker"). The backend has no suggestions yet. */}

                {typed === "" && workouts.status === "loading" && (
                    <ListGroup aria-busy="true">
                        <Skeleton rows={4} subtitle />
                    </ListGroup>
                )}
                {typed === "" && workouts.status === "error" && (
                    <ListGroup>
                        <InlineError
                            message="Couldn't load your recent exercises."
                            onRetry={workouts.reload}
                        />
                    </ListGroup>
                )}
                {typed === "" && recent.length > 0 && (
                    <div>
                        <SectionHeader>Recent</SectionHeader>
                        <ListGroup>{recent.map((name) => renderRow(name))}</ListGroup>
                    </div>
                )}
                {typed === "" &&
                    workouts.status === "ready" &&
                    recent.length === 0 &&
                    alternatives.length === 0 && (
                        <EmptyState icon="barbell" message="No other exercises yet. Type a name above." />
                    )}
            </div>
        </Sheet>
    );
}
