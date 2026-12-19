import { formatFriendlyDate } from "../../dateUtils";
import { useApi } from "../../hooks/useApi";
import EmptyState from "../../ui/EmptyState.jsx";
import ExpandableRows from "../../ui/ExpandableRows.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import { joinParts } from "../plan/planFormat";
import { estimatedOneRepMax } from "../workout/workoutLogic";
import { mergeBestSets } from "./checkInLogic";
import "./PersonalRecords.css";

const ROWS_SHOWN = 10;

// 0 lb means bodyweight, which has no estimate.
function RecordRow({ record }) {
    const isBodyweight = record.weightLbs === 0;
    const estimate = Math.round(estimatedOneRepMax(record.weightLbs, record.reps));
    return (
        <ListRow
            title={record.exerciseName}
            subtitle={joinParts(
                !isBodyweight && `Est. 1RM ${estimate} lb`,
                formatFriendlyDate(record.workoutDate)
            )}
            value={`${isBodyweight ? "Bodyweight" : `${record.weightLbs} lb`} × ${record.reps}`}
        />
    );
}

export default function PersonalRecords() {
    const bestSets = useApi(`/api/exercises/best-sets`);
    const records = mergeBestSets(bestSets.data ?? []);

    if (bestSets.status === "ready" && records.length === 0) {
        return (
            <div>
                <SectionHeader>Personal records</SectionHeader>
                <EmptyState icon="trophy" message="Log a workout to see your best sets." />
            </div>
        );
    }

    return (
        <div>
            <SectionHeader>Personal records</SectionHeader>
            <ListGroup aria-busy={bestSets.status === "loading"}>
                {bestSets.status === "loading" && <Skeleton rows={3} subtitle />}
                {bestSets.status === "error" && (
                    <InlineError message={bestSets.errorMsg} onRetry={bestSets.reload} />
                )}
                <ExpandableRows
                    items={records}
                    limit={ROWS_SHOWN}
                    renderRow={(record) => <RecordRow key={record.exerciseName} record={record} />}
                />
            </ListGroup>
            {records.length > 0 && (
                <p className="personal-records__note">
                    Your heaviest set per exercise, and the 1RM estimated from that set.
                </p>
            )}
        </div>
    );
}
