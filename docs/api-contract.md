# API contract: what the frontend calls today

This is the "must keep working" checklist for the redesign. It lists every `apiFetch` call in `frontend/src`
(13 calls, 9 different method + path pairs). After a screen is rebuilt, check that its calls below still send the same
method, path and body, and still handle the same statuses.

To find the calls again: search `frontend/src` for `apiFetch(`.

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
| 5 | `GET` | `/api/measurements` | none | `screens/HomeScreen.jsx` | Home |
| 6 | `GET` | `/api/measurements` | none | `screens/BodyScreen.jsx` | Body |
| 7 | `POST` | `/api/measurements` | yes | `components/MeasurementForm.jsx` | Body (add popup) |
| 8 | `GET` | `/api/metrics` | none | `screens/HomeScreen.jsx` | Home |
| 9 | `GET` | `/api/metrics` | none | `screens/BodyScreen.jsx` | Body |
| 10 | `GET` | `/api/workouts` | none | `screens/HomeScreen.jsx` | Home |
| 11 | `GET` | `/api/workouts` | none | `screens/WorkoutsScreen.jsx` | Workouts |
| 12 | `POST` | `/api/workouts` | yes | `components/WorkoutForm.jsx` | Workouts (add popup) |
| 13 | `DELETE` | `/api/workouts/{id}` | none | `components/WorkoutCard.jsx` | Workouts |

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
  - 200 shows "Profile saved." and, during first-time setup, opens Home.
  - 400 shows the field errors under the form.

### Measurements

Response: a list of `id`, `measurementDate`, `bodyWeightLbs`, `neckIn`, `waistIn`, `hipIn`.

- [ ] **5. `GET /api/measurements`** on Home shows the newest weight (sorted in the browser). `[]` shows the empty message.
- [ ] **6. `GET /api/measurements`** on Body shows the history table. `[]` shows the empty message.
- [ ] **7. `POST /api/measurements`**

  ```json
  {"measurementDate": "2026-03-02", "bodyWeightLbs": 180.5, "neckIn": 15, "waistIn": 32, "hipIn": null}
  ```

  - The date is text (`YYYY-MM-DD`); the rest are numbers. An empty hip field is sent as `null`, not `0` or `""`.
  - 201 closes the popup, then calls 6 and 9 run again.
  - 400 keeps the popup open and shows the field errors under the form.

### Metrics

Response: `measurementDate`, `bodyFatPercentage`, `ffmi`.

- [ ] **8. `GET /api/metrics`** on Home.
- [ ] **9. `GET /api/metrics`** on Body.
  - Both: 404 means there is no profile or no measurement yet. It shows the empty message, not an error.
  - The backend answers 400 when body fat can't be calculated from the measurements. Both screens show that as an
    error banner.

### Workouts

Response: a list of `id`, `workoutDate`, `notes` and `sets`. Each set has `id`, `exerciseName`, `setNumber`, `reps`,
`weightLbs`.

- [ ] **10. `GET /api/workouts`** on Home. The browser keeps only this week's workouts (Monday to Sunday).
- [ ] **11. `GET /api/workouts`** on Workouts shows the full list. `[]` shows the empty message.
- [ ] **12. `POST /api/workouts`**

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
  - 201 closes the popup, then call 11 runs again.
  - 400 keeps the popup open and shows the field errors under the form.
- [ ] **13. `DELETE /api/workouts/{id}`** asks for confirmation first and has no body.
  - 204 runs call 11 again. Any other status shows an error on that card.

## Not called yet

The program, proposal, check-in, climbing and best-set endpoints exist in the backend (`docs/design-v2.md` §6) but no
screen uses them yet. Add a row here when one does.
