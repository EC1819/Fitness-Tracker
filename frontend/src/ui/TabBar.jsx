import Icon from "./Icon.jsx";
import "./TabBar.css";

const TABS = [
    { key: "today", label: "Today", icon: "calendar" },
    { key: "strength", label: "Strength", icon: "barbell" },
    { key: "climbing", label: "Climbing", icon: "mountains" },
    { key: "progress", label: "Progress", icon: "trend-up" },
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
