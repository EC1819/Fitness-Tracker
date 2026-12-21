import { useState } from "react";
import { useApi } from "../../hooks/useApi";
import EmptyState from "../../ui/EmptyState.jsx";
import ExpandableRows from "../../ui/ExpandableRows.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import SegmentedControl from "../../ui/SegmentedControl.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import { mergeBestSets } from "./checkInLogic";
import { bestSetsPath, emptyRecordsMessage, recordScopeOptions, recordSubtitle, SINCE_START } from "./recordsView";
import "./PersonalRecords.css";

const ROWS_SHOWN = 10;

// 0 lb means bodyweight. The subtitle says "Imported" for a record from
// imported history (only in the all-time view).
function RecordRow({ record }) {
    const isBodyweight = record.weightLbs === 0;
    return (
        <ListRow
            title={record.exerciseName}
            subtitle={recordSubtitle(record)}
            value={`${isBodyweight ? "Bodyweight" : `${record.weightLbs} lb`} × ${record.reps}`}
        />
    );
}

// planStartDate: from the weekly report the Progress screen already loads, or
// null while it loads or if it failed. It only changes the labels.
export default function PersonalRecords({ planStartDate }) {
    const [scope, setScope] = useState(SINCE_START);
    // A new scope is a new path, so useApi loads it (and shows the skeleton).
    const bestSets = useApi(bestSetsPath(scope));
    const records = mergeBestSets(bestSets.data ?? []);
    const isEmpty = bestSets.status === "ready" && records.length === 0;

    return (
        <div>
            <SectionHeader>Personal records</SectionHeader>
            <div className="personal-records__scope">
                <SegmentedControl
                    label="Records from"
                    options={recordScopeOptions(planStartDate)}
                    value={scope}
                    onChange={setScope}
                />
            </div>
            {isEmpty ? (
                <EmptyState icon="trophy" message={emptyRecordsMessage(scope, planStartDate)} />
            ) : (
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
            )}
            {records.length > 0 && (
                <p className="personal-records__note">
                    Your heaviest set per exercise, and the 1RM estimated from that set.
                </p>
            )}
        </div>
    );
}
