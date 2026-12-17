import { dayOfWeek, weekDates, weekdayName } from "../../dateUtils";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import SkeletonCircle from "../../ui/SkeletonCircle.jsx";
import { joinParts } from "./planFormat";
import "./WeekStrip.css";

// Works out what one day shows. lift is null when no lift is planned, climb is
// null when no climb is planned or logged.
function describeDay(date, today, { weekly, climbs, program }) {
    const dayNumber = dayOfWeek(date);
    // The backend calls every unfinished lift "missed", even one that is still
    // to come, so the date decides between "upcoming" and "not done".
    const notDone = date > today ? "upcoming" : date === today ? "planned today" : "not done";

    // The same day can be listed twice, if two workouts were linked to it.
    const lifts = weekly.data.lifts.filter((lift) => lift.dayOfWeek === dayNumber);
    const isLiftDone = lifts.some((lift) => lift.status === "done");

    const isClimbLogged = climbs.data.some((session) => session.sessionDate === date);
    // The plan only adds "a climb is planned here". If it didn't load, the
    // strip still shows everything else.
    const isClimbPlanned = (program.data ?? []).some(
        (day) => day.dayOfWeek === dayNumber && day.sessionType === "CLIMB"
    );

    return {
        lift: lifts.length === 0 ? null : isLiftDone ? "done" : notDone,
        climb: isClimbLogged ? "done" : isClimbPlanned ? notDone : null,
    };
}

function DayMark({ lift, climb }) {
    if (!lift && !climb) return <span className="week-strip__rest" />;

    return (
        <>
            {lift && (
                <span className={`week-strip__ring${lift === "done" ? " week-strip__ring--lift" : ""}`} />
            )}
            {climb && (
                <span
                    className={
                        "week-strip__ring" +
                        (climb === "done" ? " week-strip__ring--climb" : "") +
                        (lift ? " week-strip__ring--inner" : "")
                    }
                />
            )}
        </>
    );
}

export default function WeekStrip({ today, weekly, climbs, program }) {
    const failed = [weekly, climbs].filter((request) => request.status === "error");
    if (failed.length > 0) {
        return (
            <ListGroup>
                <InlineError
                    message={failed[0].errorMsg}
                    onRetry={() => failed.forEach((request) => request.reload())}
                />
            </ListGroup>
        );
    }

    const isLoading = [weekly, climbs, program].some((request) => request.status === "loading");

    return (
        <ul className="week-strip" aria-label="This week" aria-busy={isLoading}>
            {weekDates(today).map((date) => {
                const dayNumber = dayOfWeek(date);
                const isToday = date === today;
                const marks = isLoading ? null : describeDay(date, today, { weekly, climbs, program });
                const spoken = marks && joinParts(
                    marks.lift && `lift ${marks.lift}`,
                    marks.climb && `climb ${marks.climb}`
                );

                return (
                    <li
                        key={date}
                        className={`week-strip__day${isToday ? " week-strip__day--today" : ""}`}
                        aria-current={isToday ? "date" : undefined}
                    >
                        <span className="week-strip__letter" aria-hidden="true">
                            {weekdayName(dayNumber, "narrow")}
                        </span>
                        <span className="week-strip__mark" aria-hidden="true">
                            {marks ? <DayMark {...marks} /> : <SkeletonCircle />}
                        </span>
                        {/* Rings say nothing to a screen reader, so this does. */}
                        <span className="visually-hidden">
                            {weekdayName(dayNumber)}: {marks ? spoken || "rest" : "loading"}
                        </span>
                    </li>
                );
            })}
        </ul>
    );
}
