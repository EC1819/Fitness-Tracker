import Button from "./Button.jsx";
import Icon from "./Icon.jsx";
import "./InlineError.css";

// A row inside a <ListGroup>. role="alert" makes screen readers announce it
// as soon as it appears. retryLabel is for a button that does something other
// than trying again, such as "Reload".
export default function InlineError({ message, onRetry, retryLabel = "Retry" }) {
    return (
        <li className="inline-error">
            <div className="inline-error__content" role="alert">
                <span className="inline-error__icon">
                    <Icon name="warning-circle" weight="fill" />
                </span>
                <span className="inline-error__message">{message}</span>
                {onRetry && (
                    <Button variant="plain" size="small" onClick={onRetry}>
                        {retryLabel}
                    </Button>
                )}
            </div>
        </li>
    );
}
