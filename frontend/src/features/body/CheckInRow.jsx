import ListRow from "../../ui/ListRow.jsx";

// Opens the check-in sheet. weekly is the useApi result of this week's report.
// The subtitle waits for it; the row itself always works.
export default function CheckInRow({ weekly, onOpen }) {
    const status = weekly.data?.checkIn ? "Done for this week" : "Not done yet this week";

    return (
        <ListRow
            title="Weekly check-in"
            subtitle={weekly.status === "ready" ? status : " "}
            navigates
            onClick={onOpen}
        />
    );
}
