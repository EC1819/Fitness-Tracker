import "./ListGroup.css";

// Holds <ListRow>, <Skeleton> or <InlineError>; each of those is an <li>.
// plain drops the background, for a list inside a <Card>: a box in a box is
// banned (DESIGN.md).
export default function ListGroup({ plain = false, children, ...rest }) {
    return (
        <ul className={`list-group${plain ? " list-group--plain" : ""}`} {...rest}>
            {children}
        </ul>
    );
}
