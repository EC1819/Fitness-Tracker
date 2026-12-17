# API contract: what the frontend calls today

This is the "must keep working" checklist for the redesign. It lists every API call in `frontend/src`
(19 calls, 15 different method + path pairs). After a screen is rebuilt, check that its calls below still send the same
method, path and body, and still handle the same statuses.

To find the calls again: search `frontend/src` for `apiFetch(` and `useApi(`. `useApi` (`hooks/useApi.js`) is a hook
around `apiFetch` for loading data.

## Rules for every call

These live in `frontend/src/api.js`, which the redesign does not change.

- The address is `API_URL`: `VITE_API_URL` if set, otherwise `http://localhost:8080`.
- If a token is stored (`localStorage`, key `ft_token`), the header `Authorization: Bearer <token>` is added.
- A 401 from any endpoint except `/api/auth/login` deletes the token, and `App.jsx` shows the login screen.
- A request with a body also sends `Content-Type: application/json`.
- If the server can't be reached, the screen shows the message from `describeFetchError` (`errorMessages.js`).
- There is no logout endpoint. "Log out" only deletes the token.

## Overview

| # | Method | Endpoint | Body | Called from | Used on |
|---|---|---|---|---|---|
| 1 | `POST` | `/api/auth/login` | yes | `screens/LoginScreen.jsx` | Login |
| 2 | `GET` | `/api/profile` | none | `App.jsx` | App start and after login |
| 3 | `GET` | `/api/profile` | none | `screens/ProfileScreen.jsx` | Profile, first-time setup |
| 4 | `PUT` | `/api/profile` | yes | `screens/ProfileScreen.jsx` | Profile, first-time setup |
| 5 | `GET` | `/api/program/today?date=` | none | `screens/TodayScreen.jsx` | Today: the card |
| 6 | `GET` | `/api/check-ins/weekly?weekStart=` | none | `screens/TodayScreen.jsx` | Today: week strip, "This week" |
| 7 | `GET` | `/api/climb-sessions?from=&to=` | none | `screens/TodayScreen.jsx` | Today: week strip |
| 8 | `GET` | `/api/program` | none | `screens/TodayScreen.jsx` | Today: "Coming up", week strip |
| 9 | `GET` | `/api/program/proposals?status=PROPOSED` | none | `screens/TodayScreen.jsx` | Today: Claude row |
| 10 | `GET` | `/api/measurements` | none | `screens/BodyScreen.jsx` | Body |
| 11 | `POST` | `/api/measurements` | yes | `components/MeasurementForm.jsx` | Body (add popup) |
| 12 | `GET` | `/api/metrics` | none | `screens/BodyScreen.jsx` | Body |
| 13 | `GET` | `/api/workouts` | none | `screens/WorkoutsScreen.jsx` | Training |
| 14 | `POST` | `/api/workouts` | yes | `components/WorkoutForm.jsx` | Training (add popup) |
| 15 | `DELETE` | `/api/workouts/{id}` | none | `components/WorkoutCard.jsx` | Training |
| 16 | `GET` | `/api/workouts` | none | `features/workout/WorkoutLogger.jsx`, `saveWorkout.js` | Active workout |
| 17 | `GET` | `/api/exercises/best-sets` | none | `features/workout/WorkoutLogger.jsx` | Active workout |
| 18 | `GET` | `/api/program` | none | `features/workout/WorkoutLogger.jsx` | Active workout |
| 19 | `POST` | `/api/workouts` | yes | `features/workout/saveWorkout.js` | Active workout |

## Details

### Login

- [ ] **1. `POST /api/auth/login`**

  ```json
  {"username": "manny", "password": "..."}
  ```

  - 200 returns `{"token": "..."}`. The token is stored and the app opens.
  - Any other status shows the wrong-login message under the form.

### Profile

Response: `id`, `heightIn`, `sex`.

- [ ] **2. `GET /api/profile`** in `App.jsx` decides what to show.
  - 200 opens the app. 404 means no profile yet, so the welcome screen and first-time setup are shown.
  - Anything else shows an error banner.
- [ ] **3. `GET /api/profile`** in `ProfileScreen.jsx` fills in the form. 404 leaves it empty and is not an error.
- [ ] **4. `PUT /api/profile`** creates or replaces the profile.

  ```json
  {"heightIn": 70, "sex": "MALE"}
  ```

  - `heightIn` is a number. `sex` is `MALE` or `FEMALE`.
  - 200 shows "Profile saved." and, during first-time setup, opens Today.
  - 400 shows the field errors under the form.

### Today

All dates are the phone's local date, never UTC and never the server's. The week is Monday to Sunday. Each request
stands alone: if one fails, only its own sections show an error with Retry.

- [ ] **5. `GET /api/program/today?date=2027-01-07`** returns one day: `id`, `dayOfWeek`, `sessionType`, `name`,
  `location`, `startTime`, `exercises`.
  - 404 means nothing is planned. It shows "Rest day", not an error. A `REST` day looks the same.
