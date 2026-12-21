import { useState } from "react";
import { weekDates } from "../dateUtils";
import CheckInRow from "../features/body/CheckInRow.jsx";
import CheckInSheet from "../features/body/CheckInSheet.jsx";
import MeasurementsSection from "../features/body/MeasurementsSection.jsx";
import PersonalRecords from "../features/body/PersonalRecords.jsx";
import { useApi } from "../hooks/useApi";
import { useToday } from "../hooks/useToday";
import InlineError from "../ui/InlineError.jsx";
import ListGroup from "../ui/ListGroup.jsx";
import "./ProgressScreen.css";

export default function ProgressScreen() {
    const monday = weekDates(useToday())[0];
    const weekly = useApi(`/api/check-ins/weekly?weekStart=${monday}`);
    const [isCheckInOpen, setIsCheckInOpen] = useState(false);

    return (
        <div className="progress-screen">
            <ListGroup>
                <CheckInRow weekly={weekly} onOpen={() => setIsCheckInOpen(true)} />
                {weekly.status === "error" && (
                    <InlineError message={weekly.errorMsg} onRetry={weekly.reload} />
                )}
            </ListGroup>
            <MeasurementsSection />
            {/* The start date for the records labels comes from the weekly report. */}
            <PersonalRecords planStartDate={weekly.data?.planStartDate ?? null} />

            <CheckInSheet
                open={isCheckInOpen}
                onClose={() => setIsCheckInOpen(false)}
                onSaved={weekly.reload}
            />
        </div>
    );
}
