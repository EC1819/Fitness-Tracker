import "./Card.css";

// For one unit you act on as a whole, at most one per screen (DESIGN.md).
// Everything else belongs in a ListGroup.
export default function Card({ children }) {
    return <div className="ui-card">{children}</div>;
}
