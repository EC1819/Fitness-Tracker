import Icon from "./Icon.jsx";
import "./ListRow.css";

// A row with onClick is a real <button>, so keyboards and screen readers can
// use it. navigates adds the chevron. strong sets the title in headline weight,
// and action makes it blue, for a row that does something ("2 more").
// dot: "lift" | "climb" | "claude", a small colored dot before the title.
export default function ListRow({
    title,
    subtitle,
    value,
    icon,
    dot,
    navigates = false,
    strong = false,
    action = false,
    onClick,
    ...rest
}) {
    const Tag = onClick ? "button" : "div";
    const titleClasses = ["list-row__title"];
    if (strong) titleClasses.push("list-row__title--strong");
    if (action) titleClasses.push("list-row__title--action");
    const tagProps = onClick ? { type: "button", onClick } : {};

    return (
        <li className="list-row">
            <Tag
                className={`list-row__content${onClick ? " list-row__content--tappable" : ""}`}
                {...tagProps}
                {...rest}
            >
                {icon && (
                    <span className="list-row__icon">
                        <Icon name={icon} />
                    </span>
                )}
                {dot && <span className={`list-row__dot list-row__dot--${dot}`} />}
                <span className="list-row__text">
                    <span className={titleClasses.join(" ")}>{title}</span>
                    {subtitle && <span className="list-row__subtitle">{subtitle}</span>}
                </span>
                {value !== undefined && <span className="list-row__value">{value}</span>}
                {navigates && (
                    <span className="list-row__chevron">
                        <Icon name="caret-right" size={16} />
                    </span>
                )}
            </Tag>
        </li>
    );
}
