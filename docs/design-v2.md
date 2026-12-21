# Fitness Tracker v2 – Design Doc

**Build status:** the V2 and V3 tables, the program endpoints (§6.1), the proposal endpoints (§6.2), the weekly
check-in report (§5.1, §6.3), the climbing endpoints and reports (§5.2, §6.5), and Claude's six tools with their OAuth
sign-in (end of §6) exist. Anything marked *not built yet* is design only.

## 1. Goal

What problem does v2 solve for me, in 2–3 sentences?

The main goal of this project to combine all my fitness tracking between logging in my workouts at the gym and climbing.
Currently, when working out to track out my workouts out I just use my notes app and mark down what I worked on and for
how many sets.

However, since I am now following a workout plan which is changing every week based on my progress it takes time for me
make sure that I am following my plan. Since I have to look at the plan made and make sure that I am completing it by
switching between 2 apps. This is really tedious and a waste of time since it can be optimized.

I want to improve my existing fitness tracker by creating a centralized application that tracks my planned workouts,
completed workouts, climbing sessions, and weekly progress. I also want to integrate Claude so that it can analyze my
progress and help update my workout plan based on the information I log.

## 2. Features (v2)

List each one: login, Today screen, log against plan, climbing log,
weekly check-in, change history, Claude connector, AI features.

1. **User Authentication:** Add a login and logout system so that my fitness information is private and only authorized
   users can access it.

2. **Dashboard / Today Screen:** Create a home screen that displays today's planned workout, including exercises, sets,
   rep ranges, and recommended weights.

3. **Log Workouts Against a Plan:** Allow me to log completed exercises and sets directly against my planned workout.
   This will make it easier to compare what I planned to do against what I actually completed.

4. **Climbing Log:** Add a climbing feature that allows me to log individual climbs, including their grades, number of
   attempts, and whether I successfully completed them.

5. **Weekly Check-In:** Create a weekly summary showing my progress, including completed workouts compared to planned
   workouts, completed sets, average body weight, waist measurements, and climbing performance.

6. **Rest Timer:** Include a rest timer that I can use between sets while working out.

7. **Change History:** Track changes made to my workout plan so I can see what was changed, when it was changed, and
   what the previous plan looked like.

8. **Claude Connector:** Allow Claude to access my fitness information through API tools. Claude should be able to
   retrieve my workout plan, view recent workout and climbing logs, analyze weekly progress, and recommend changes to my
   program.

9. **AI Features:** Use Claude to analyze my workout history and progress to recommend adjustments to my exercises,
   sets, repetitions, and weights. Claude should also be able to help identify areas where I am progressing or falling
   behind.

## 3. Not in v2

What am I leaving out on purpose?

I am leaving out the machine learning feature on how to calculate when a person would reach their goals. The reason
being is that there is not that much information when first starting out, and it could make mistakes. Having the feature
could lead to people putting trust in a number that is not totally correct. Another feature that is not in vs is the 3D
climb visualization

## 4. New tables

For each: name, columns (with units), keys, and what's stored vs. calculated.
Hint: a program has planned sessions; a session has planned exercises;
a logged workout can point to the planned session it came from.

### 4.1 `program_days`

Stores the planned workout or climbing session for each day of the week. One row represents one day in the weekly
program.

| Column         | Data Type    | Nullable | Description                              |
|----------------|--------------|----------|------------------------------------------|
| `id`           | BIGINT       | No       | Primary key (generated identity)         |
| `day_of_week`  | INT          | No       | Day of the week (1 = Monday, 7 = Sunday) |
| `session_type` | VARCHAR(10)  | No       | Type of session (LIFT, CLIMB, REST)      |
| `name`         | VARCHAR(100) | No       | Name of the planned session              |
| `location`     | VARCHAR(100) | Yes      | Gym or climbing location                 |
| `start_time`   | TIME         | Yes      | Planned start time                       |

`location` and `start_time` are nullable because not every day has them (a rest day has no place or start time).

**Keys and constraints:**

- `id` is the primary key.
- `day_of_week` must be between 1 and 7 (`CHECK`).
- `day_of_week` is `UNIQUE`, so only one planned session is stored per day in the initial design.
- `session_type` must be `LIFT`, `CLIMB`, or `REST` (`CHECK`).

### 4.2 `planned_exercises`

Stores the exercises associated with a planned lifting session. Each row represents one exercise within a particular
workout.

| Column             | Data Type    | Nullable | Description                                     |
|--------------------|--------------|----------|-------------------------------------------------|
| `id`               | BIGINT       | No       | Primary key (generated identity)                |
| `program_day_id`   | BIGINT       | No       | Foreign key referencing `program_days.id`       |
| `position`         | INT          | No       | Order in which the exercise should be performed |
| `exercise_name`    | VARCHAR(100) | No       | Name of the exercise                            |
| `sets`             | INT          | No       | Number of planned sets                          |
| `rep_min`          | INT          | No       | Minimum number of repetitions per set           |
| `rep_max`          | INT          | No       | Maximum number of repetitions per set           |
| `rir_min`          | INT          | No       | Minimum repetitions in reserve                  |
| `rir_max`          | INT          | No       | Maximum repetitions in reserve                  |
| `start_weight_lbs` | NUMERIC(6,2) | Yes      | Recommended starting weight in pounds (lbs)     |

`start_weight_lbs` is nullable because some exercises have no starting weight (bodyweight exercises, or a new exercise
I have not tested yet).

**Keys and constraints:**

- `id` is the primary key.
- `program_day_id` is a foreign key referencing `program_days.id` with `ON DELETE CASCADE`: deleting a planned day
  also deletes its planned exercises.
- `position` determines the order of exercises and must be greater than 0.
- `(program_day_id, position)` is `UNIQUE`, so two exercises on the same day cannot share a position. The index behind
  this constraint also covers lookups by `program_day_id`.
- `sets` and `rep_min` must be greater than 0, and `rir_min` must be 0 or more.
- `rep_max >= rep_min` and `rir_max >= rir_min`.
- `start_weight_lbs` cannot be negative.

### 4.3 `climb_sessions`

Stores individual climbing sessions. Each row represents one visit to a climbing gym.

| Column             | Data Type   | Nullable | Description                                   |
|--------------------|-------------|----------|-----------------------------------------------|
| `id`               | BIGINT      | No       | Primary key (generated identity)              |
| `session_date`     | DATE        | No       | Date of the climbing session                  |
| `gym`              | VARCHAR(20) | No       | Climbing gym (`BROOKLINE` or `SOUTH_BOSTON`)  |
| `duration_minutes` | INT         | Yes      | Total session duration in minutes             |
| `notes`            | TEXT        | Yes      | Additional notes about the session            |

`duration_minutes` and `notes` are nullable because I may not time a session or have anything to write about it.

**Keys and constraints:**

- `id` is the primary key.
- `gym` must be `BROOKLINE` or `SOUTH_BOSTON` (`CHECK`). Adding another gym needs a new migration.
- `duration_minutes`, when provided, must be greater than 0.
- One climbing session can contain multiple climbs.

### 4.4 `climbs`

Stores individual climbs completed or attempted during a climbing session.

| Column             | Data Type | Nullable | Description                                                  |
|--------------------|-----------|----------|--------------------------------------------------------------|
| `id`               | BIGINT    | No       | Primary key (generated identity)                             |
| `climb_session_id` | BIGINT    | No       | Foreign key referencing `climb_sessions.id`                  |
| `grade`            | INT       | No       | Climbing grade (VB = -1, V0 = 0, V1 = 1, etc.)               |
| `attempts`         | INT       | No       | Number of attempts made                                      |
| `sent`             | BOOLEAN   | No       | Whether the climb was successfully completed (default FALSE) |

**Keys and constraints:**

- `id` is the primary key.
- `climb_session_id` is a foreign key referencing `climb_sessions.id` with `ON DELETE CASCADE`: deleting a session
  also deletes its climbs.
- `grade` must be between -1 and 17 (`CHECK`).
- `attempts` must be at least 1.
- `climb_session_id` has its own index (`idx_climbs_climb_session_id`).
- One climbing session can have many climbs.

### 4.5 `weekly_checkins`

Stores weekly progress information, including body measurements and notes.

| Column               | Data Type    | Nullable | Description                                 |
|----------------------|--------------|----------|---------------------------------------------|
| `id`                 | BIGINT       | No       | Primary key (generated identity)            |
| `week_start`         | DATE         | No       | Monday of the check-in week                 |
| `average_weight_lbs` | NUMERIC(5,2) | Yes      | Average body weight for the week (lbs)      |
| `waist_inches`       | NUMERIC(5,2) | Yes      | Waist measurement (inches)                  |
| `notes`              | TEXT         | Yes      | Additional weekly progress notes            |
| `created_at`         | TIMESTAMPTZ  | No       | Date and time the check-in was created      |
| `updated_at`         | TIMESTAMPTZ  | No       | Date and time the check-in was last updated |

The weight, waist, and notes columns are nullable so I can save a check-in even if I skipped one of the measurements.

`created_at` and `updated_at` both default to `now()` when a row is inserted. The database does **not** change
`updated_at` on later edits (there is no trigger), so the backend has to set it.

**Keys and constraints:**

- `id` is the primary key.
- `week_start` must be unique.
- `week_start` must be a Monday (`CHECK (EXTRACT(ISODOW FROM week_start) = 1)`).
- `average_weight_lbs` and `waist_inches`, when provided, must be greater than 0.

**Why is `week_start` unique?**

I only want one weekly check-in for each week. Making `week_start` unique prevents duplicate check-ins for the same
week. If I need to make changes, I can update the existing record instead of creating another one.

### 4.6 `plan_changes`

Stores proposed changes to the workout program, including changes proposed by Claude, and whether each one was
approved or rejected.

| Column           | Data Type   | Nullable | Description                                               |
|------------------|-------------|----------|-----------------------------------------------------------|
| `id`             | BIGINT      | No       | Primary key (generated identity)                          |
| `program_day_id` | BIGINT      | Yes      | Foreign key referencing `program_days.id`                 |
| `status`         | VARCHAR(10) | No       | `PROPOSED` (default), `APPROVED`, or `REJECTED`           |
| `proposed_by`    | VARCHAR(10) | No       | `ME` or `CLAUDE`                                          |
| `previous_plan`  | JSONB       | Yes      | Previous version of the workout plan                      |
| `new_plan`       | JSONB       | No       | Proposed version of the workout plan                      |
| `change_reason`  | TEXT        | Yes      | Explanation for why the plan should change                |
| `created_at`     | TIMESTAMPTZ | No       | Date and time the change was proposed (default `now()`)   |
| `decided_at`     | TIMESTAMPTZ | Yes      | Date and time the change was approved or rejected         |
| `day_of_week`    | INT         | Yes      | Weekday the change is for, 1–7 (added in V3)              |
| `version`        | BIGINT      | No       | Update counter for `@Version` (added in V3, default 0)    |

