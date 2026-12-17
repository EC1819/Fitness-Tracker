import Icon from "./Icon.jsx";
import "./TabBar.css";

const TABS = [
    { key: "today", label: "Today", icon: "calendar-blank" },
    { key: "training", label: "Training", icon: "barbell" },
    { key: "progress", label: "Progress", icon: "chart-line-up" },
    { key: "body", label: "Body", icon: "person" },
];

export default function TabBar({ activeTab, onTabChange }) {
    return (
        <nav className="tab-bar" aria-label="Main">
            {TABS.map((tab) => {
                const isActive = tab.key === activeTab;
                return (
                    <button
                        key={tab.key}
                        type="button"
                        className={`tab-bar__tab${isActive ? " tab-bar__tab--active" : ""}`}
                        aria-current={isActive ? "page" : undefined}
                        onClick={() => onTabChange(tab.key)}
                    >
                        <Icon name={tab.icon} weight={isActive ? "fill" : "regular"} />
                        {tab.label}
                    </button>
                );
            })}
        </nav>
    );
}
