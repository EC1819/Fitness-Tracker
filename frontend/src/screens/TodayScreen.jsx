import { useState } from "react";
import { getUsername, initialsOf } from "../authToken";
import { formatLongDate, weekDates } from "../dateUtils";
import CheckInSheet from "../features/body/CheckInSheet.jsx";
import ClaudeRow from "../features/plan/ClaudeRow.jsx";
import ComingUpList from "../features/plan/ComingUpList.jsx";
import ThisWeekList from "../features/plan/ThisWeekList.jsx";
import TodayCard from "../features/plan/TodayCard.jsx";
import WeekStrip from "../features/plan/WeekStrip.jsx";
import { useApi } from "../hooks/useApi";
import { useToday } from "../hooks/useToday";
import Avatar from "../ui/Avatar.jsx";
import NavBar from "../ui/NavBar.jsx";
import "./TodayScreen.css";

export default function TodayScreen({
    hasDraft,
    hasClimbDraft,
    onStartWorkout,
    onResumeWorkout,
    onLogClimb,
    onOpenProfile,
    onOpenProposals,
}) {
    const today = useToday();
    const week = weekDates(today);
    const monday = week[0];
    const sunday = week[6];
    const [isCheckInOpen, setIsCheckInOpen] = useState(false);

    // Each request stands alone, so one failing leaves the other sections
    // working. weekly and program are used by two sections but fetched once.
    const todayPlan = useApi(`/api/program/today?date=${today}`, { notFoundIsEmpty: true });
    const weekly = useApi(`/api/check-ins/weekly?weekStart=${monday}`);
    const climbs = useApi(`/api/climb-sessions?from=${monday}&to=${sunday}`);
    const program = useApi(`/api/program`);
    const proposals = useApi(`/api/program/proposals?status=PROPOSED`);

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
                <TodayCard
                    key={today}
                    program={todayPlan}
                    hasDraft={hasDraft}
                    hasClimbDraft={hasClimbDraft}
                    onStartWorkout={onStartWorkout}
                    onResumeWorkout={onResumeWorkout}
                    onLogClimb={onLogClimb}
                />
                <ThisWeekList weekly={weekly} today={today} />
                <ClaudeRow proposals={proposals} onOpen={onOpenProposals} />
                <ComingUpList
                    today={today}
                    program={program}
                    weekly={weekly}
                    onOpenCheckIn={() => setIsCheckInOpen(true)}
                />
            </div>

            <CheckInSheet
                open={isCheckInOpen}
                onClose={() => setIsCheckInOpen(false)}
                onSaved={weekly.reload}
            />
        </>
    );
}
