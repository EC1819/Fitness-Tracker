import { useState } from "react";
import MeasurementForm from "../../components/MeasurementForm.jsx";
import { formatFriendlyDate } from "../../dateUtils";
import { useApi } from "../../hooks/useApi";
import Button from "../../ui/Button.jsx";
import EmptyState from "../../ui/EmptyState.jsx";
import ExpandableRows from "../../ui/ExpandableRows.jsx";
import InlineError from "../../ui/InlineError.jsx";
import ListGroup from "../../ui/ListGroup.jsx";
import ListRow from "../../ui/ListRow.jsx";
import SectionHeader from "../../ui/SectionHeader.jsx";
import Sheet from "../../ui/Sheet.jsx";
import Skeleton from "../../ui/Skeleton.jsx";
import { joinParts } from "../plan/planFormat";
import "./MeasurementsSection.css";

const ROWS_SHOWN = 5;

function tapeMeasures({ neckIn, waistIn, hipIn }) {
    return joinParts(`Neck ${neckIn} in`, `Waist ${waistIn} in`, hipIn !== null && `Hip ${hipIn} in`);
}

// Body fat and FFMI. The backend works them out from the newest measurement.
function MetricsRows({ metrics }) {
    if (metrics.status === "loading") return <Skeleton rows={2} />;
    if (metrics.status === "error") {
        return <InlineError message={metrics.errorMsg} onRetry={metrics.reload} />;
    }
    return (
        <>
            <ListRow title="Body fat" value={`${metrics.data.bodyFatPercentage.toFixed(1)}%`} />
            <ListRow title="FFMI" value={metrics.data.ffmi.toFixed(1)} />
        </>
    );
}

export default function MeasurementsSection() {
    const measurements = useApi(`/api/measurements`);
    // 404: nothing to calculate from yet.
    const metrics = useApi(`/api/metrics`, { notFoundIsEmpty: true });
    const [isAddOpen, setIsAddOpen] = useState(false);

    const history = [...(measurements.data ?? [])].sort((a, b) =>
        b.measurementDate.localeCompare(a.measurementDate)
    );
    const isEmpty = measurements.status === "ready" && history.length === 0;
    const hasNoMetrics = metrics.status === "ready" && metrics.data === null;

    function handleSaved() {
        setIsAddOpen(false);
        measurements.reload();
        metrics.reload();
    }

    return (
        <div>
            <SectionHeader>Measurements</SectionHeader>
            <div className="measurements-section__stack">
                {!isEmpty && !hasNoMetrics && (
                    <ListGroup aria-busy={metrics.status === "loading"}>
                        <MetricsRows metrics={metrics} />
                    </ListGroup>
                )}

                {isEmpty ? (
                    <EmptyState
                        icon="trend-up"
                        message="No measurements yet."
                        actionLabel="Add measurement"
                        onAction={() => setIsAddOpen(true)}
                    />
                ) : (
                    <>
                        <ListGroup aria-busy={measurements.status === "loading"}>
                            {measurements.status === "loading" && <Skeleton rows={3} subtitle />}
                            {measurements.status === "error" && (
                                <InlineError
                                    message={measurements.errorMsg}
                                    onRetry={measurements.reload}
                                />
                            )}
                            <ExpandableRows
                                items={history}
                                limit={ROWS_SHOWN}
                                renderRow={(measurement) => (
                                    <ListRow
                                        key={measurement.id}
                                        title={formatFriendlyDate(measurement.measurementDate)}
                                        subtitle={tapeMeasures(measurement)}
                                        value={`${measurement.bodyWeightLbs} lb`}
                                    />
                                )}
                            />
                        </ListGroup>
                        <Button variant="tinted" icon="plus" block onClick={() => setIsAddOpen(true)}>
                            Add measurement
                        </Button>
                    </>
                )}
            </div>

            <Sheet
                open={isAddOpen}
                onClose={() => setIsAddOpen(false)}
                title="Add measurement"
                trailing={<span />} // the form has its own Cancel button
            >
                {isAddOpen && (
                    <MeasurementForm onSaved={handleSaved} onCancel={() => setIsAddOpen(false)} />
                )}
            </Sheet>
        </div>
    );
}