- [ ] **6. `GET /api/check-ins/weekly?weekStart=2027-01-04`** uses `lifts`, `sets` and `climbing` from the report.
  - `weekStart` must be a Monday. The report calls every unfinished lift `missed`, also future ones, so the week strip
    compares the date with today. Two workouts linked to one day give two rows, so days are counted, not rows.
  - All of Today's calls run again after the active workout is saved. A lift counts as done when a workout was saved with
    its `programDayId`.
- [ ] **7. `GET /api/climb-sessions?from=2027-01-04&to=2027-01-10`** uses only `sessionDate`.
- [ ] **8. `GET /api/program`** returns a list of days, shaped like call 5. Rest days are left out of "Coming up". The
  week strip uses it to know which days have a climb planned.
- [ ] **9. `GET /api/program/proposals?status=PROPOSED`** returns newest first. Only `proposedBy` `CLAUDE` counts. The
  row is hidden when there are none.

### Measurements

Response: a list of `id`, `measurementDate`, `bodyWeightLbs`, `neckIn`, `waistIn`, `hipIn`.

- [ ] **10. `GET /api/measurements`** shows the history table. `[]` shows the empty message.
- [ ] **11. `POST /api/measurements`**

  ```json
  {"measurementDate": "2026-03-02", "bodyWeightLbs": 180.5, "neckIn": 15, "waistIn": 32, "hipIn": null}
  ```

  - The date is text (`YYYY-MM-DD`); the rest are numbers. An empty hip field is sent as `null`, not `0` or `""`.
  - 201 closes the popup, then calls 10 and 12 run again.
  - 400 keeps the popup open and shows the field errors under the form.

### Metrics

Response: `measurementDate`, `bodyFatPercentage`, `ffmi`.

- [ ] **12. `GET /api/metrics`**
  - 404 means there is no profile or no measurement yet. It shows the empty message, not an error.
  - The backend answers 400 when body fat can't be calculated from the measurements. The screen shows that as an error
    banner.

### Workouts

Response: a list, newest first, of `id`, `workoutDate`, `programDayId`, `notes` and `sets`. Each set has `id`,
`exerciseName`, `setNumber`, `reps`, `weightLbs`, `repsLeft`. `programDayId` and `repsLeft` are `null` when they were left
out.

- [ ] **13. `GET /api/workouts`** shows the full list. `[]` shows the empty message.
- [ ] **14. `POST /api/workouts`**

  ```json
  {
    "workoutDate": "2026-03-02",
    "notes": null,
    "sets": [
      {"exerciseName": "Squat", "setNumber": 1, "reps": 5, "weightLbs": 225},
      {"exerciseName": "Squat", "setNumber": 2, "reps": 5, "weightLbs": 225}
    ]
  }
  ```

  - Empty notes are sent as `null`.
  - The form has one row per exercise with a number of sets. `rowsToSets` turns it into **one object per set**.
    `setNumber` starts at 1 for each exercise and keeps counting if the same exercise is in two rows.
  - `weightLbs` `0` means bodyweight.
  - This form doesn't send the optional `programDayId` and `repsLeft`.
  - 201 closes the popup, then call 13 runs again.
  - 400 keeps the popup open and shows the field errors under the form.
- [ ] **15. `DELETE /api/workouts/{id}`** asks for confirmation first and has no body.
  - 204 runs call 13 again. Any other status shows an error on that card.

### Active workout

Everything you log is kept in `localStorage` (key `ft_workout_draft`) until call 19 succeeds. If calls 16 to 18 fail,
logging still works.

- [ ] **16. `GET /api/workouts`** gives the "Previous" column, the grey suggestions, the exercise names and the PR check.
  - It also runs before call 19 when an earlier try may have reached the server. If the workout is already there, it
    isn't sent again.
- [ ] **17. `GET /api/exercises/best-sets`** is for the PR check. It returns the heaviest set, which isn't always the best
  estimated 1RM, so the PR check also uses call 16.
- [ ] **18. `GET /api/program`** adds the planned exercise names to "Add exercise".
- [ ] **19. `POST /api/workouts`**

  ```json
  {
    "workoutDate": "2027-01-07",
    "programDayId": 4,
    "notes": null,
    "sets": [
      {"exerciseName": "Hack squat", "setNumber": 1, "reps": 12, "weightLbs": 135, "repsLeft": 1},
      {"exerciseName": "Hack squat", "setNumber": 2, "reps": 10, "weightLbs": 135, "repsLeft": null}
    ]
  }
  ```

  - Only completed sets are sent. `workoutDate` is the phone's local date when the workout **started**.
  - `repsLeft` is reps in reserve, 0 or more, or `null` when left blank.
  - 201 deletes the draft, shows the summary and reloads the current screen.
  - 400 with `{"programDayId": "does not exist"}` means the day was deleted from the plan. Retry sends `null` instead.
  - Any other failure, or no answer within 30 seconds, keeps the draft and shows an error with Retry.

## Not called yet

Approving and rejecting proposals, editing the plan, change history, saving a check-in, logging or deleting a climb, the
climbing reports exist in the backend (`docs/design-v2.md` §6), but no screen uses them yet. Add a row here
when one does.

## Missing from the backend

- A workout has no duration. It's shown once in the summary and then lost.
- There is no "weeks on plan" streak.
- The profile has no name. The avatar's initial comes from the username in the login token.
