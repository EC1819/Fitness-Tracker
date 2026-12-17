import { useState } from "react";
import { exerciseNameKey } from "../../exerciseNames";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import Sheet from "../../ui/Sheet.jsx";
import TextField from "../../ui/TextField.jsx";

// The backend allows exercise names up to 100 characters.
const MAX_NAME_LENGTH = 100;

// names: exercises from the plan and past workouts. Anything else can be
// typed in.
export default function AddExerciseSheet({ open, names, onAdd, onClose }) {
    const [search, setSearch] = useState("");

    const typed = search.trim().replace(/\s+/g, " ");
    const key = exerciseNameKey(search);
    const matches = names.filter((name) => exerciseNameKey(name).includes(key));
    const isNew = typed !== "" && !names.some((name) => exerciseNameKey(name) === key);

    function handleClose() {
        setSearch("");
        onClose();
    }

    function handlePick(name) {
        onAdd(name);
        handleClose();
    }

    return (
        <Sheet open={open} onClose={handleClose} title="Add exercise" size="full" closeLabel="Cancel">
            <div className="active-workout__stack">
                <TextField
                    label="Find or type a name"
                    maxLength={MAX_NAME_LENGTH}
                    value={search}
                    onChange={setSearch}
                />
                {(isNew || matches.length > 0) && (
                    <ListGroup>
                        {isNew && (
                            <ListRow action title={`Add "${typed}"`} onClick={() => handlePick(typed)} />
                        )}
                        {matches.map((name) => (
                            <ListRow key={name} title={name} onClick={() => handlePick(name)} />
                        ))}
                    </ListGroup>
                )}
            </div>
        </Sheet>
    );
}
