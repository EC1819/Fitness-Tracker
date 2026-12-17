import Icon from "./Icon.jsx";
import "./ListRow.css";

// A row with onClick is a real <button>, so keyboards and screen readers can
// use it. navigates adds the chevron. strong sets the title in headline weight.
export default function ListRow({
    title,
    subtitle,
    value,
    icon,
    navigates = false,
    strong = false,
    onClick,
    ...rest
}) {
    const Tag = onClick ? "button" : "div";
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
                <span className="list-row__text">
                    <span className={`list-row__title${strong ? " list-row__title--strong" : ""}`}>
                        {title}
                    </span>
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
