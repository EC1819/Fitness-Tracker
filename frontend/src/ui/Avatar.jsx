import Icon from "./Icon.jsx";
import "./Avatar.css";

// A round button with initials, or a person icon when there are none.
export default function Avatar({ initials, label, onClick }) {
    return (
        <button type="button" className="avatar" aria-label={label} onClick={onClick}>
            <span className="avatar__circle">
                {initials || <Icon name="user" weight="fill" size={16} />}
            </span>
        </button>
    );
}
