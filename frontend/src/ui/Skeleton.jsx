import "./Skeleton.css";

// Placeholder rows for a <ListGroup>. Set subtitle to match rows that have
// one, so nothing jumps when the real rows arrive.
export default function Skeleton({ rows = 3, subtitle = false }) {
    return Array.from({ length: rows }, (_, index) => (
        <li key={index} className={`skeleton${subtitle ? " skeleton--subtitle" : ""}`}>
            {index === 0 && <span className="skeleton__label">Loading</span>}
            <span className="skeleton__bar" />
            {subtitle && <span className="skeleton__bar skeleton__bar--short" />}
        </li>
    ));
}
