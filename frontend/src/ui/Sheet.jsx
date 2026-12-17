import { useEffect, useId, useRef } from "react";
import Button from "./Button.jsx";
import "./Sheet.css";

// How far you have to pull the header down before letting go closes the sheet.
const SWIPE_DISTANCE = 100;
// Smaller movements are a tap on a button, not a swipe.
const TAP_SLACK = 8;

// size: "medium" (quick entry, confirming) | "full" (active workout)
// The parent owns `open`. The sheet only asks to be closed, through onClose.
// leading and trailing fill the two header corners. Without trailing there is
// a closeLabel button. subtitle, progress and footer are optional too; the
// footer stays visible while the content scrolls.
export default function Sheet({
    open,
    onClose,
    title,
    subtitle,
    size = "medium",
    closeLabel = "Done",
    leading,
    trailing,
    progress,
    footer,
    children,
}) {
    const dialogRef = useRef(null);
    const swipeStartRef = useRef(null);
    const titleId = useId();

    // <dialog> opens through a method, not a prop. showModal() also keeps
    // keyboard focus inside the sheet and blocks the page behind it.
    useEffect(() => {
        const dialog = dialogRef.current;
        if (open && !dialog.open) dialog.showModal();
        if (!open && dialog.open) dialog.close();
    }, [open]);

    // The browser closes the dialog itself on Esc. Tell the parent, so its
    // state matches. When the parent closed it, open is already false.
    function handleNativeClose() {
        if (open) onClose();
    }

    // The content fills the dialog, so a click on the <dialog> element itself
    // can only have landed on the dimmed area outside.
    function handleClick(event) {
        if (event.target === dialogRef.current) onClose();
    }

    // Swiping the header down. The sheet follows the finger by changing its
    // style directly: going through React state would redraw everything in the
    // sheet for every pixel.
    function handlePointerDown(event) {
        swipeStartRef.current = event.clientY;
        // Keeps following a fast mouse that leaves the header. Not on buttons:
        // capturing would take away their click.
        if (!event.target.closest("button")) {
            event.currentTarget.setPointerCapture(event.pointerId);
        }
    }

    function handlePointerMove(event) {
        if (swipeStartRef.current === null) return;
        const distance = event.clientY - swipeStartRef.current;
        if (distance < TAP_SLACK) return;
        // From here it's a swipe, also when it started on a button.
        event.currentTarget.setPointerCapture(event.pointerId);
        dialogRef.current.style.transition = "none";
        dialogRef.current.style.transform = `translateY(${distance}px)`;
    }

    function handlePointerEnd(event) {
        if (swipeStartRef.current === null) return;
        const distance = event.clientY - swipeStartRef.current;
        swipeStartRef.current = null;
        // Hand the position back to the CSS, which slides it open or closed.
        dialogRef.current.style.transition = "";
        dialogRef.current.style.transform = "";
        if (event.type === "pointerup" && distance > SWIPE_DISTANCE) onClose();
    }

    return (
        <dialog
            ref={dialogRef}
            className={`sheet sheet--${size}`}
            aria-labelledby={titleId}
            onClose={handleNativeClose}
            onClick={handleClick}
        >
            <div className="sheet__content">
                <div
                    className="sheet__bar"
                    onPointerDown={handlePointerDown}
                    onPointerMove={handlePointerMove}
                    onPointerUp={handlePointerEnd}
                    onPointerCancel={handlePointerEnd}
                >
                    <div className="sheet__leading">{leading}</div>
                    <div className="sheet__heading">
                        <h2 className="sheet__title" id={titleId}>
                            {title}
                        </h2>
                        {subtitle && <div className="sheet__subtitle">{subtitle}</div>}
                    </div>
                    <div className="sheet__trailing">
                        {trailing ?? (
                            <Button variant="plain" onClick={onClose}>
                                {closeLabel}
                            </Button>
                        )}
                    </div>
                </div>
                {progress}
                <div className="sheet__body">{children}</div>
                {footer && <div className="sheet__footer">{footer}</div>}
            </div>
        </dialog>
    );
}
