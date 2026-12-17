import "./ListGroup.css";

// Holds <ListRow>, <Skeleton> or <InlineError>; each of those is an <li>.
export default function ListGroup({ children, ...rest }) {
    return (
        <ul className="list-group" {...rest}>
            {children}
        </ul>
    );
}
