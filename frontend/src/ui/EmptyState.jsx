import Button from "./Button.jsx";
import Icon from "./Icon.jsx";
import "./EmptyState.css";

export default function EmptyState({ icon, message, actionLabel, onAction }) {
    return (
        <div className="empty-state">
            <span className="empty-state__icon">
                <Icon name={icon} size={32} />
            </span>
            <p className="empty-state__message">{message}</p>
            {actionLabel && (
                <Button variant="tinted" onClick={onAction}>
                    {actionLabel}
                </Button>
            )}
        </div>
    );
}