**Why these columns are nullable:**

- `program_day_id`: the history must survive when a program day is deleted, so the link is cleared instead of the row
  being removed.
- `previous_plan`: a newly created program day has no previous plan.
- `change_reason`: a reason is optional.
- `decided_at`: stays `NULL` while the change is still waiting for a decision.
- `day_of_week`: `NULL` only on rows from before V3 whose day had been deleted. A proposal for a new day has no
  `program_day_id` yet, so this is how approval knows which day to create.

**Keys and constraints:**

- `id` is the primary key.
- `program_day_id` is a foreign key referencing `program_days.id` with `ON DELETE SET NULL`.
- `status` and `proposed_by` are limited to the values above (`CHECK`).
- `previous_plan` and `new_plan` each store a snapshot of one whole day as a JSON object, in the shape of the `PUT` body
  (§6.1). `previous_plan` is SQL `NULL` when the day did not exist before.

My own edits (`PUT`) write rows with `status = 'APPROVED'`, `proposed_by = 'ME'`, `decided_at` filled in and
`change_reason` empty. Proposals (§6.2) start as `PROPOSED` and are updated in place when decided.

**V3 additions (`V3__add_plan_change_day.sql`):**

- `day_of_week` stores the weekday a change is for (1 = Monday, 7 = Sunday, `CHECK` 1–7). It is needed because a
  proposal can be made for a weekday that has no `program_days` row yet. In that case `program_day_id` is `NULL` and
  cannot say which weekday the proposal is for, so approval reads the weekday from here and creates the day. V3 also
  fills it in for older rows by copying the weekday from their day; it stays `NULL` for rows whose day was already
  deleted.
- `version` is a counter used with JPA's `@Version` annotation for **optimistic locking**. Hibernate adds 1 on every
  update and adds `WHERE version = ?` to it. If two requests load the same proposal and both try to decide it, the first
  update succeeds and raises the version. The second update matches no row, Hibernate throws an
  `OptimisticLockingFailureException`, and the API answers 409. Without it, the second request could silently overwrite
  the first.
- `version` is **separate from the stale-plan check** (§6.2). The stale check compares `previous_plan` with what the day
  looks like *now* and catches a day that changed *while a proposal was waiting*. `version` only catches two requests
  deciding *the same proposal at the same instant*. One protects the program, the other protects the proposal row.

This table allows me to see how my workout program changes over time. It also allows me to understand why Claude
recommended certain adjustments.

### 4.7 Changes to Existing Tables

**`workouts`**

Add the following column:

| Column           | Data Type | Nullable | Description                               |
|------------------|-----------|----------|-------------------------------------------|
| `program_day_id` | BIGINT    | Yes      | Foreign key referencing `program_days.id` |

This column connects a completed workout to the planned workout it came from.

It is nullable because workouts logged before V2 have no planned day, and a workout does not have to follow the plan.
It uses `ON DELETE SET NULL`: deleting a planned day never deletes logged workouts, it only clears the link. It has its
own index (`idx_workouts_program_day_id`).

**`exercise_sets`**

Add the following column:

| Column      | Data Type | Nullable | Description                                         |
|-------------|-----------|----------|-----------------------------------------------------|
| `reps_left` | INT       | Yes      | Reps in reserve (RIR): how many more I could've done |

It is nullable because sets logged before V2 have no RIR value. When provided, it must be 0 or more (`CHECK`).

**API note:** `POST /api/workouts` accepts both as optional fields: `programDayId` on the workout and `repsLeft` on each
set. Requests without them work as before and store `NULL`. A `programDayId` that does not exist is a 400 with
`{"programDayId": "does not exist"}`, and nothing is saved. Every workout response includes both.

**`workouts.source` (V6)**

| Column   | Data Type   | Nullable | Description                                                  |
|----------|-------------|----------|--------------------------------------------------------------|
| `source` | VARCHAR(10) | No       | Where the workout came from: `APP` (default) or `IMPORT`     |

```sql
ALTER TABLE workouts
    ADD COLUMN source VARCHAR(10) NOT NULL DEFAULT 'APP',
    ADD CONSTRAINT workouts_source_valid CHECK (source IN ('APP', 'IMPORT')),
    ADD CONSTRAINT workouts_import_has_client_id CHECK (source = 'APP' OR client_id IS NOT NULL);
```

- Every row that existed before V6 became `APP` through the default. V6 changed no other column, row or table.
- `APP` is every workout saved through `POST /api/workouts`. `WorkoutRequest` has no `source` field, and Spring Boot's
  Jackson setup skips unknown JSON fields, so a `"source"` in the body has no effect: the app can't save `IMPORT`.
- `IMPORT` is history from before the app. An `IMPORT` row must have a `client_id` (second `CHECK`), and `client_id` is
  already `UNIQUE` (V4, `workouts_client_id_key`), so the same imported workout can't be saved twice.
- **Internal import path.** `WorkoutService.importWorkout(request)` is the only code that creates `IMPORT` workouts. It
  refuses a request without a `clientId` (`{"clientId": "must not be null"}`), runs the same Bean Validation rules
  `@Valid` runs for an app save (`ConstraintViolationException` when one breaks) and the same database lookups
  (`programDayId`, `plannedExerciseId`). It is idempotent: a `clientId` that is already saved returns that workout and
  inserts nothing. No controller and no Claude tool calls it; `WorkoutSourceRulesTest` fails if one starts to. The only
  caller is the one-time history import runner (§4.10).
- **Planned name as text.** `importWorkout(request, plannedNamesByPosition)` also takes, for exercises of imported
  history that replaced a planned one, the planned exercise's name by position. It is stored in
  `workout_exercises.planned_exercise_name` with `planned_exercise_id` `NULL`, because the plan of that time isn't in
  the app. Each name must match an exercise position, be non-blank, fit 100 characters and not come with a
  `plannedExerciseId`; otherwise it is refused (`InvalidFieldException`) and nothing is saved. `WorkoutExerciseRequest`
  has no such field, so the API can't set it (`ImportOnlyFieldsApiTest`).
- `source` is in every workout response (`GET /api/workouts`, `GET /api/workouts/{id}`, the `POST` answer) and on each
  workout of `get_recent_logs`.

**Plan start date.** `app.plan-start-date` (`PLAN_START_DATE`, default `2027-01-11`, a Monday) is the first day of the
training plan; everything before it is history. It is read into `PlanProperties` as a `LocalDate`. A value that isn't a
date (or is empty) stops the app at startup with `PLAN_START_DATE must be a date like 2027-01-11, but was '…'`.

A workout is **current training** only if `source = 'APP'` and `workout_date >=` the plan start date. Everything else
(`IMPORT` history, app workouts dated before the start) is history: it is still shown, but it never counts toward the
plan.

- **Where the rule lives.** Once, in `service/CurrentTraining.java`, which reads `PlanProperties`. It holds the rule in
  its two forms side by side: `CurrentTraining.SQL`, the fragment `(w.source = 'APP' AND w.workout_date >= :planStart)`
  used by every `JdbcClient` query (the workouts table must be called `w`), and `isCurrent(Workout)` for workouts
  Hibernate has loaded. `CurrentTrainingTest` checks that both give the same answer on the same rows. No other file
  repeats the date or the rule; the frontend gets the date from the backend (`planStartDate` in the weekly report).
- **Who uses it.** The weekly report (§5.1, §6.3) and `get_week` count only current training for lifting; the history
  endpoints with `?scope=current` (§6.6); and "done" in `get_today` and `GET /api/program/today` (§6.1).
- **`TrainingHistoryService`** holds the two lookups built on the rule that work on loaded workouts: the workout list
  by scope and "is this planned day done on this date". They are not in `WorkoutService` because the import program
  (§4.10) builds `WorkoutService` on its own, without the plan settings.

### 4.8 Relationships and Deletion Behavior

| Child column                       | References          | When the parent is deleted       |
|------------------------------------|---------------------|----------------------------------|
| `planned_exercises.program_day_id` | `program_days.id`   | Planned exercises are deleted    |
| `workouts.program_day_id`          | `program_days.id`   | Workout is kept, link set to NULL |
| `plan_changes.program_day_id`      | `program_days.id`   | History is kept, link set to NULL |
| `climbs.climb_session_id`          | `climb_sessions.id` | Climbs are deleted               |
| `exercise_sets.workout_id` (V1)    | `workouts.id`       | Sets are deleted                 |

`weekly_checkins` has no foreign keys.

### 4.9 Planned Exercises vs. Logged Exercise Sets

- `planned_exercises` is the **plan**: one row per exercise on a planned day, with a target number of sets, a rep range,
  and an RIR range.
- `exercise_sets` is the **log**: one row per set I actually performed, with the reps, weight, and reps left.

There is no foreign key between the two. A logged workout points to its planned day through `workouts.program_day_id`,
and individual sets are compared to planned exercises by `exercise_name`. This means the names have to match exactly.

### 4.10 One-time history import runner (built)

Loads the approved history file (`import-data/history-import.json`, format `fitness-tracker-history-import` version 1)
through `WorkoutService.importWorkout` as `IMPORT` workouts. The file is personal data: `import-data/` is in
`.gitignore` and the file is never committed. It is approved data, so the runner never changes a value: anything it
can't import exactly stops the run.

**How it starts.** `HistoryImportApplication` (package `importer`) is its own small program with its own `main`. It
always turns on the `import` profile (which reads `application-import.yaml`) and never starts a web server. It is not a
`@SpringBootApplication`: it enables Spring Boot's auto-configuration, points `@EntityScan` and
`@EnableJpaRepositories` at `model/` and `repository/`, and imports only `WorkoutService` and the import's own beans.
So it needs no login or OAuth secrets, and builds no controllers, security or Claude tools. Every import class has
`@Profile("import")`, so the normal app and the tests (which scan the same package) never build them
(`ImportRunnerNotActiveTest`). It exits with code 0 when the dry run or the import succeeded, 1 otherwise.

