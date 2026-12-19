import Sheet from "../../ui/Sheet.jsx";
import TextArea from "../../ui/TextArea.jsx";

// Today's note on one exercise. Every letter goes straight into the draft, so
// there is nothing to save here and closing loses nothing.
export default function NoteSheet({ open, exercise, onChange, onClose }) {
    return (
        <Sheet open={open} onClose={onClose} title="Note for today" subtitle={exercise.exerciseName}>
            <div className="active-workout__stack">
                <TextArea label="Note" value={exercise.note} onChange={onChange} />
                <p className="active-workout__footnote">
                    Saved with this workout. Next time it shows under &ldquo;Last time&rdquo;.
                </p>
            </div>
        </Sheet>
    );
}
