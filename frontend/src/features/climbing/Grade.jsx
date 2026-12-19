import { gradeLabel } from "./climbLogic";
import "./Grade.css";

// "V4" in amber. Amber means climbing and nothing else (DESIGN.md).
export default function Grade({ grade }) {
    return <span className="grade">{gradeLabel(grade)}</span>;
}
