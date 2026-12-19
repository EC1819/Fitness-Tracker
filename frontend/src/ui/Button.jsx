import Icon from "./Icon.jsx";
import "./Button.css";

// variant: "filled" | "tinted" | "plain" | "destructive" | "destructive-plain"
// size:    "large" | "regular" | "small"
// An icon-only button (no children) needs an aria-label.
// type defaults to "button" so it never submits a form by accident.
export default function Button({
    variant = "filled",
    size = "regular",
    icon,
    block = false,
    type = "button",
    children,
    ...rest
}) {
    const classes = ["button", `button--${variant}`, `button--${size}`];
    if (block) classes.push("button--block");
    if (!children) classes.push("button--icon-only");

    return (
        <button type={type} className={classes.join(" ")} {...rest}>
            {icon && <Icon name={icon} size={size === "small" ? 16 : 20} />}
            {children}
        </button>
    );
}
