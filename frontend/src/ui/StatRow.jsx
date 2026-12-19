import "./StatRow.css";

// Up to three big numbers next to each other. stats: [{ label, value }]
export default function StatRow({ stats }) {
    return (
        <div className="stat-row">
            {stats.map(({ label, value }) => (
                <div key={label} className="stat-row__stat">
                    <span className="stat-row__value">{value}</span>
                    <span className="stat-row__label">{label}</span>
                </div>
            ))}
        </div>
    );
}
