import { useState } from "react";
import Modal from "../components/Modal.jsx";
import WorkoutForm from "../components/WorkoutForm.jsx";
import WorkoutHistory from "../features/workout/WorkoutHistory.jsx";
import { useApi } from "../hooks/useApi";
import Button from "../ui/Button.jsx";
import EmptyState from "../ui/EmptyState.jsx";
import InlineError from "../ui/InlineError.jsx";
import ListGroup from "../ui/ListGroup.jsx";
import Skeleton from "../ui/Skeleton.jsx";
import "./WorkoutsScreen.css";

export default function WorkoutsScreen() {
    const history = useApi(`/api/workouts`);
    const [isAddOpen, setIsAddOpen] = useState(false);

    const workouts = history.data ?? [];
    const isEmpty = history.status === "ready" && workouts.length === 0;

    function handleSaved() {
        setIsAddOpen(false);
        history.reload();
    }

    return (
        <div className="workouts-screen">
            {isEmpty ? (
                <EmptyState
                    icon="barbell"
                    message="No workouts yet."
                    actionLabel="Add workout"
                    onAction={() => setIsAddOpen(true)}
                />
            ) : (
                <Button variant="tinted" icon="plus" block onClick={() => setIsAddOpen(true)}>
                    Add workout
                </Button>
            )}
            {history.status === "loading" && (
                <ListGroup aria-busy="true">
                    <Skeleton rows={4} subtitle />
                </ListGroup>
            )}
            {history.status === "error" && (
                <ListGroup>
                    <InlineError message={history.errorMsg} onRetry={history.reload} />
                </ListGroup>
            )}
            {workouts.length > 0 && <WorkoutHistory workouts={workouts} onDeleted={history.reload} />}

            {isAddOpen && (
                <Modal title="Add Workout">
                    <WorkoutForm onSaved={handleSaved} onCancel={() => setIsAddOpen(false)} />
                </Modal>
            )}
        </div>
    );
}
