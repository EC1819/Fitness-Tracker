import { useState } from "react";
import Button from "../../ui/Button.jsx";
import { gradeLabel } from "./climbLogic";
import "./GradeGrid.css";

const COMMON_GRADES = [-1, 0, 1, 2, 3, 4, 5, 6, 7, 8];
const HARD_GRADES = [9, 10, 11, 12, 13, 14, 15, 16, 17];

// value is the chosen grade, or null.
export default function GradeGrid({ value, onChange }) {
    const [showHard, setShowHard] = useState(HARD_GRADES.includes(value));
    const grades = showHard ? [...COMMON_GRADES, ...HARD_GRADES] : COMMON_GRADES;

    return (
        <div>
            <div className="grade-grid" role="group" aria-label="Grade">
                {grades.map((grade) => (
                    <button
                        key={grade}
                        type="button"
                        className={`grade-grid__cell${grade === value ? " grade-grid__cell--selected" : ""}`}
                        aria-pressed={grade === value}
                        onClick={() => onChange(grade)}
                    >
                        {gradeLabel(grade)}
                    </button>
                ))}
            </div>
            {!showHard && (
                <Button variant="plain" block onClick={() => setShowHard(true)}>
                    More grades
                </Button>
            )}
        </div>
    );
}
