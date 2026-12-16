import { useState } from "react";
import { applyTheme, storeTheme } from "../theme";

function SunIcon() {
  return (
      <svg
          width="18"
          height="18"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
      >
        <circle cx="12" cy="12" r="4" />
        <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M4.93 19.07l1.41-1.41M17.66 6.34l1.41-1.41" />
      </svg>
  );
}

function MoonIcon() {
  return (
      <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
        <path d="M21 12.79A9 9 0 1 1 11.21 3a7 7 0 0 0 9.79 9.79z" />
      </svg>
  );
}

export default function ThemeToggle() {
  const [theme, setTheme] = useState(
      () => document.documentElement.dataset.theme || "light"
  );
  const nextTheme = theme === "dark" ? "light" : "dark";

  function handleClick() {
    applyTheme(nextTheme);
    storeTheme(nextTheme);
    setTheme(nextTheme);
  }

  return (
      <button
          type="button"
          className="theme-toggle"
          onClick={handleClick}
          aria-label={`Switch to ${nextTheme} theme`}
      >
        {nextTheme === "dark" ? <MoonIcon /> : <SunIcon />}
      </button>
  );
}
