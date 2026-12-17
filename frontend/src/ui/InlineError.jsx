import Button from "./Button.jsx";
import Icon from "./Icon.jsx";
import "./InlineError.css";

// A row inside a <ListGroup>. role="alert" makes screen readers announce it
// as soon as it appears.
export default function InlineError({ message, onRetry }) {
    return (
        <li className="inline-error">
            <div className="inline-error__content" role="alert">
                <span className="inline-error__icon">
                    <Icon name="warning-circle" weight="fill" />
                </span>
                <span className="inline-error__message">{message}</span>
                {onRetry && (
                    <Button variant="plain" size="small" onClick={onRetry}>
                        Retry
                    </Button>
                )}
            </div>
        </li>
    );
}