**Settings** (command-line arguments; the connection comes from `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` as for the app):

| Setting                       | Meaning                                                                        |
|-------------------------------|--------------------------------------------------------------------------------|
| `app.import.file`             | Path of the import file                                                        |
| `app.import.expected-sha256`  | The SHA-256 the file's bytes must have                                         |
| `app.import.commit`           | `false` (default) = dry run; `true` = commit                                   |
| `app.import.confirm-target`   | `host:port/database`; must equal where `DB_URL` points, or the run is refused |

`application-import.yaml` turns Flyway off (the import never changes the schema), keeps `show-sql` off and silences the
Hibernate loggers that print SQL errors (which can repeat a whole row) or the JDBC URL (which can hold a password).

**Checks before any data is touched** (`ImportPreflight`, which Hibernate waits for, so they run before it connects):

1. **Target.** `DB_URL` is parsed into host, port (default 5432) and database (`JdbcTarget`); a user, password or
   `?query` such as `?sslmode=require` is ignored. That `host:port/database` must equal `confirm-target` exactly.
   Several hosts, or no database, are refused.
2. **File, in memory** (`ImportFileChecker`): the SHA-256 equals `expected-sha256` (otherwise both values are
   shown); format and version match; workouts, entries, sets, distinct names and the date range, recounted from the
   data, equal the file's `expected` block; `importKey`s and `clientId`s are unique; each `clientId` is
   `uuid5(uuid5(NAMESPACE_URL, "https://github.com/EC1819/Fitness-Tracker/import/training-log-2026"), importKey)`;
   every `source` is `IMPORT`; `programDayId` is `null`, every status is `DONE`, no change reason, no tags, no blank
   note; names and `replacesPlanned` fit 100 characters; and the app's own Bean Validation rules pass on the exact
   request each workout becomes. Unknown fields, repeated keys and numbers written as text are refused.
3. **Weight basis can be read back.** `weightBasis` is one of `TOTAL`, `PER_SIDE`, `PER_ARM`, `PER_DUMBBELL`,
   `BODYWEIGHT`, `NOT_ESTABLISHED`. `PER_SIDE` names contain `(per side)`, `PER_ARM` `(per arm)`, `PER_DUMBBELL`
   `(per hand)`, and no other basis has one of these markers; `BODYWEIGHT` sets are all 0 lb; a `NOT_ESTABLISHED`
   note contains "per side or total".
