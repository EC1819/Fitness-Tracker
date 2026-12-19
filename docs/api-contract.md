# API contract: what the frontend calls today

This is the "must keep working" checklist for the redesign. It lists every API call in `frontend/src`
(29 calls, 20 different method + path pairs). After a screen is rebuilt, check that its calls below still send the same
method, path and body, and still handle the same statuses.

To find the calls again: search `frontend/src` for `apiFetch(`, `useApi(` and `sendRequest(`. `useApi`
(`hooks/useApi.js`) is a hook around `apiFetch` for loading data. `sendRequest` (`requests.js`) is `apiFetch` with a
30-second limit, for writes.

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
| 10 | `GET` | `/api/measurements` | none | `features/body/MeasurementsSection.jsx` | Progress |
| 11 | `POST` | `/api/measurements` | yes | `components/MeasurementForm.jsx` | Progress (add sheet) |
| 12 | `GET` | `/api/metrics` | none | `features/body/MeasurementsSection.jsx` | Progress |
| 13 | `GET` | `/api/workouts` | none | `screens/WorkoutsScreen.jsx` | Strength |
| 14 | `POST` | `/api/workouts` | yes | `components/WorkoutForm.jsx` | Strength (add popup) |
| 15 | `DELETE` | `/api/workouts/{id}` | none | `components/WorkoutCard.jsx` | Strength |
| 16 | `GET` | `/api/workouts` | none | `features/workout/WorkoutLogger.jsx`, `saveWorkout.js` | Active workout |
| 17 | `GET` | `/api/exercises/best-sets` | none | `features/workout/WorkoutLogger.jsx` | Active workout |
| 18 | `GET` | `/api/program` | none | `features/workout/WorkoutLogger.jsx` | Active workout |
| 19 | `POST` | `/api/workouts` | yes | `features/workout/saveWorkout.js` | Active workout |
| 20 | `GET` | `/api/climb-sessions?from=2000-01-01&to=` | none | `screens/ClimbingScreen.jsx` | Climbing |
| 21 | `POST` | `/api/climb-sessions` | yes | `features/climbing/saveClimbSession.js` | Climbing log |
| 22 | `GET` | `/api/climb-sessions?from=&to=` (one day) | none | `features/climbing/saveClimbSession.js` | Climbing log, after an unclear save |
| 23 | `DELETE` | `/api/climb-sessions/{id}` | none | `features/climbing/saveClimbSession.js` | Climbing: session details, replacing an earlier save |
| 24 | `GET` | `/api/check-ins/weekly?weekStart=` | none | `screens/ProgressScreen.jsx` | Progress: check-in row |
| 25 | `GET` | `/api/check-ins/weekly?weekStart=` | none | `features/body/CheckInSheet.jsx` | Check-in sheet |
| 26 | `PUT` | `/api/check-ins/{weekStart}` | yes | `features/body/CheckInSheet.jsx` | Check-in sheet |
| 27 | `GET` | `/api/exercises/best-sets` | none | `features/body/PersonalRecords.jsx` | Progress: personal records |
| 28 | `GET` | `/api/program/proposals?status=PROPOSED` | none | `screens/ProposalsScreen.jsx` | Plan changes |
| 29 | `POST` | `/api/program/proposals/{id}/approve` and `/reject` | none | `screens/ProposalsScreen.jsx` | Plan changes |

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
  - On Sunday, `checkIn` says whether the check-in row is done.
  - All of Today's calls run again after a workout or climbing session is saved. A lift counts as done when a workout was saved with
    its `programDayId`.
- [ ] **7. `GET /api/climb-sessions?from=2027-01-04&to=2027-01-10`** uses only `sessionDate`.
- [ ] **8. `GET /api/program`** returns a list of days, shaped like call 5. Rest days are left out of "Coming up". The
  week strip uses it to know which days have a climb planned.
- [ ] **9. `GET /api/program/proposals?status=PROPOSED`** returns newest first. The purple
  row counts only `proposedBy` `CLAUDE`. If only mine are waiting, a plain row says so. With none, there is no row.

### Measurements

Response: a list of `id`, `measurementDate`, `bodyWeightLbs`, `neckIn`, `waistIn`, `hipIn`.

