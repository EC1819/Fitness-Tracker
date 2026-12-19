import { useState } from "react";
import ListRow from "./ListRow.jsx";

// The rows of a long list: the first few, then a "Show all" row. Goes inside a
// <ListGroup>. renderRow turns one item into its row.
export default function ExpandableRows({ items, limit, renderRow }) {
    const [isExpanded, setIsExpanded] = useState(false);

    const shown = isExpanded ? items : items.slice(0, limit);
    return (
        <>
            {shown.map(renderRow)}
            {items.length > limit && (
                <ListRow
                    action
                    title={isExpanded ? "Show less" : `Show all ${items.length}`}
                    aria-expanded={isExpanded}
                    onClick={() => setIsExpanded((prev) => !prev)}
                />
            )}
        </>
    );
}