4. **Database, read only:** `current_database()` is the confirmed one, and `flyway_schema_history` has version 6
   applied successfully and no failed row. Otherwise: "database is not on V6, deploy the app first". (`ddl-auto:
   validate` checks tables and columns, not constraints, so the version comes from Flyway's history.)

**The import** (`HistoryImporter`): one transaction for the whole file. Each workout goes through `importWorkout`,
whose own `TransactionTemplate` joins the outer transaction (propagation `REQUIRED`), so nothing commits on its own.
A `clientId` that is already saved counts as **already imported** and is not inserted. Then, inside the same
transaction, the post-insert checks read back the file's `clientId`s: that many workouts, all `IMPORT`; the expected
entries and sets; no set without an exercise of its own workout and name; the date range; the heaviest set per
exercise name equals the file; each `replacesPlanned` is the saved `planned_exercise_name` with no planned slot. A dry
run then rolls back; a commit commits only if every workout and check passed. Any error rolls back everything.

**Field mapping**

| File                                                         | Stored as                                              |
|--------------------------------------------------------------|--------------------------------------------------------|
| `workoutDate`, `notes`, `clientId`                           | `workouts.workout_date`, `notes`, `client_id`          |
| `startedAt`, `finishedAt` (ISO with offset, may be `null`)   | `workouts.started_at`, `finished_at` (same instant)    |
| (always)                                                     | `workouts.source = 'IMPORT'`, `program_day_id = NULL`  |
| `position`, `exerciseName`, `status`, `note`                 | `workout_exercises.position`, `exercise_name`, `status`, `note` |
| `replacesPlanned`                                            | `workout_exercises.planned_exercise_name` (`planned_exercise_id = NULL`) |
| `changeReason` (`null`), `tags` (`[]`)                       | `change_reason = NULL`, `tags = '{}'`                  |
| `setNumber`, `weightLbs`, `reps`, `repsLeft`                 | `exercise_sets.set_number`, `weight_lbs`, `reps`, `reps_left`; `exercise_name` copied from the exercise |
| `weightBasis`, `originalLogText`, `sessionLabel`, `sourceRef`, `importKey` | Not stored. The file, kept by its SHA-256, is their record; the basis can be read back from the name, 0-lb sets or the note (check 3). |

**Report.** Printed at the end: target (`host:port/database`), file path, SHA-256 OK, schema check, mode; per
workout its date, `importKey`, exercise and set counts and `NEW` or `ALREADY IMPORTED`; totals; post-insert checks;
then `DRY RUN, ROLLED BACK`, `COMMITTED`, `FAILED, ROLLED BACK` or `REFUSED`. It never prints notes, log text or
exercise names; a database error is shown only by its SQLState.

#### How to run the import

From `backend/`, in Windows PowerShell 5.1. The connection comes from environment variables, and the password is typed
at a hidden prompt, never on the command line. The example host is made up.

```powershell
cd backend
$env:DB_URL = "jdbc:postgresql://ep-example-123456.us-east-2.aws.example.tech:5432/neondb?sslmode=require"
$env:DB_USERNAME = "neondb_owner"
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'DB password' -AsSecureString)).Password
```

`confirm-target` is `host:port/database` only. The `?sslmode=require` query string is ignored for it, so here it is
`ep-example-123456.us-east-2.aws.example.tech:5432/neondb`.

Dry run (the default; prints the report and rolls back):

```powershell
.\mvnw spring-boot:run "-Dspring-boot.run.main-class=com.manny.fitness.importer.HistoryImportApplication" "-Dspring-boot.run.arguments=--app.import.file=../import-data/history-import.json --app.import.expected-sha256=b2794e195cf0648fabf7542a805962e93d8f133d5de004d1c3493eda05643764 --app.import.confirm-target=ep-example-123456.us-east-2.aws.example.tech:5432/neondb"
```

Commit (the same, plus `--app.import.commit=true`):

```powershell
.\mvnw spring-boot:run "-Dspring-boot.run.main-class=com.manny.fitness.importer.HistoryImportApplication" "-Dspring-boot.run.arguments=--app.import.file=../import-data/history-import.json --app.import.expected-sha256=b2794e195cf0648fabf7542a805962e93d8f133d5de004d1c3493eda05643764 --app.import.confirm-target=ep-example-123456.us-east-2.aws.example.tech:5432/neondb --app.import.commit=true"
```

Afterwards, clear the password from the session:

```powershell
Remove-Item Env:DB_PASSWORD
```

Deploy the app to the target first, so Flyway has brought it to V6; the import never migrates. Running the commit again
is safe: every workout is reported as `ALREADY IMPORTED` and nothing is inserted.

## 5. Queries the app needs

Write the actual SQL for:

- Today's planned session and its exercises (a JOIN)
- This week: planned vs. done (LEFT JOIN — why LEFT?)
- Climbing pyramid: sends per grade (GROUP BY + CASE)

### Query 1: Today's Planned Session and Exercises

**Purpose:** Retrieve today's planned workout along with all its exercises, sets, rep ranges, RIR targets, and
recommended weights.

This query uses a `LEFT JOIN` so that a planned day with no exercises, such as a rest day, is still returned.

```sql
SELECT pd.*, pe.*
FROM program_days pd
         LEFT JOIN planned_exercises pe
                   ON pe.program_day_id = pd.id
WHERE pd.day_of_week = :dayOfWeek
ORDER BY pe.position;
```

The backend (Hibernate, `LEFT JOIN FETCH`) generates the real SQL. `:dayOfWeek` is worked out in Java from the `date`
parameter of `GET /api/program/today?date=...` (Monday = 1, Sunday = 7). The server's clock is never used, so "today"
is the app's local date.

### Query 2: This Week's Planned vs. Completed Workouts (built as query A in §5.1)

**Purpose:** Compare the workouts that were planned against the workouts that were actually completed during the week.

This query uses a `LEFT JOIN` because I want to retrieve every planned workout, even if I did not complete it.

If I used an `INNER JOIN`, workouts without a matching completed workout would disappear from the results. Using a
`LEFT JOIN` allows me to identify missed workouts.

```sql
SELECT pd.day_of_week,
       pd.name,
       w.workout_date,
       CASE
           WHEN w.id IS NULL THEN 'missed'
           ELSE 'done'
           END AS status
FROM program_days pd
         LEFT JOIN workouts w
                   ON w.program_day_id = pd.id
                       AND w.workout_date BETWEEN date_trunc('week', CURRENT_DATE)::date
                          AND date_trunc('week', CURRENT_DATE)::date + 6
WHERE pd.session_type = 'LIFT'
ORDER BY pd.day_of_week;
```

`date_trunc('week', CURRENT_DATE)` gives the Monday of the current week, so the range is always Monday through Sunday.
A day later in the week that has not happened yet also shows as `missed`.

**Note on `CURRENT_DATE`:** it is the date in the database session's time zone. The endpoints that accept a date
(`?date=...`, `{weekStart}`) should pass that value into the query in place of `CURRENT_DATE`.

### Query 3: Climbing Pyramid (Sends Per Grade) (built as `GET /api/climbs/pyramid`, §6.5)

**Purpose:** Count how many successful climbs I have completed at each climbing grade.

This query uses `GROUP BY` to group climbs by their grade and `CASE` to convert the numeric grade into a readable
climbing grade.

The `WHERE` clause filters out climbs that were attempted but not successfully completed.

```sql
SELECT CASE
           WHEN grade = -1 THEN 'VB'
           ELSE 'V' || grade
           END  AS climbing_grade,
       COUNT(*) AS total_sends
FROM climbs
WHERE sent = TRUE
GROUP BY grade
ORDER BY grade;
```

It runs in `ClimbReportService` with `JdbcClient`, like §5.1, and is the same SQL with the trailing `;` left off. It covers
all history (no date range). Only grades with at least one send get a row, so a grade with no sends is missing, not
shown as 0. It orders by the number, not by the label: as text `V10` would sort before `V2`.

### 5.1 Weekly check-in report: queries A–D (built)

These four queries, and the "other workouts" query at the end of this section, build
`GET /api/check-ins/weekly` (§6.3). They run in `WeeklySummaryService` with Spring's
`JdbcClient`. Every date is a named parameter (`:weekStart`, `:weekEnd`), never text added to the SQL. `:weekEnd` is
`:weekStart + 6 days`, so `BETWEEN :weekStart AND :weekEnd` covers exactly seven days (Monday to Sunday, both ends
included).

**Why `JdbcClient` and records, not JPA entities.** Entities are for things we create and edit (a program day, a
proposal). This report creates and edits nothing: it summarizes rows from several tables into numbers. Writing it as SQL
shows exactly what the database does, and a record is enough to hold the result. No entity or repository was added.

#### A. Lifts (Query 2 for any week)

```sql
SELECT pd.day_of_week,
       pd.name,
       CAST(:weekStart AS date) + (pd.day_of_week - 1) AS planned_date,
       w.workout_date,
       CASE WHEN w.id IS NULL THEN 'missed' ELSE 'done' END AS status
FROM program_days pd
         LEFT JOIN workouts w
                   ON w.program_day_id = pd.id
                       AND w.workout_date BETWEEN :weekStart AND :weekEnd
                       AND w.source = 'APP'
                       AND w.workout_date >= :planStart
WHERE pd.session_type = 'LIFT'
  AND CAST(:weekStart AS date) + (pd.day_of_week - 1) >= :planStart
ORDER BY pd.day_of_week, w.workout_date;
```

- Query 2 with `:weekStart` in place of `CURRENT_DATE`. `planned_date` is new: the Monday plus `day_of_week - 1` puts
  each weekday on the calendar.
- The date range is in the `ON` clause, not in `WHERE`. In `WHERE` it would remove the missed days (their
  `workout_date` is `NULL`) and turn the `LEFT JOIN` into an `INNER JOIN`. In `ON`, a workout from another week just
  fails to match, so the day shows as `missed`.
- A day is `done` if a workout in that week is linked to it (`workouts.program_day_id`), whatever date it was done on.
  A day later in the week that has not happened yet is also `missed`.
- If two workouts in the same week are linked to the same day, that day appears twice.
- **Plan start date (V6).** `:planStart` is `app.plan-start-date`. A lift day whose `planned_date` is before it is
  history: the `WHERE` leaves it out, so it is never `missed`. Only current-training workouts (`source = 'APP'`, dated on
  or after the start) can make a day `done`; they sit in the `ON` clause for the same reason as the date range. An
  `IMPORT` workout, or an app workout dated before the start, never makes a day done. A week entirely before the start
  has no lifts.

#### B. Sets

```sql
WITH planned AS (
    SELECT COALESCE(SUM(pe.sets), 0) AS planned_sets
    FROM program_days pd
             JOIN planned_exercises pe ON pe.program_day_id = pd.id
    WHERE pd.session_type = 'LIFT'
      AND CAST(:weekStart AS date) + (pd.day_of_week - 1) >= :planStart
),
     done AS (
         SELECT COUNT(*) AS done_sets
         FROM workouts w
                  JOIN exercise_sets es ON es.workout_id = w.id
         WHERE w.workout_date BETWEEN :weekStart AND :weekEnd
           AND w.source = 'APP'
           AND w.workout_date >= :planStart
     )
SELECT planned.planned_sets, done.done_sets
FROM planned,
     done;
```

- A **CTE** (`WITH name AS (...)`) is a named sub-query. Here each one returns a single row with a single number, and
  the last `SELECT` puts the two side by side.
- `planned` adds up `sets` over all `LIFT` days. `done` counts the rows of `exercise_sets` (one row is one set) in
  workouts dated in the week.
- `COALESCE(x, 0)` returns its first argument that is not `NULL`. `SUM` over zero rows is `NULL`, not 0, so without it
  an empty plan would give a null instead of 0. `COUNT(*)` never returns `NULL`.
- **Assumptions.** `program_days` is one weekly template with no week column, so `plannedSets` is the *current* plan's
  weekly total, even when asking about a past week. If the plan changed since then, an old week is compared with
  today's plan. `doneSets` counts every set in that week's current-training workouts, including workouts not linked
  to a program day and exercises that are not in the plan.
- **Plan start date (V6).** `plannedSets` only adds the lift days of this week that fall on or after the plan start
  date: 0 for a week entirely before it, part of the week when it starts mid-week. `doneSets` only counts workouts with
  `source = 'APP'` dated on or after the start.

#### C. Climbing

```sql
SELECT COUNT(DISTINCT cs.id)                                AS sessions,
       COUNT(c.id)                                          AS climbs,
       COUNT(c.id) FILTER (WHERE c.sent)                    AS sends,
       COUNT(c.id) FILTER (WHERE c.sent AND c.attempts = 1) AS flashes,
       MAX(c.grade) FILTER (WHERE c.sent)                   AS hardest_send
FROM climb_sessions cs
         LEFT JOIN climbs c ON c.climb_session_id = cs.id
WHERE cs.session_date BETWEEN :weekStart AND :weekEnd;
```

- There is no `GROUP BY`, so the whole week is one group and the query **always returns exactly one row**. An empty
  week gives `0, 0, 0, 0, NULL` instead of no row.
- The join repeats a session once for each of its climbs. `COUNT(DISTINCT cs.id)` counts each session once. A plain
  `COUNT(cs.id)` would count a session with 3 climbs three times.
- `COUNT(c.id)` skips `NULL`s. A session with no climbs has no matching `c` row (`LEFT JOIN`), so it counts as a session
  and adds 0 climbs. `COUNT(*)` would count it as one climb.
- `FILTER (WHERE condition)` makes one aggregate look only at the rows that match, so one query can compute several
  different counts. `MAX(c.grade) FILTER (WHERE c.sent)` is the highest grade among sent climbs only, and `NULL` when
  there are none. The grade is a number (VB = -1, V0 = 0), so a sent VB gives `-1`, which is not `NULL`.
- A **flash** is a climb with `sent` and `attempts = 1`.

#### D. Weekly check-in with weight change

```sql
WITH with_previous AS (
    SELECT week_start,
           average_weight_lbs,
           waist_inches,
           notes,
           LAG(average_weight_lbs) OVER (ORDER BY week_start) AS previous_weight,
           LAG(week_start) OVER (ORDER BY week_start)         AS previous_week_start
    FROM weekly_checkins
)
SELECT week_start,
       average_weight_lbs,
       waist_inches,
       notes,
       CASE
           WHEN previous_week_start = week_start - 7 THEN average_weight_lbs - previous_weight
           END AS weight_change
FROM with_previous
WHERE week_start = :weekStart;
```

- `LAG(column) OVER (ORDER BY week_start)` is a **window function**: for each row it returns the value from the
  previous row in that order, without collapsing rows the way `GROUP BY` does. The first row has no previous row, so
  it gets `NULL`.
- **Why `LAG` runs in the CTE.** `WHERE` runs *before* window functions. If `WHERE week_start = :weekStart` were in the
  same query as `LAG`, only one row would be left and `LAG` would have nothing before it, so `weight_change` would
  always be `NULL`. The CTE computes `LAG` over every check-in first, and the outer query then keeps the requested
  week.
- `LAG(week_start)` is an addition to the plain `LAG` on the weight. It returns the date of the previous check-in, so
  `weight_change` is only filled in when that check-in is exactly 7 days earlier. If a week was skipped, the result is
  `NULL` and not a change over several weeks.
- `weight_change` is also `NULL` when either week has no weight (`NULL` minus anything is `NULL`), and when there is no
  previous check-in. If there is no check-in for the requested week, the query returns no row and the response has
  `"checkIn": null`.

#### Other workouts of the week (`otherWorkouts`)

```sql
SELECT w.id,
       w.workout_date,
       w.source,
       COUNT(DISTINCT es.exercise_name) AS exercise_count,
       COUNT(es.id)                     AS set_count,
       (w.source = 'APP' AND w.workout_date >= :planStart) AS counts_toward_sets
FROM workouts w
         LEFT JOIN exercise_sets es ON es.workout_id = w.id
WHERE w.workout_date BETWEEN :weekStart AND :weekEnd
  AND (w.program_day_id IS NULL OR NOT (w.source = 'APP' AND w.workout_date >= :planStart))
GROUP BY w.id
ORDER BY w.workout_date, w.id;
```

- The week's workouts that make no plan day done: every workout without a plan day, plus linked ones that aren't
  current training (`IMPORT`, or before the start date). Both rule copies in this SQL are `CurrentTraining.SQL`.
- `counts_toward_sets` is the rule itself. It is `true` for a current-training workout without a plan day (an extra
  session after the start): its sets are already in `doneSets` (query B). It is `false` for imports and pre-start
  workouts, which count nowhere. So `doneSets` = sets of linked current workouts + `setCount` of the rows with
  `countsTowardSets` true.
- The list is only shown. It never changes `lifts`, `plannedSets` or `doneSets`.
- `LEFT JOIN` keeps a workout with no sets (0 exercises, 0 sets). `exercise_count` is the number of different exercise
  names that have sets. `GROUP BY w.id` is enough to select `w`'s other columns, because `id` is the primary key.
- No notes are selected on purpose.

### 5.2 Climbing progress and best sets: queries E and F (built)

These two queries build `GET /api/exercises/best-sets` and `GET /api/climbs/progress` (§6.5). Together with Query 3
they are the three climbing and strength reports. They run with `JdbcClient` and records, in `ExerciseReportService`
and `ClimbReportService`, for the same reason as §5.1: they only read, and a result row is not a table row. Query F
takes no parameter and covers all history. Query E takes the history scope (§6.6).

#### E. Best set per exercise

```sql
WITH ranked AS (
    SELECT es.exercise_name, es.weight_lbs, es.reps, w.workout_date, w.source,
           ROW_NUMBER() OVER (PARTITION BY es.exercise_name
                              ORDER BY es.weight_lbs DESC, es.reps DESC, w.workout_date DESC, es.id DESC) AS rn
    FROM exercise_sets es
    JOIN workouts w ON w.id = es.workout_id
    WHERE (:allTime OR (w.source = 'APP' AND w.workout_date >= :planStart))
)
SELECT exercise_name, weight_lbs, reps, workout_date, source FROM ranked WHERE rn = 1 ORDER BY exercise_name;
```

- **Scope.** The `WHERE` is `CurrentTraining.SQL_IN_SCOPE`. With `?scope=all-time` (or no scope) `:allTime` is true and
  every set counts, as before. With `?scope=current` it is false, so only sets of current-training workouts are ranked.
  The filter sits *inside* the CTE, before the ranking: the answer is the best current set, not the all-time best
  thrown away because it was imported. `source` is the source of the workout the best set came from.

- The best set is the **heaviest** one. A weight tie goes to more reps, then to the later workout date. This is
  "heaviest set ever", not an estimated one-rep max.
- `PARTITION BY es.exercise_name` restarts the numbering for each exercise, so every exercise gets its own 1, 2, 3... The
  `ORDER BY` inside `OVER (...)` decides who gets number 1. `DESC` puts the largest value first.
- **`ROW_NUMBER` vs `RANK`.** Both number the rows of a partition in the order given. `ROW_NUMBER` always gives different
  numbers (1, 2, 3...), even when rows tie. `RANK` gives tied rows the *same* number and then skips (1, 1, 3). With a
  full tie (same weight, reps and date) `RANK` gives two sets the rank 1, `WHERE rn = 1` keeps both, and the exercise
  appears twice in the report. `ROW_NUMBER` gives only one of them the 1, so the report always has one row per exercise.
  (`RANK` would be the right choice if you wanted to show every tied set.) A test
  (`ExerciseReportServiceTest`) shows both results on the same tied data.
  In *this* query the two happen to give the same output, because the last tie-breaker (`es.id`, below) is unique and
  so nothing ever ties. `ROW_NUMBER` is still the right function: it says what is meant (exactly one row per exercise)
  and keeps that promise even if someone later removes the tie-breaker.
- **Why `rn = 1` is filtered outside the CTE.** SQL runs `WHERE` *before* window functions, so while `WHERE` runs there is
  no row number yet. `WHERE ROW_NUMBER() OVER (...) = 1`, or `WHERE rn = 1` in the same `SELECT`, is an error. The CTE
  computes the numbers first, and the outer query filters on them. This is the same reason `LAG` runs inside a CTE in
  query D.
- **Why `es.id` is the last tie-breaker.** If two rows tie on everything in the `ORDER BY`, the database may give the
  1 to either of them, and a different one on another run or after the table changes. `es.id` is the primary key, so no
  two sets tie completely. The numbering is then the same every time, and the latest-logged set wins a full tie. Today
  the displayed columns are identical in a full tie, so the choice is not visible. It keeps the result stable if a
  column such as the set id or a note is ever added to the output.
- `weight_lbs` is `NOT NULL`, which matters: PostgreSQL puts `NULL` first in a `DESC` order, so a nullable weight would
  win. A weight of 0 is allowed (bodyweight), so for such an exercise the best set is the one with the most reps.
- Exercises are matched by `exercise_name` exactly, as in §4.9: `Squat` and `squat` are two exercises. Every set counts,
  including sets of workouts that are not linked to a program day.

#### F. Climbing progress

```sql
WITH per_session AS (
    SELECT cs.id, cs.session_date, MAX(c.grade) FILTER (WHERE c.sent) AS hardest_send
    FROM climb_sessions cs
    LEFT JOIN climbs c ON c.climb_session_id = cs.id
    GROUP BY cs.id, cs.session_date
)
SELECT session_date, hardest_send,
       MAX(hardest_send) OVER (ORDER BY session_date, id) AS best_so_far
FROM per_session ORDER BY session_date, id;
```

- One row per **session** (not per day), oldest first. `per_session` collapses each session to one number:
  `MAX(c.grade) FILTER (WHERE c.sent)` is the hardest *sent* grade, as in query C. It is `NULL` when nothing was sent.
  A sent VB is `-1`, which is not `NULL`.
- `LEFT JOIN` keeps a session with no climbs. It shows up with `hardest_send = NULL`. An inner join would drop it.
- **A running max.** `MAX(hardest_send) OVER (ORDER BY session_date, id)` has no `PARTITION BY` and no `GROUP BY`, so rows
  are kept and each row gets the largest `hardest_send` from the first session up to and including itself. With an
  `ORDER BY` and no frame given, the window is "from the first row to the current row". For hardest sends 3, 5, 2, 6 the
  running max is 3, 5, 5, 6. It never goes down, so an easy day does not lower the best so far. `MAX` ignores `NULL`s,
  so `best_so_far` is `NULL` until the first send ever and never `NULL` again after it.
- **Why `id` is the last tie-breaker.** Two sessions on one date tie on `session_date`. The window treats tied rows as
  *peers* and gives them the same value, so both rows would show the higher of the two, and the second session would
  look as if it had already seen the first. Adding `id` gives each row its own place in the order: the session logged
  first comes first, and the running max steps one session at a time. The final `ORDER BY session_date, id` makes the
  output order match and keeps it the same on every run.
- **The CTE is for readability, not required.** PostgreSQL allows a window function around an aggregate in a grouped
  query, because window functions run *after* `GROUP BY`. The same rows come from one query:

  ```sql
  SELECT cs.session_date,
         MAX(c.grade) FILTER (WHERE c.sent) AS hardest_send,
         MAX(MAX(c.grade) FILTER (WHERE c.sent)) OVER (ORDER BY cs.session_date, cs.id) AS best_so_far
  FROM climb_sessions cs
           LEFT JOIN climbs c ON c.climb_session_id = cs.id
  GROUP BY cs.id, cs.session_date
  ORDER BY cs.session_date, cs.id;
  ```

  The inner `MAX` is the aggregate of each session's group. The outer `MAX ... OVER` is the window function over those
  group results. It is harder to read, so the CTE stays. A test (`ClimbReportServiceTest`) runs this form and checks it
  gives the same rows.

## 6. Endpoints and connector tools

Method + URL for each feature; which tools Claude gets.

| Method         | URL                              | What it does                                              | Status        |
|----------------|----------------------------------|-----------------------------------------------------------|---------------|
| `POST`         | `/api/auth/login`                | Log in                                                    | Built         |
| `GET`          | `/api/program`                   | Retrieve the entire week's plan                           | Built         |
| `GET`          | `/api/program/today?date=...`    | Retrieve that date's session and exercises, and `done`    | Built         |
| `PUT`          | `/api/program/days/{dayOfWeek}`  | Create or replace one day's plan (records a change)       | Built         |
| `GET`          | `/api/program/changes`           | Retrieve change history, newest first                     | Built         |
| `POST`         | `/api/program/proposals`         | Propose a plan for one day                                | Built         |
| `GET`          | `/api/program/proposals?status=` | List proposals by status, newest first                    | Built         |
| `POST`         | `/api/program/proposals/{id}/approve` | Apply a proposal                                     | Built         |
| `POST`         | `/api/program/proposals/{id}/reject`  | Turn a proposal down                                 | Built         |
| `POST`         | `/api/climb-sessions`            | Log a session with its climbs (§6.5)                      | Built         |
| `GET`          | `/api/climb-sessions?from=&to=`  | List sessions with their climbs in a date range, newest first | Built     |
| `DELETE`       | `/api/climb-sessions/{id}`       | Delete a session (its climbs go with it)                  | Built         |
| `GET`          | `/api/climbs/pyramid`            | Retrieve sends per grade (Query 3)                        | Built         |
| `GET`          | `/api/climbs/progress`           | Hardest send per session and best so far (query F, §5.2)  | Built         |
| `GET`          | `/api/exercises/best-sets?scope=` | Best set of each exercise (query E, §5.2; scope §6.6)    | Built         |
| `GET`          | `/api/exercises/last-notes?scope=` | Newest note and tags per exercise (scope §6.6)          | Built         |
| `GET`          | `/api/workouts?scope=`           | Workouts, newest first (scope §6.6)                       | Built         |
| `GET`          | `/api/check-ins/weekly?weekStart=` | Weekly report: lifts, sets, climbing, check-in (§5.1, §6.3) | Built       |
| `PUT`          | `/api/check-ins/{weekStart}`     | Save average weight, waist, and notes (§6.4)              | Built         |

There is no logout endpoint: the frontend logs out by deleting its token.

### 6.1 Program API

Every program endpoint needs `Authorization: Bearer <token>`.

**`PUT /api/program/days/{dayOfWeek}`** (1 = Monday, 7 = Sunday). The body is the whole day:

```json
{
  "sessionType": "LIFT",
  "name": "Lift 1: legs + push",
  "location": "Marino",
  "startTime": "17:15",
  "exercises": [
    {
      "position": 1,
      "exerciseName": "Hack squat",
      "sets": 3,
      "repMin": 6,
      "repMax": 10,
      "rirMin": 1,
      "rirMax": 2,
      "startWeightLbs": null
    }
  ]
}
```

| Field            | Rule                                                        |
|------------------|-------------------------------------------------------------|
| `sessionType`    | Required: `LIFT`, `CLIMB` or `REST`                         |
| `name`           | Required, not blank, at most 100 characters                 |
| `location`       | Optional, at most 100 characters                            |
| `startTime`      | Optional, `HH:mm`                                           |
| `exercises`      | Required list, may be empty                                 |
| `position`       | Required, above 0, different for each exercise in the day   |
| `exerciseName`   | Required, not blank, at most 100 characters                 |
| `sets`, `repMin` | Required, above 0                                           |
| `repMax`         | Required, at least `repMin`                                 |
| `rirMin`         | Required, 0 or more                                         |
| `rirMax`         | Required, at least `rirMin`                                 |
| `startWeightLbs` | Optional, 0 to 9999.99, at most 2 decimals                  |

It returns **201** when the weekday had no plan and **200** when it replaced one. The day keeps its `id`, so workouts
linked to it stay linked. The exercises are replaced, so they get new ids.

**Day response** (returned by `PUT`, `today`, and as a list by `GET /api/program`): `id`, `dayOfWeek`, `sessionType`,
`name`, `location`, `startTime` (`HH:mm:ss`), and `exercises` sorted by `position`. Each exercise has `id` plus the
request's exercise fields. `GET /api/program` sorts days by `dayOfWeek` and returns `[]` when nothing is planned.

**`GET /api/program/today?date=`** returns the day response with the same fields, names and meaning, plus **`done`**
(`ProgramTodayResponse`): `null` on a rest day; on a lift day `true` only when a current-training workout (§4.7) dated
`date` is linked to the day, so an `IMPORT` workout or an app workout before the start date never makes it done; on a
climbing day `true` when a climbing session was logged that date. It is the same check as `get_today`'s `done`
(`TrainingHistoryService.isDone`). The Today screen reads only the old fields, so the new one changes nothing there.

**Change response** (`GET /api/program/changes`, newest first): `id`, `programDayId`, `dayOfWeek`, `status`,
`proposedBy`, `previousPlan`, `newPlan`, `changeReason`, `createdAt`, `decidedAt`. `programDayId` is `null` if the
day was later deleted or does not exist yet. The two timestamps are UTC. The list includes proposals of every status.

**Snapshot structure:** `previousPlan` and `newPlan` have the fields of the `PUT` body above, with no ids and no
`dayOfWeek`, and `startTime` written as `HH:mm:ss`. `JSONB` does not keep the order of keys. `newPlan` lists the
exercises in the order they were sent.

**Errors:**

| Status | When                                                        | Body                                          |
|--------|-------------------------------------------------------------|-----------------------------------------------|
| 400    | A field breaks a rule above                                 | `{"<field>": "<message>"}`                    |
| 400    | Bad JSON, unknown `sessionType`, missing or bad `date`      | Spring's `timestamp`, `status`, `error`, `path` |
| 400    | `dayOfWeek` outside 1–7 with an otherwise valid body        | Empty                                         |
| 401    | No token                                                    | `{"error": "Unauthorized"}`                   |
| 401    | Invalid or expired token                                    | Empty, with a `WWW-Authenticate` header       |
| 404    | `today`: nothing planned for that weekday                   | Empty                                         |

Errors for rules that compare fields are named `exercises[0].repRangeValid`, `exercises[0].rirRangeValid` and
`positionsUnique`. A rejected request changes nothing.

**Transaction:** one `PUT` is one database transaction. It loads the day, takes the `previousPlan` snapshot, updates
the day, replaces the exercises and inserts the `plan_changes` row. If any step or the commit fails, none of it is
saved.

**Known gaps:** unknown fields are ignored, so a misspelled optional field is saved as empty. A decimal in a whole-number
field is cut off (`2.5` sets is saved as `2`), and a number for `sessionType` is read by its position (`0` is `LIFT`).

### 6.2 Proposal API

**`POST /api/program/proposals`** returns **201** with a change response. The program is not changed.

```json
{
  "dayOfWeek": 4,
  "proposedBy": "CLAUDE",
  "reason": "Hit 12 reps on both lifts",
  "plan": { "sessionType": "REST", "name": "Deload", "exercises": [] }
}
```

`dayOfWeek` (1–7), `proposedBy` (`ME` or `CLAUDE`) and `plan` are required; `reason` is optional. `plan` follows the
`PUT` rules in §6.1, and its error names start with `plan.`, for example `plan.exercises[0].repRangeValid`.

**`GET /api/program/proposals?status=PROPOSED`** lists change responses, newest first. `status` defaults to `PROPOSED`.
`APPROVED` also includes my own `PUT` edits, because they are approved changes.

**`POST /api/program/proposals/{id}/approve`** returns **200** with the day response. **`.../reject`** returns **200**
with the change response.

| Status | When                                                                       |
|--------|----------------------------------------------------------------------------|
| 404    | No proposal with that id (empty body)                                      |
| 409    | Already approved or rejected                                               |
| 409    | Approve only: the day is no longer what `previous_plan` says               |
| 409    | Another request changed the same rows at the same instant                  |

A 409 body is `{"error": "<message>"}`.

**Stale check:** `previous_plan` and the current day are both read into objects and compared. Key order, spacing and
number format (`70` and `70.00`) do not matter. A `null` `previous_plan` means the day must still not exist.

**Approval transaction:** `approve` is one database transaction. It loads the proposal, runs the checks above, marks
the proposal `APPROVED` with `decided_at` and sends that update, then writes the plan with the same code `PUT` uses.
`PUT` adds a history row of its own, but approval does not: the proposal row is the record, updated in place. If any step
or the commit fails, the day, its exercises and the proposal all go back to how they were. `reject` is also one
transaction. It changes only the proposal row.

**Optimistic concurrency:** nothing is locked while a proposal waits. Two checks catch a clash instead. The stale check
above catches a day that changed after the proposal was made. The `version` column catches two requests deciding the
same proposal at the same instant: the second one fails and gets 409. A request that tries to decide a proposal that is
no longer `PROPOSED` also gets 409.

**JSONB snapshots:** `previous_plan` and `new_plan` are stored as JSON objects, not as text. PostgreSQL does not keep the
order of keys or the number format (a saved `70.00` may read back as `70.0`), which is why the stale check compares
parsed plans and not JSON text. `previous_plan` is SQL `NULL`, not JSON `null`, when the day did not exist.
The two snapshots are written once and never updated (`updatable = false`), so only `status`, `decided_at`,
the day link and `version` ever change on a row.

**Known gaps:** `@Version` protects one proposal. Two *different* changes to the same weekday sent at the same instant are
not fully protected. The second one is rolled back, but if both create a day that does not exist yet it can come back
as a 500 instead of a 409 (not tested). I accept this for a single user.

### 6.3 Weekly Check-In Report API

**`GET /api/check-ins/weekly?weekStart=2026-03-02`** needs `Authorization: Bearer <token>`. It only reads data. The
queries are A–D in §5.1.

`weekStart` is required, a date as `YYYY-MM-DD`, and must be a Monday. The week runs from `weekStart` to
`weekStart + 6 days`.

```json
{
  "weekStart": "2026-03-02",
  "weekEnd": "2026-03-08",
  "lifts": [
    {"dayOfWeek": 1, "name": "Lift 1: legs + push", "plannedDate": "2026-03-02", "workoutDate": "2026-03-02", "status": "done"},
    {"dayOfWeek": 3, "name": "Lift 2: pull", "plannedDate": "2026-03-04", "workoutDate": null, "status": "missed"}
  ],
  "sets": {"plannedSets": 10, "doneSets": 7},
  "climbing": {"sessions": 2, "climbs": 9, "sends": 6, "flashes": 2, "hardestSend": 4},
  "checkIn": {
    "weekStart": "2026-03-02",
    "averageWeightLbs": 179.25,
    "waistInches": 32.00,
    "notes": "Felt strong",
    "weightChange": -1.25
  },
  "planStartDate": "2026-01-05",
  "otherWorkouts": [
    {"id": 41, "date": "2026-03-03", "source": "APP", "exerciseCount": 2, "setCount": 6, "countsTowardSets": true},
    {"id": 38, "date": "2026-03-05", "source": "IMPORT", "exerciseCount": 3, "setCount": 9, "countsTowardSets": false}
  ]
}
```

- `lifts` is empty when there are no planned `LIFT` days, or when the whole week is before `planStartDate`. Lift days
  before `planStartDate` are never listed. `status` is `done` or `missed`.
- `planStartDate` is `app.plan-start-date` (`PLAN_START_DATE`, default `2027-01-11`). Lifts and sets only count from
  that day on, and only workouts saved in the app (`source` `APP`) count; climbing and the check-in don't use it.
- `otherWorkouts` (§5.1, "Other workouts of the week"): the week's workouts that make no plan day done, oldest
  first, with no notes.
  `countsTowardSets` is `true` for current training (its sets are in `doneSets`), `false` for imports and pre-start
  workouts. `[]` when every workout of the week made a day done. It never changes `lifts` or `sets`.
- `climbing` is always present. An empty week gives zeros and `"hardestSend": null`. `hardestSend` is a grade number
  (VB = -1, V0 = 0), not a label.
- `checkIn` is `null` when there is no check-in for that week (the response is still 200, because the other sections
  are valid). Inside it, `averageWeightLbs`, `waistInches` and `notes` are `null` when left out. `weightChange` is this
  week's average minus the previous week's, and is `null` when there is no check-in exactly one week earlier or a
  weight is missing.

| Status | When                                            | Body                                            |
|--------|-------------------------------------------------|-------------------------------------------------|
| 400    | `weekStart` is missing or not a valid date      | Spring's `timestamp`, `status`, `error`, `path` |
| 400    | `weekStart` is a valid date but not a Monday    | Spring's `timestamp`, `status`, `error`, `path` |
| 401    | No or invalid token                             | As in §6.1                                      |

**Assumptions:** see the end of query B for how planned and done sets are counted, and the end of query A for how a day
counts as done.

### 6.4 Save Weekly Check-In API

**`PUT /api/check-ins/2026-03-02`** needs `Authorization: Bearer <token>`. It saves that week's check-in into
`weekly_checkins` (§4.5). `weekStart` in the URL must be a Monday, checked by the same code as the report in §6.3.

```json
{"averageWeightLbs": 179.25, "waistInches": 32.00, "notes": "Felt strong"}
```

All three fields are optional, so `{}` is accepted and saves an empty check-in. `averageWeightLbs` and `waistInches`,
when sent, must be greater than 0 and fit the column `NUMERIC(5,2)`: at most 3 digits before the decimal point and 2
after (so `1000` and `179.256` are 400, not a database error).

**Upsert:** one check-in per week (`week_start` is unique). If the week has no check-in, one is created and the answer is
**201**. If it has one, that row is updated and the answer is **200**. `PUT` replaces the whole check-in, so a field that
is left out is saved as `null`, and an old value is cleared (use `GET` first if you only want to change one field).

**Timestamps:** `created_at` is set once and never changes (the column is `updatable = false` in the entity).
`updated_at` is set to the current time in Java on every update, because the database does not do it. Both are cut to
microseconds so the response matches what the database stores.

The response is the saved check-in. It has no `weightChange`: that is worked out by the report (`GET /api/check-ins/weekly`).

```json
{
  "weekStart": "2026-03-02",
  "averageWeightLbs": 179.25,
  "waistInches": 32.00,
  "notes": "Felt strong",
  "createdAt": "2026-03-08T19:04:11.482913Z",
  "updatedAt": "2026-03-08T19:04:11.482913Z"
}
```

| Status | When                                                              | Body                                                      |
|--------|-------------------------------------------------------------------|-----------------------------------------------------------|
| 201    | New check-in saved                                                | The check-in                                              |
| 200    | Existing check-in updated                                         | The check-in                                              |
| 400    | `weekStart` is not a valid date, or not a Monday                  | Spring's `timestamp`, `status`, `error`, `path`           |
| 400    | Body missing, or not valid JSON                                   | Spring's `timestamp`, `status`, `error`, `path`           |
| 400    | Weight or waist is 0 or negative, or has too many digits          | `{"averageWeightLbs": "must be greater than 0"}` (field name as key) |
| 401    | No or invalid token                                               | As in §6.1                                                |

**Known gaps:** if two requests create the *same new week* at the same instant, the second one hits the unique
constraint and comes back as a 500, not a 409 (not tested). I accept this for a single user. A misspelled field name is
ignored, so it is saved as `null`.

### 6.5 Climbing API

Every climbing endpoint needs `Authorization: Bearer <token>`. Sessions and climbs are JPA entities (`ClimbSession`
owns a list of `Climb`, with `cascade = ALL` and `orphanRemoval = true`) because I create and delete them. The three
reports use `JdbcClient` (§5.2, Query 3).

**`POST /api/climb-sessions`** logs a session with all its climbs in one request and returns **201** with the saved
session, including the ids the database made. The date always comes from the client. The server's clock is never used,
so a missing `sessionDate` is a 400.

```json
{
  "sessionDate": "2026-03-04",
  "gym": "BROOKLINE",
  "durationMinutes": 90,
  "notes": "Felt strong",
  "climbs": [
    {"grade": 2, "attempts": 1, "sent": true},
    {"grade": -1, "attempts": 3, "sent": false}
  ]
}
```

| Field             | Rule                                                                              |
|-------------------|-----------------------------------------------------------------------------------|
| `sessionDate`     | Required, `YYYY-MM-DD`                                                            |
| `gym`             | Required: `BROOKLINE` or `SOUTH_BOSTON`                                           |
| `durationMinutes` | Optional, above 0 when sent                                                       |
| `notes`           | Optional                                                                          |
| `climbs`          | Optional list. `[]` or left out means a session with zero climbs, which is allowed |
| `grade`           | Required, -1 to 17 (VB = -1, V0 = 0)                                              |
| `attempts`        | Required, at least 1                                                              |
| `sent`            | Optional, `false` when left out                                                   |

The response has `id`, `sessionDate`, `gym`, `durationMinutes`, `notes` and `climbs`. Each climb has `id`, `grade`,
`attempts` and `sent`. Climbs come back in the order they were logged. The session and its climbs are saved in one
transaction: if any climb cannot be saved, none of it is.

**`GET /api/climb-sessions?from=2026-03-01&to=2026-03-31`** returns the sessions with `from <= sessionDate <= to` (both
days included), **newest first**. Sessions on the same date come newest-logged first (higher `id`). Each one has its
climbs, and a session with none has `"climbs": []`. An empty range is `[]` with 200. `from` and `to` are both required.
`from` after `to` is a 400. `from` equal to `to` is a single day.

All the sessions and their climbs are read with **one query** (`LEFT JOIN FETCH`), so the cost does not grow with the
number of sessions. Without it, Hibernate would run one extra query per session to load its climbs: the **N+1 problem**
(1 query for the sessions, then N more, one per session). It is a `LEFT` join so a session with no climbs is still
listed. `ClimbSessionServiceTest` counts the SQL statements to prove it.

**`DELETE /api/climb-sessions/{id}`** returns **204** with no body, or **404** if there is no such session. It runs one
`DELETE` statement, and the database removes the climbs through `ON DELETE CASCADE` on `climbs.climb_session_id`
(§4.4). The repository uses its own delete query: `deleteById` would load the session and, because of
`cascade = ALL`, delete every climb one by one from Java, and the database cascade would never be used.

**Reports** (all return 200 with a list, `[]` when there is no data):

`GET /api/climbs/pyramid` (Query 3), sends per grade, lowest grade first. `climbingGrade` is a label:

```json
[{"climbingGrade": "VB", "totalSends": 3}, {"climbingGrade": "V2", "totalSends": 11}, {"climbingGrade": "V10", "totalSends": 1}]
```

`GET /api/climbs/progress` (query F), one row per session, oldest first. `hardestSend` and `bestSoFar` are grade
numbers (VB = -1, V0 = 0), not labels. `hardestSend` is `null` for a session with nothing sent, and `bestSoFar` is
`null` until the first send:

```json
[
  {"sessionDate": "2026-03-01", "hardestSend": null, "bestSoFar": null},
  {"sessionDate": "2026-03-04", "hardestSend": 3, "bestSoFar": 3},
  {"sessionDate": "2026-03-08", "hardestSend": 2, "bestSoFar": 3}
]
```

`GET /api/exercises/best-sets?scope=` (query E), the best set of every exercise logged in the scope (§6.6), ordered by
exercise name. `source` is where the workout of that set came from:

```json
[{"exerciseName": "Squat", "weightLbs": 225.00, "reps": 5, "workoutDate": "2026-03-02", "source": "APP"}]
```

**Errors:**

| Status | When                                                                  | Body                                              |
|--------|-----------------------------------------------------------------------|---------------------------------------------------|
| 400    | A body field breaks a rule above                                      | `{"<field>": "<message>"}`, for example `{"climbs[1].grade": "must be less than or equal to 17"}` |
| 400    | Bad JSON, unknown `gym`, or a bad date in the body                    | Spring's `timestamp`, `status`, `error`, `path`   |
| 400    | `from` or `to` missing or not a date, `from` after `to`, or `id` is not a number | Spring's `timestamp`, `status`, `error`, `path` |
| 401    | No or invalid token                                                   | As in §6.1                                        |
| 404    | `DELETE`: no session with that id                                     | Empty                                             |

A rejected request saves nothing.

**Known gaps:** there is no edit endpoint. To fix a session, delete it and log it again. Nothing stops two sessions on
the same date and gym, and a future date is accepted. Unknown fields are ignored (a misspelled `sent` is saved as
`false`), and a decimal in a whole-number field is cut off (`grade` `2.5` is saved as `2`), as in §6.1.

### 6.6 History scope: current training or all-time (built)

Three history endpoints take **`?scope=current|all-time`**:

| Endpoint                         | `current`                                          | `all-time` (or no `scope`)                 |
|----------------------------------|----------------------------------------------------|--------------------------------------------|
| `GET /api/exercises/best-sets`   | Best set per exercise of current training only     | Every workout, `APP` and `IMPORT`, any date |
| `GET /api/exercises/last-notes`  | Newest note/tags per exercise of current training  | Every workout                              |
| `GET /api/workouts`              | Current-training workouts, newest first            | Every workout, newest first                |

- **Current training** is the rule of §4.7 (`CurrentTraining`). The SQL endpoints add `CurrentTraining.SQL_IN_SCOPE`,
  `(:allTime OR <rule>)`, to their `WHERE`; the workout list filters with `CurrentTraining.isCurrent`.
- **No scope is `all-time`**, so the behavior before scopes, and any old caller, stay exactly the same.
- **An unknown value** (anything but exactly `current` or `all-time`, so also `CURRENT` or an empty `scope=`) is
  **400** in the app's usual shape: `{"scope": "must be current or all-time"}` (`HistoryScope.parse` throws
  `InvalidFieldException`).
