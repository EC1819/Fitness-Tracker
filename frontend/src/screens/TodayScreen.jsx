import { useState } from "react";
import { getUsername, initialsOf } from "../authToken";
import WorkoutForm from "../components/WorkoutForm.jsx";
import { formatLongDate, weekDates } from "../dateUtils";
import ClaudeRow from "../features/plan/ClaudeRow.jsx";
import ComingUpList from "../features/plan/ComingUpList.jsx";
import ThisWeekList from "../features/plan/ThisWeekList.jsx";
import TodayCard from "../features/plan/TodayCard.jsx";
import WeekStrip from "../features/plan/WeekStrip.jsx";
import { useApi } from "../hooks/useApi";
import { useToday } from "../hooks/useToday";
import Avatar from "../ui/Avatar.jsx";
import NavBar from "../ui/NavBar.jsx";
import Sheet from "../ui/Sheet.jsx";
import "./TodayScreen.css";

export default function TodayScreen({ onOpenProfile }) {
    const today = useToday();
    const week = weekDates(today);
    const monday = week[0];
    const sunday = week[6];

    // Each request stands alone, so one failing leaves the other sections
    // working. weekly and program are used by two sections but fetched once.
    const todayPlan = useApi(`/api/program/today?date=${today}`, { notFoundIsEmpty: true });
    const weekly = useApi(`/api/check-ins/weekly?weekStart=${monday}`);
    const climbs = useApi(`/api/climb-sessions?from=${monday}&to=${sunday}`);
    const program = useApi(`/api/program`);
    const proposals = useApi(`/api/program/proposals?status=PROPOSED`);

    // Closing the sheet keeps what you typed. Saving or cancelling finishes
    // the form, so the next one gets a new key, which makes React start a
    // fresh form. Key 0 means it was never opened.
    const [isFormOpen, setIsFormOpen] = useState(false);
    const [isFormFinished, setIsFormFinished] = useState(true);
    const [formKey, setFormKey] = useState(0);

    function openForm() {
        if (isFormFinished) {
            setFormKey((prev) => prev + 1);
            setIsFormFinished(false);
        }
        setIsFormOpen(true);
    }

    function finishForm() {
        setIsFormOpen(false);
        setIsFormFinished(true);
    }

    function handleWorkoutSaved() {
        finishForm();
        weekly.reload();
    }

    return (
        <>
            <NavBar
                title="Today"
                eyebrow={formatLongDate(today)}
                trailing={
                    <Avatar
                        initials={initialsOf(getUsername())}
                        label="Profile"
                        onClick={onOpenProfile}
                    />
                }
            />

            <div className="today-screen">
                <WeekStrip today={today} weekly={weekly} climbs={climbs} program={program} />
                <TodayCard key={today} program={todayPlan} onStartWorkout={openForm} />
                <ThisWeekList weekly={weekly} />
                <ClaudeRow proposals={proposals} />
                <ComingUpList today={today} program={program} />
            </div>

            <Sheet
                open={isFormOpen}
                onClose={() => setIsFormOpen(false)}
                title="Log workout"
                size="full"
                closeLabel="Close"
            >
                {formKey > 0 && (
                    <WorkoutForm key={formKey} onSaved={handleWorkoutSaved} onCancel={finishForm} />
                )}
            </Sheet>
        </>
    );
}
