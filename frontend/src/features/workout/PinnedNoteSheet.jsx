import { useState } from "react";
import Button from "../../ui/Button.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import Sheet from "../../ui/Sheet.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import TextArea from "../../ui/TextArea.jsx";
import { clearPinnedNote, savePinnedNote } from "./pinnedNotes";
import { isSameExercise } from "./workoutLogic";

// The standing cue of an exercise. It belongs to the exercise's name, not to
// this workout, so it's saved right away.
// pinnedNotes is the useApi result for all of them.
export default function PinnedNoteSheet({ open, exerciseName, pinnedNotes, onClose }) {
    // What you typed, or null as long as you haven't: then it shows the saved one.
    const [typed, setTyped] = useState(null);
    const [isSaving, setIsSaving] = useState(false);
    // { message, retry } | null
    const [error, setError] = useState(null);

    const saved = (pinnedNotes.data ?? []).find((note) =>
        isSameExercise(note.exerciseName, exerciseName)
    );
    const text = typed ?? saved?.note ?? "";
    // Saving replaces the note, so first see what is there.
    const canSave =
        pinnedNotes.status === "ready" && !isSaving && text.trim() !== "" && text.trim() !== saved?.note;

    // On success the parent's list is loaded again and the sheet closes.
    function send(request) {
        setError(null);
        setIsSaving(true);
        request()
            .then(() => {
                pinnedNotes.reload();
                onClose();
            })
            .catch((err) => {
                setIsSaving(false);
                setError({ message: err.message, retry: () => send(request) });
            });
    }

    function handleChange(next) {
        setTyped(next);
        setError(null);
    }

    return (
        <Sheet
            open={open}
            onClose={onClose}
            title="Pinned note"
            subtitle={exerciseName}
            leading={
                <Button variant="plain" onClick={onClose}>
                    Cancel
                </Button>
            }
            trailing={
                <Button
                    variant="plain"
                    disabled={!canSave}
                    onClick={() => send(() => savePinnedNote(exerciseName, text.trim()))}
                >
                    {isSaving ? "Saving" : "Save"}
                </Button>
            }
        >
            {/* Also while it reloads after saving: the sheet is sliding shut then. */}
            {pinnedNotes.status === "loading" && (
                <ListGroup aria-busy="true">
                    <Skeleton rows={2} />
                </ListGroup>
            )}
            {pinnedNotes.status === "error" && (
                <ListGroup>
                    <InlineError
                        message={`Couldn't load your pinned notes. ${pinnedNotes.errorMsg}`}
                        onRetry={pinnedNotes.reload}
                    />
                </ListGroup>
            )}
            {pinnedNotes.status === "ready" && (
                <div className="active-workout__stack" inert={isSaving}>
                    <TextArea
                        label="Shows every time this exercise comes up"
                        placeholder="Seat 4, pins at 6"
                        value={text}
                        onChange={handleChange}
                    />
                    {error && (
                        <ListGroup>
                            <InlineError message={error.message} onRetry={error.retry} />
                        </ListGroup>
                    )}
                    {saved && (
                        <Button
                            variant="plain"
                            block
                            onClick={() => send(() => clearPinnedNote(exerciseName))}
                        >
                            Clear pinned note
                        </Button>
                    )}
                </div>
            )}
        </Sheet>
    );
}