- Every best-set row has `source` (`APP` or `IMPORT`), the source of the workout the best set came from. Workout
  responses already had `source`.
- Pinned notes have no scope.
- **Who uses which.** The workout logger asks for `current` (Previous, set suggestions, Recent, Last time, PRs and the
  PR counts) and `all-time` workouts only for the list of exercise names. Progress → Personal records switches between
  the two. The Strength history uses no scope (all-time) and labels imported workouts.

### Claude Connector Tools (built)

The backend is also an **MCP server**. MCP (Model Context Protocol) is a standard way for Claude to find out which
functions an app offers and to call them. Each function is a **tool**: a name, a description and typed inputs. The code is
in the `mcp` package and uses Spring AI 2.0.x, the line for Spring Boot 4.1.

| Tool                  | Inputs                                                       | What it returns                                                                 | Access                    |
|-----------------------|--------------------------------------------------------------|---------------------------------------------------------------------------------|---------------------------|
| `get_today`           | none                                                         | Today's session, whether it's done (current training only), `planStartDate`, and each exercise's target, alternatives, pinned note and last note and tags (current training only) | Read |
| `get_week`            | `weekStart?` (a Monday, default this week)                   | The weekly report (§6.3), with `planStartDate` and `otherWorkouts`. A lift still to come is `upcoming`, not `missed` | Read     |
| `get_recent_logs`     | `days?` (1–90, default 28)                                   | Workouts (each with its `source`, imports included) and climbing sessions, newest first, with swaps, skips, notes, tags and sets | Read |
| `get_program`         | none                                                         | The whole plan, and the proposals still waiting                                 | Read                      |
| `propose_program_day` | `dayOfWeek`, `plan`, `reason`                                | The proposal's id, its status and a short diff                                  | Write (approval required) |
| `save_weekly_checkin` | `weekStart`, `averageWeightLbs?`, `waistInches?`, `notes?`   | The saved check-in                                                              | Write                     |

