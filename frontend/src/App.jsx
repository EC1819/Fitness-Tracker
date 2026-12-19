import { Fragment, useEffect, useState } from "react";
import "./App.css";
import { apiFetch, clearToken, getToken, setUnauthorizedHandler } from "./api";
import { describeFetchError } from "./errorMessages";
import { todayIso } from "./dateUtils";
import { startClimbDraft } from "./features/climbing/climbDraft";
import { gymFromLocation } from "./features/climbing/climbLogic";
import { useClimbDraft } from "./features/climbing/useClimbDraft";
import { startDraft } from "./features/workout/workoutDraft";
import { useWorkoutDraft } from "./features/workout/useWorkoutDraft";
import ActiveClimbSession from "./screens/ActiveClimbSession.jsx";
import ActiveWorkout from "./screens/ActiveWorkout.jsx";
import TodayScreen from "./screens/TodayScreen.jsx";
import WorkoutsScreen from "./screens/WorkoutsScreen.jsx";
import ClimbingScreen from "./screens/ClimbingScreen.jsx";
import ProgressScreen from "./screens/ProgressScreen.jsx";
import ProposalsScreen from "./screens/ProposalsScreen.jsx";
import ProfileScreen from "./screens/ProfileScreen.jsx";
import WelcomeScreen from "./screens/WelcomeScreen.jsx";
import LoginScreen from "./screens/LoginScreen.jsx";
import ThemeToggle from "./components/ThemeToggle.jsx";
import NavBar from "./ui/NavBar.jsx";
import TabBar from "./ui/TabBar.jsx";

// Today isn't here: it draws its own NavBar, with the date and the avatar.
const TAB_TITLES = { strength: "Strength", climbing: "Climbing", progress: "Progress" };

export default function App() {
  const [activeTab, setActiveTab] = useState("today");
  const [isProfileOpen, setIsProfileOpen] = useState(false);
  const [isProposalsOpen, setIsProposalsOpen] = useState(false);
  const [isAuthenticated, setIsAuthenticated] = useState(() => Boolean(getToken()));
  const [profileStatus, setProfileStatus] = useState("loading");
  const [profileErrorMsg, setProfileErrorMsg] = useState("");
  const [isOnboarding, setIsOnboarding] = useState(false);

  // The workout in progress lives here, above the tabs, so it survives
  // switching between them. savedCount goes up after each saved workout
  // or climbing session.
  const workout = useWorkoutDraft();
  const [isWorkoutOpen, setIsWorkoutOpen] = useState(false);
  const climb = useClimbDraft();
  const [isClimbOpen, setIsClimbOpen] = useState(false);
  const [savedCount, setSavedCount] = useState(0);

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
    setIsProposalsOpen(false);
    window.scrollTo(0, 0);
  }

  function openProfile() {
    setIsProfileOpen(true);
    window.scrollTo(0, 0);
  }

  function openProposals() {
    setIsProposalsOpen(true);
    window.scrollTo(0, 0);
  }

  // Opens the climbing log. A session you already started is kept as it is.
  // day is today's planned climb, or left out when it opens from Climbing.
  function logClimb(day) {
    if (!climb.draft?.isTouched) {
      climb.update(() => startClimbDraft(todayIso(), gymFromLocation(day?.location)));
    }
    setIsClimbOpen(true);
  }

  function startWorkout(day) {
    workout.update(() => startDraft(day, todayIso(), Date.now()));
    setIsWorkoutOpen(true);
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

  // Logged in with a profile: the app itself. With a session in progress it
  // also opens when the profile couldn't be loaded, so bad gym wifi can't lock
  // you out of what you logged.
  const hasDraft = workout.draft !== null;
  const hasClimbDraft = Boolean(climb.draft?.isTouched);
  const isReady =
      profileStatus === "exists" || (profileStatus === "error" && (hasDraft || hasClimbDraft));
  if (isAuthenticated && isReady) {
    let screen;
    if (isProfileOpen) {
      screen = (
          <>
            <NavBar title="Profile" backLabel="Today" onBack={() => showTab("today")} />
            <ProfileScreen onLogout={handleLogout} />
          </>
      );
    } else if (isProposalsOpen) {
      screen = (
          <>
            <NavBar title="Plan changes" backLabel="Today" onBack={() => showTab("today")} />
            <ProposalsScreen />
          </>
      );
    } else if (activeTab === "today") {
      screen = (
          <TodayScreen
              hasDraft={hasDraft}
              hasClimbDraft={hasClimbDraft}
              onStartWorkout={startWorkout}
              onResumeWorkout={() => setIsWorkoutOpen(true)}
              onLogClimb={logClimb}
              onOpenProfile={openProfile}
              onOpenProposals={openProposals}
          />
      );
    } else {
      // The key gives each tab its own NavBar, so a collapsed title isn't
      // carried over to the next tab.
      screen = (
          <Fragment key={activeTab}>
            <NavBar title={TAB_TITLES[activeTab]} />
            {activeTab === "strength" && <WorkoutsScreen />}
            {activeTab === "climbing" && (
                <ClimbingScreen hasClimbDraft={hasClimbDraft} onLogClimb={() => logClimb()} />
            )}
            {activeTab === "progress" && <ProgressScreen />}
          </Fragment>
      );
    }

    return (
        <main className={hasDraft ? "has-workout-bar" : undefined}>
          {/* A new key makes React rebuild the screen, which loads its data
              again. That's how a saved session shows up right away. */}
          <Fragment key={savedCount}>{screen}</Fragment>
          <ActiveWorkout
              workout={workout}
              isOpen={isWorkoutOpen}
              onOpen={() => setIsWorkoutOpen(true)}
              onHide={() => setIsWorkoutOpen(false)}
              onSaved={() => setSavedCount((prev) => prev + 1)}
          />
          <ActiveClimbSession
              climb={climb}
              isOpen={isClimbOpen}
              onHide={() => setIsClimbOpen(false)}
              onSaved={() => setSavedCount((prev) => prev + 1)}
          />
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