- [ ] **10. `GET /api/measurements`** shows the history list. `[]` shows the empty message.
- [ ] **11. `POST /api/measurements`**

  ```json
  {"measurementDate": "2026-03-02", "bodyWeightLbs": 180.5, "neckIn": 15, "waistIn": 32, "hipIn": null}
  ```

  - The date is text (`YYYY-MM-DD`); the rest are numbers. An empty hip field is sent as `null`, not `0` or `""`.
  - 201 closes the sheet, then calls 10 and 12 run again.
  - 400 keeps the sheet open and shows the field errors under the form.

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

### Climbing

Response: a list, newest first, of `id`, `sessionDate`, `gym`, `durationMinutes`, `notes` and `climbs`. Each climb has
`id`, `grade`, `attempts` and `sent`. Grade -1 is VB. A flash is `sent` with `attempts` 1.

- [ ] **20. `GET /api/climb-sessions?from=2000-01-01&to=2027-01-07`** loads the whole history once. The overview, the
  pyramid, the list and the details are all counted from it in `features/climbing/climbLogic.js`.
- [ ] **21. `POST /api/climb-sessions`**

  ```json
  {
    "sessionDate": "2027-01-05",
    "gym": "BROOKLINE",
    "durationMinutes": 90,
    "notes": null,
    "climbs": [{"grade": 3, "attempts": 2, "sent": true}]
  }
  ```

  - The session is kept in `localStorage` (key `ft_climb_draft`) until this succeeds. Future dates are refused in the
    form, because call 20 stops at today.
  - 201 deletes the draft, shows the summary and reloads the current screen.
  - 400 shows the field errors. Any other failure shows an error with Retry. Both keep the draft.
- [ ] **22. `GET /api/climb-sessions?from=2027-01-05&to=2027-01-05`** runs when call 21 got no answer, and before a retry.
  A session with the same gym and climbs counts as saved, so nothing is sent twice. If the draft was edited since, the
  sheet offers to replace the saved one (calls 23 and 21).
- [ ] **23. `DELETE /api/climb-sessions/{id}`** asks for confirmation first. 204 and 404 both count as deleted.

### Weekly check-in and records

- [ ] **24 and 25. `GET /api/check-ins/weekly?weekStart=2027-01-04`** uses only `checkIn`, which is `null` when that week
  has none. `weightChange` comes from the backend and is never calculated here.
- [ ] **26. `PUT /api/check-ins/2027-01-04`**

  ```json
  {"averageWeightLbs": 179.5, "waistInches": null, "notes": "Slept badly"}
  ```

  - It replaces the whole check-in, so all three fields are always sent, and saving is off until call 25 has loaded.
  - 200 and 201 run call 25 again. 400 shows the field errors under the form.
- [ ] **27. `GET /api/exercises/best-sets`** gives `exerciseName`, `weightLbs`, `reps` and `workoutDate`. Names that differ
  only in case or spaces are merged. The est. 1RM is worked out from that one set.

### Plan changes

- [ ] **28. `GET /api/program/proposals?status=PROPOSED`** uses `id`, `dayOfWeek`, `proposedBy`, `changeReason`,
  `previousPlan` (`null` for a new day) and `newPlan`. `features/claude/planDiff.js` compares the two plans.
- [ ] **29. `POST /api/program/proposals/{id}/approve`** or **`/reject`** has no body.
  - 200 shows a confirmation and runs call 28 again.
  - 409 on approve means the day changed after the proposal was made. Reloading doesn't change that proposal, so it can
    then only be rejected. 409 on reject, or 404, means it was already decided.

## Not called yet

Editing the plan, change history and the climbing reports (`/api/climbs/...`) exist in the backend (`docs/design-v2.md` §6), but no screen uses them yet. Add a row here
when one does.

## Missing from the backend

- A workout has no duration. It's shown once in the summary and then lost.
- There is no "weeks on plan" streak.
- There is no list of check-ins over a date range, only one week per request, so there is no bodyweight chart.
- A proposal that went stale can't be refreshed. It stays `PROPOSED` until it's rejected.
- `GET /api/climbs/pyramid` doesn't separate flashes, so the pyramid is counted in the frontend.
- `best-sets` counts names that differ only in case as different exercises, and has no best est. 1RM.
- The profile has no name. The avatar's initial comes from the username in the login token.
