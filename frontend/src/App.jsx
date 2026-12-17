import { Fragment, useEffect, useState } from "react";
import "./App.css";
import { apiFetch, clearToken, getToken, setUnauthorizedHandler } from "./api";
import { describeFetchError } from "./errorMessages";
import TodayScreen from "./screens/TodayScreen.jsx";
import BodyScreen from "./screens/BodyScreen.jsx";
import WorkoutsScreen from "./screens/WorkoutsScreen.jsx";
import ProgressScreen from "./screens/ProgressScreen.jsx";
import ProfileScreen from "./screens/ProfileScreen.jsx";
import WelcomeScreen from "./screens/WelcomeScreen.jsx";
import LoginScreen from "./screens/LoginScreen.jsx";
import ThemeToggle from "./components/ThemeToggle.jsx";
import NavBar from "./ui/NavBar.jsx";
import TabBar from "./ui/TabBar.jsx";

// Today isn't here: it draws its own NavBar, with the date and the avatar.
const TAB_SCREENS = {
  training: { title: "Training", Screen: WorkoutsScreen },
  progress: { title: "Progress", Screen: ProgressScreen },
  body: { title: "Body", Screen: BodyScreen },
};

export default function App() {
  const [activeTab, setActiveTab] = useState("today");
  const [isProfileOpen, setIsProfileOpen] = useState(false);
  const [isAuthenticated, setIsAuthenticated] = useState(() => Boolean(getToken()));
  const [profileStatus, setProfileStatus] = useState("loading");
  const [profileErrorMsg, setProfileErrorMsg] = useState("");
  const [isOnboarding, setIsOnboarding] = useState(false);

  useEffect(() => {
    setUnauthorizedHandler(() => setIsAuthenticated(false));
  }, []);

  useEffect(() => {
    if (!isAuthenticated) return;

    apiFetch(`/api/profile`)
        .then((res) => {
          if (res.status === 404) return null;
          if (!res.ok) throw new Error(`Server error: ${res.status}`);
          return res.json();
        })
        .then((profile) => {
          setProfileStatus(profile ? "exists" : "missing");
        })
        .catch((err) => {
          setProfileErrorMsg(describeFetchError(err));
          setProfileStatus("error");
        });
  }, [isAuthenticated]);

  // Every tab change goes through here, so each screen starts at the top.
  function showTab(tab) {
    setActiveTab(tab);
    setIsProfileOpen(false);
    window.scrollTo(0, 0);
  }

  function openProfile() {
    setIsProfileOpen(true);
    window.scrollTo(0, 0);
  }

  function handleLogin() {
    showTab("today");
    setProfileStatus("loading");
    setIsAuthenticated(true);
  }

  function handleLogout() {
    clearToken();
    setIsAuthenticated(false);
  }

  function handleProfileSaved() {
    setProfileStatus("exists");
    setIsOnboarding(false);
    showTab("today");
  }

  // Logged in with a profile: the app itself.
  if (isAuthenticated && profileStatus === "exists") {
    let screen;
    if (isProfileOpen) {
      screen = (
          <>
            <NavBar title="Profile" backLabel="Today" onBack={() => showTab("today")} />
            <ProfileScreen onLogout={handleLogout} />
          </>
      );
    } else if (activeTab === "today") {
      screen = <TodayScreen onOpenProfile={openProfile} />;
    } else {
      const { title, Screen } = TAB_SCREENS[activeTab];
      // The key gives each tab its own NavBar, so a collapsed title isn't
      // carried over to the next tab.
      screen = (
          <Fragment key={activeTab}>
            <NavBar title={title} />
            <Screen />
          </Fragment>
      );
    }

    return (
        <main>
          {screen}
          <TabBar activeTab={activeTab} onTabChange={showTab} />
        </main>
    );
  }

  // Before that: login, loading and first-time setup.
  let content;

  if (!isAuthenticated) {
    content = <LoginScreen onLogin={handleLogin} />;
  } else if (profileStatus === "loading") {
    content = <p>Loading...</p>;
  } else if (profileStatus === "error") {
    content = <p className="error-banner">{profileErrorMsg}</p>;
  } else if (!isOnboarding) {
    content = <WelcomeScreen onGetStarted={() => setIsOnboarding(true)} />;
  } else {
    content = <ProfileScreen onSaved={handleProfileSaved} onLogout={handleLogout} />;
  }

  return (
      <main>
        <header>
          <h1>Fitness Tracker</h1>
          <ThemeToggle />
        </header>
        {content}
      </main>
  );
}
