import Icon from "./Icon.jsx";
import "./InfoRow.css";

// Something to know, as a row inside a <ListGroup>. Neutral on purpose:
// problems you can act on use InlineError.
export default function InfoRow({ children }) {
    return (
        <li className="info-row">
            <span className="info-row__icon">
                <Icon name="info" />
            </span>
            <p className="info-row__text">{children}</p>
        </li>
    );
}
