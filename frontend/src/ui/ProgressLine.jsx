import "./ProgressLine.css";

// A thin bar. thick is for inside a card or bar, thin for under a header.
export default function ProgressLine({ value, max, label, thick = false }) {
    const percent = max > 0 ? Math.min(100, Math.max(0, (value / max) * 100)) : 0;

    return (
        <div
            className={`progress-line${thick ? " progress-line--thick" : ""}`}
            role="progressbar"
            aria-label={label}
            aria-valuenow={value}
            aria-valuemin={0}
            aria-valuemax={max}
            style={{ "--percent": `${percent}%` }}
        >
            <div className="progress-line__fill" />
        </div>
    );
}
