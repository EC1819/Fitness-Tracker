import { useEffect, useId, useRef } from "react";
import Button from "./Button.jsx";
import "./Sheet.css";

// size: "medium" (quick entry, confirming) | "full" (active workout)
// The parent owns `open`. The sheet only asks to be closed, through onClose.
export default function Sheet({
    open,
    onClose,
    title,
    size = "medium",
    closeLabel = "Done",
    children,
}) {
    const dialogRef = useRef(null);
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

    return (
        <dialog
            ref={dialogRef}
            className={`sheet sheet--${size}`}
            aria-labelledby={titleId}
            onClose={handleNativeClose}
            onClick={handleClick}
        >
            <div className="sheet__content">
                <div className="sheet__bar">
                    <h2 className="sheet__title" id={titleId}>
                        {title}
                    </h2>
                    <div className="sheet__close">
                        <Button variant="plain" onClick={onClose}>
                            {closeLabel}
                        </Button>
                    </div>
                </div>
                <div className="sheet__body">{children}</div>
            </div>
        </dialog>
    );
}
