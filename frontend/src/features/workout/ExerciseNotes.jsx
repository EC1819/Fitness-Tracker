import { useState } from "react";
import { formatShortDate } from "../../dateUtils";
import ChipGroup from "../../ui/ChipGroup.jsx";
import Icon from "../../ui/Icon.jsx";
import { joinParts } from "../plan/planFormat";
import { isPainTag, PAIN_AREAS, painLabel, TAGS, tagsText } from "./exerciseTags";
import "./ExerciseNotes.css";

const PAIN = "pain";

// Under an exercise's target: the pinned note, what you noted last time,
// today's note and the tags. pinnedNote and lastNote are missing when there
// are none, or when they couldn't be loaded.
export default function ExerciseNotes({ exercise, pinnedNote, lastNote, onChangeTags }) {
    const [isPainOpen, setIsPainOpen] = useState(false);
    const { tags } = exercise;
    const note = exercise.note.trim();

    // "Pain" alone isn't a tag. The chip only opens the areas, and is on when
    // at least one area is.
    const options = [...TAGS, { value: PAIN, label: painLabel(tags), isExpanded: isPainOpen }];
    const selected = tags.some(isPainTag) ? [...tags, PAIN] : tags;

    function handleToggle(tag) {
        if (tag === PAIN) setIsPainOpen((prev) => !prev);
        else onChangeTags(tags.includes(tag) ? tags.filter((on) => on !== tag) : [...tags, tag]);
    }

    return (
        <div className="exercise-notes">
            {pinnedNote && (
                <p className="exercise-notes__line exercise-notes__pinned">
                    <Icon name="push-pin" size={16} label="Pinned note" />
                    {pinnedNote.note}
                </p>
            )}
            {lastNote && (
                <p className="exercise-notes__line">
                    <span className="exercise-notes__label">Last time</span> ·{" "}
                    {joinParts(
                        formatShortDate(lastNote.workoutDate),
                        tagsText(lastNote.tags),
                        lastNote.note && `‘${lastNote.note}’`
                    )}
                </p>
            )}
            {note && <p className="exercise-notes__line exercise-notes__today">{note}</p>}
            <div className="exercise-notes__tags">
                <ChipGroup label="Tags" options={options} selected={selected} onToggle={handleToggle} />
                {isPainOpen && (
                    <>
                        <p className="exercise-notes__line">Where does it hurt?</p>
                        <ChipGroup
                            label="Body area"
                            options={PAIN_AREAS}
                            selected={tags}
                            onToggle={handleToggle}
                        />
                    </>
                )}
            </div>
        </div>
    );
}
