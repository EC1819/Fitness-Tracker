import SectionHeader from "../../ui/SectionHeader.jsx";
import { plural } from "../plan/planFormat";
import { flashesLabel, gradeLabel, pyramidRows, triesLabel } from "./climbLogic";
import "./GradePyramid.css";

// Solid for flashes, outlined for the other sends. Plain HTML boxes: the width
// is a share of the longest bar.
function PyramidBar({ row, mostSends }) {
    const others = row.sends - row.flashes;
    return (
        <span className="grade-pyramid__bar" style={{ width: `${(row.sends / mostSends) * 100}%` }}>
            {row.flashes > 0 && (
                <span className="grade-pyramid__flashes" style={{ flexGrow: row.flashes }} />
            )}
            {others > 0 && <span className="grade-pyramid__others" style={{ flexGrow: others }} />}
        </span>
    );
}

export default function GradePyramid({ sessions }) {
    const rows = pyramidRows(sessions);
    if (rows.length === 0) return null;
    const mostSends = Math.max(...rows.map((row) => row.sends));

    return (
        <div>
            <SectionHeader>Sends by grade · all time</SectionHeader>
            <div className="grade-pyramid">
                <ul className="grade-pyramid__rows" aria-label="Sends by grade, hardest first">
                    {rows.map((row) => (
                        <li key={row.grade} className="grade-pyramid__row">
                            {/* A bar says nothing to a screen reader, so this does. */}
                            <span className="visually-hidden">
                                {gradeLabel(row.grade)}:{" "}
                                {row.sends > 0
                                    ? `${plural(row.sends, "send")}, ${flashesLabel(row.flashes)}`
                                    : `no sends yet, ${triesLabel(row.tries)}`}
                            </span>
                            <span className="grade-pyramid__grade" aria-hidden="true">
                                {gradeLabel(row.grade)}
                            </span>
                            {row.sends > 0 ? (
                                <>
                                    <span className="grade-pyramid__track" aria-hidden="true">
                                        <PyramidBar row={row} mostSends={mostSends} />
                                    </span>
                                    <span className="grade-pyramid__count" aria-hidden="true">
                                        {row.sends}
                                    </span>
                                </>
                            ) : (
                                <span className="grade-pyramid__none" aria-hidden="true">
                                    No sends yet · {triesLabel(row.tries)}
                                </span>
                            )}
                        </li>
                    ))}
                </ul>
                {mostSends > 0 && (
                    <p className="grade-pyramid__legend" aria-hidden="true">
                        <span className="grade-pyramid__key grade-pyramid__flashes" /> Flashes
                        <span className="grade-pyramid__key grade-pyramid__others" /> Other sends
                    </p>
                )}
            </div>
        </div>
    );
}