**Transport and login:** the tools are at `POST /mcp`. Each call is a JSON message over HTTP with an
`Authorization: Bearer <token>` header. The token comes from the OAuth sign-in below, or it is the same one `/api` takes.
No token or a bad one is a **401**. `protocol` is `STATELESS`: the server
remembers nothing between calls, so a restart or a deploy breaks nothing. `STREAMABLE` would keep a session so the server
can send messages during a call, which these tools don't need. CORS still only covers `/api/**`.

**Tools call the services, not the endpoints.** They run inside the same app, so an HTTP call to itself would only add a
second login and more ways to fail. The cost is that `@Valid` doesn't run, because it belongs to the controllers. The write
tools run the same validation rules themselves.

**Today** is the date in `app.time-zone` (default `America/New_York`, or the `APP_TIME_ZONE` variable), because the
server's own clock may be in UTC. The REST endpoints still get their dates from the client.

**Before the plan start date.** `get_week` is the report with `missed` relabelled `upcoming` for lifts still to come.
Lift days before the start date aren't in the report, so they are never relabelled; a week before the start has no
lifts. `get_today` and `GET /api/program/today` (the Today screen's card) still show the weekday's planned session on
any date, and the Today card's Start button works. A workout logged then is saved as `APP` but is history and never
counts in the report.

**Done and last time in `get_today`.** `done` follows the report's rule: a lift day is done only when a
current-training workout of today is linked to it, never an `IMPORT` workout or one before the start date
(`TrainingHistoryService.isDone`, shared with `GET /api/program/today`). A climbing day is done by any session that
date, as before. Each exercise's `lastTime` uses `last-notes?scope=current`, like the workout logger, so from the start
date on nothing from before it or from an import is "last time". `planStartDate` is always in the answer, so Claude
can say when counting starts. For older history, imports included, Claude uses `get_recent_logs`; its description says
`IMPORT` rows are older history from the training log that never count toward adherence.

**`propose_program_day`** takes the whole day, in the shape `get_program` returns. It saves a `PROPOSED` row by `CLAUDE`
through the same service as §6.2 and never changes the plan. It refuses:

- a blank `reason` (the REST endpoint allows one)
- a plan that breaks a rule of §6.1, or is the same as the current one
- a higher start weight or more sets for an exercise with pain in the last 28 days, or adding that exercise to a day. Pain
  means a `pain:` tag, or a swap or skip with the reason `PAIN`, which counts for the planned exercise. With no start
  weight in the plan, the heaviest weight logged in those 28 days is the limit.

If `alternatives` is left out of an exercise, the current ones are kept. `[]` removes them. If the day already has a
proposal waiting, the answer has a warning.

**`save_weekly_checkin`** keeps every field that is left out or blank, unlike the `PUT` in §6.4, which clears it. The load
and the save are one transaction. So Claude can change a field but never empty it; I do that in the app.

**Errors** come back as one sentence Claude can act on, such as `weekStart must be a Monday`. A missing field or a wrong
type is caught by the MCP library from the tool's schema. An unexpected error is logged, and Claude only sees a general
message.

**Rules for Claude** are in `spring.ai.mcp.server.instructions` in `application.yaml` and are sent when it connects:
proposals only, never raise the load after pain, quote my notes, associations and never causes, neutral bodyweight numbers.
They guide Claude but can't force it. Only the approval step and the pain check are enforced by code.

**Known gaps:** the pain check only looks at weight and sets, not reps or RIR, and it can't see the same exercise under a
different name. An unknown field in `plan` is ignored, so the diff is the place to check what was understood.

**Claude's responsibilities:**

1. Retrieve my current workout program.
2. Analyze my recent workout and climbing history.
3. Compare my completed workouts against my planned workouts.
4. Identify exercises where I am progressing or struggling.
5. Recommend changes to sets, repetitions, RIR, and weights.
6. Explain why it recommends making those changes.
7. Submit proposed changes for my approval before updating the active program.

Claude should not directly modify my active workout program without my approval.

### OAuth Sign-In for `/mcp` (built)

The Claude app can't send a header I typed in, like Claude Code can. It signs in with **OAuth**: I log in on my own
server's page, and Claude gets a token without ever seeing my password. The code is in the `oauth` package and uses Spring
Security's own authorization server (Spring Boot picks the version).

**Two roles, one app:**

- The **authorization server** signs me in and hands out tokens (`OAuthServerConfig`).
- The **resource server** owns the data and checks the token of every call (`McpSecurityConfig`).

**The flow:**

1. Claude calls `/mcp` without a token and gets a **401**. Its `WWW-Authenticate` header points to the first document below.
2. **Discovery:** Claude reads `/.well-known/oauth-protected-resource/mcp` ("this server hands out my tokens"), then
   `/.well-known/oauth-authorization-server` (the addresses of everything below).
3. **Dynamic client registration:** Claude introduces itself at `POST /oauth2/register` and gets a client id.
4. Claude makes up a secret text, the *verifier*, and opens `/oauth2/authorize` in my browser with only its hash. This is
   **PKCE**.
5. I sign in at `/login`, with the same username and password as the app, and press **Allow** on `/oauth2/consent`. The
   answer is saved, so the same client doesn't ask again.
6. My browser goes back to Claude with a **code** that works once, for 5 minutes.
7. Claude sends the code and the verifier to `POST /oauth2/token`. A stolen code is useless without the verifier.
8. Claude gets an **access token** (1 hour) for calling `/mcp`, and a **refresh token** (30 days) for getting the next pair.

**Filter chains:** a request goes through the first one that matches.

| Order | Addresses                                                            | Who gets in                                               |
|-------|----------------------------------------------------------------------|-----------------------------------------------------------|
| 1     | `/oauth2/register`, `authorize`, `token`, `jwks`, server metadata    | Anyone can register. `authorize` needs me to be signed in |
| 2     | `/login`, `/oauth2/consent`                                          | Me. The only chain with a session (10 minutes)            |
| 3     | `/mcp`, resource metadata                                            | An OAuth token, or the app's own login token              |
| 4     | Everything else, so `/api` (`SecurityConfig`, unchanged)             | Only the app's own login token                            |

**Rules:**

- A redirect address must be exactly `https://claude.ai/api/mcp/auth_callback`, or `http://localhost` or
  `http://127.0.0.1` with the path `/callback`, on any port. Anything else can't register.
- Anyone can register, but a client only chooses its name and redirect address, and can do nothing until I press Allow.
- Only the code flow with PKCE and refreshing exist. There is no password grant and no implicit grant.
- An OAuth token is signed with RS256 and must name this server as issuer and `<issuer>/mcp` as audience. `/api` only
  accepts HS256 tokens signed with `JWT_SECRET`, so an OAuth token can't open it.
- Every refresh replaces the refresh token (**rotation**), and the old one stops working.

**What survives a restart:** everything except a sign-in that is half done. The signing key comes from
`OAUTH_SIGNING_KEY`. Clients, sign-ins and consents are in the V5 tables `oauth2_registered_client`,
`oauth2_authorization` and `oauth2_authorization_consent`. Their layout is Spring's, so I don't change it.

**If I lose a device**, run this in the database (Neon's SQL editor):

```sql
DELETE FROM oauth2_authorization;
DELETE FROM oauth2_authorization_consent;
```

No refresh token works after that, so every Claude has to sign in again. An access token that is already out keeps working
for **up to 1 hour**, because `/mcp` checks its signature and not the database. To stop those at once, also put a new
`OAUTH_SIGNING_KEY` on Render. Changing my password does **not** sign Claude out. The app's own login token is separate:
only a new `JWT_SECRET` ends it.

**Environment variables:**

| Variable            | On Render                                            | On my laptop                        |
|---------------------|------------------------------------------------------|-------------------------------------|
| `APP_ISSUER_URL`    | `https://<my backend>`, no slash and no `/mcp`       | Not needed: `http://localhost:8080` |
| `OAUTH_SIGNING_KEY` | Its own key. **Without it the app doesn't start**    | Another key                         |

This makes a key in PowerShell and puts it on the clipboard without showing it:

```powershell
'var g = java.security.KeyPairGenerator.getInstance("RSA"); g.initialize(2048); System.out.println(java.util.Base64.getEncoder().encodeToString(g.generateKeyPair().getPrivate().getEncoded()));' | jshell -s - | Set-Clipboard
```

**Test it with Claude Code on my laptop**, with the backend running:

1. `claude mcp add --transport http fitness-oauth http://localhost:8080/mcp` (no header: with one, Claude Code skips OAuth)
2. Start `claude`, type `/mcp`, choose `fitness-oauth` and then Authenticate. Sign in and press Allow in the browser.
3. Ask: "Use fitness-oauth to show today's session."
4. Restart the backend and ask again. It must work without a new sign-in.
5. `claude mcp remove fitness-oauth`

**Add it to the Claude app:** in the connector settings on claude.ai, add a custom connector with the address
`https://<my backend>/mcp`.

**Render's free plan** stops the server after 15 quiet minutes, and waking it takes about a minute. Claude waits 10 seconds,
or 30 for a refresh. Worse, if a refresh finishes after Claude gave up, the old refresh token is already replaced and I have
to sign in again. So a free uptime monitor should open `https://<my backend>/.well-known/oauth-authorization-server` every
10 minutes. That needs no login and no database. Render's 750 free hours a month are enough for one server that never sleeps.

**Where this differs from the docs:**

- `/mcp` also accepts the app's own login token, which has no audience. The MCP specification says to refuse such a token.
  I keep it so the Claude Code setup with a header still works.
- Claude's docs support dynamic registration, but the newest MCP specification (2026-07-28) deprecates it and prefers
  *client ID metadata documents*. Moving to those is a later step.
- The newest specification also recommends an `iss` parameter in step 6. Spring doesn't send it, and the metadata doesn't
  promise it, so clients don't expect it.

## 7. Open Questions and Design Decisions

### 1. Single User or Multiple Users?

For V2, I will initially build the application around a single user: myself.

However, I want to implement login and authentication so that my fitness information is protected. I will also try to
structure the database and application so that supporting multiple users in the future does not require completely
redesigning the project.

If I decide to support multiple users, I can introduce a `users` table and associate workouts, climbing sessions,
programs, and check-ins with individual user IDs.

### 2. Do Claude's Plan Changes Apply Immediately?

No. Claude will recommend changes, but I will have to approve them before they become part of my active workout program.

This is important because AI-generated recommendations might not always be appropriate. I want to review the changes and
understand why Claude is recommending them before they affect my training.

Every proposal is recorded in the `plan_changes` table, whether I approve it or not, so I can review previous versions
of my workout plan and what was suggested.

**Approval workflow** (built, see §6.2):

1. Claude submits a change with `propose_program_day`. A `plan_changes` row is saved with `status = 'PROPOSED'`, `proposed_by = 'CLAUDE'`, the
   old and new snapshots, and the reason. The active program is not changed.
2. If I approve it, the backend updates `program_days` / `planned_exercises` from `new_plan`, sets
   `status = 'APPROVED'`, and fills in `decided_at`. These should happen in one transaction.
3. If I reject it, the backend sets `status = 'REJECTED'` and fills in `decided_at`. The program stays as it was.

The database only limits `status` to those three values and defaults it to `PROPOSED`. It does not enforce the steps
above (for example, it does not require `decided_at` to be filled in), so the backend does.

### 3. How Will Easing-In Weeks Be Handled?

Easing-in weeks will be treated as intentional adjustments to my workout program.

During these weeks, I may reduce the number of sets, use lighter weights, or lower the overall training intensity while
getting accustomed to a new routine.

Claude should take these weeks into consideration when analyzing my progress. A week with fewer sets or lighter weights
should not automatically be interpreted as a lack of progress.

For V2, I will handle these adjustments through the planned workout settings and the change history rather than building
a separate automated deload system.