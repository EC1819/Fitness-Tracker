import { useEffect, useRef, useState } from "react";
import Icon from "./Icon.jsx";
import "./NavBar.css";

// Put it first in a screen. The bar sticks to the top, and the large title
// below it scrolls away. Once it's gone, the bar shows the small title.
// eyebrow is the small line above the large title, subtitle the one below.
export default function NavBar({ title, eyebrow, subtitle, backLabel, onBack, trailing }) {
    const barRef = useRef(null);
    const titleRef = useRef(null);
    const [isCollapsed, setIsCollapsed] = useState(false);

    useEffect(() => {
        // The negative margin moves the top edge of the watched area down to the
        // bottom of the bar, so a title hidden behind the bar counts as gone.
        const observer = new IntersectionObserver(
            (entries) => setIsCollapsed(!entries[entries.length - 1].isIntersecting),
            { rootMargin: `-${barRef.current.offsetHeight}px 0px 0px 0px` }
        );
        observer.observe(titleRef.current);
        return () => observer.disconnect();
    }, []);

    return (
        <>
            <div ref={barRef} className={`nav-bar${isCollapsed ? " nav-bar--collapsed" : ""}`}>
                <div className="nav-bar__leading">
                    {onBack && (
                        <button type="button" className="nav-bar__back" onClick={onBack}>
                            <Icon name="caret-left" />
                            <span className="nav-bar__back-label">{backLabel}</span>
                        </button>
                    )}
                </div>
                {/* Hidden from screen readers: the h1 below already says it. */}
                <span className="nav-bar__title" aria-hidden="true">
                    {title}
                </span>
                <div className="nav-bar__trailing">{trailing}</div>
            </div>
            <div className="nav-bar__large">
                {eyebrow && <p className="nav-bar__subtitle">{eyebrow}</p>}
                <h1 ref={titleRef} className="nav-bar__large-title">
                    {title}
                </h1>
                {subtitle && <p className="nav-bar__subtitle">{subtitle}</p>}
            </div>
        </>
    );
}
