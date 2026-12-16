# Fitness Tracker v2 – Design Doc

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

| Column         | Data Type | Description                              |
|----------------|-----------|------------------------------------------|
| `id`           | BIGINT    | Primary key                              |
| `day_of_week`  | INTEGER   | Day of the week (1 = Monday, 7 = Sunday) |
| `session_type` | VARCHAR   | Type of session (LIFT, CLIMB, REST)      |
| `name`         | VARCHAR   | Name of the planned session              |
| `location`     | VARCHAR   | Gym or climbing location                 |
| `start_time`   | TIME      | Planned start time                       |

**Keys and constraints:**

- `id` is the primary key.
- `day_of_week` identifies the day of the week.
- Only one planned session is stored per day in the initial design.

### 4.2 `planned_exercises`

Stores the exercises associated with a planned lifting session. Each row represents one exercise within a particular
workout.

| Column             | Data Type | Description                                     |
|--------------------|-----------|-------------------------------------------------|
| `id`               | BIGINT    | Primary key                                     |
| `program_day_id`   | BIGINT    | Foreign key referencing `program_days.id`       |
| `position`         | INTEGER   | Order in which the exercise should be performed |
| `exercise_name`    | VARCHAR   | Name of the exercise                            |
| `sets`             | INTEGER   | Number of planned sets                          |
| `rep_min`          | INTEGER   | Minimum number of repetitions per set           |
| `rep_max`          | INTEGER   | Maximum number of repetitions per set           |
| `rir_min`          | INTEGER   | Minimum repetitions in reserve                  |
| `rir_max`          | INTEGER   | Maximum repetitions in reserve                  |
| `start_weight_lbs` | DECIMAL   | Recommended starting weight in pounds (lbs)     |

**Keys and constraints:**

- `id` is the primary key.
- `program_day_id` is a foreign key referencing `program_days.id`.
- `position` determines the order of exercises.

### 4.3 `climb_sessions`

Stores individual climbing sessions. Each row represents one visit to a climbing gym.

| Column             | Data Type | Description                        |
|--------------------|-----------|------------------------------------|
| `id`               | BIGINT    | Primary key                        |
| `session_date`     | DATE      | Date of the climbing session       |
| `duration_minutes` | INTEGER   | Total session duration in minutes  |
| `notes`            | TEXT      | Additional notes about the session |

**Keys and constraints:**

- `id` is the primary key.
- One climbing session can contain multiple climbs.

### 4.4 `climbs`

Stores individual climbs completed or attempted during a climbing session.

| Column             | Data Type | Description                                  |
|--------------------|-----------|----------------------------------------------|
| `id`               | BIGINT    | Primary key                                  |
| `climb_session_id` | BIGINT    | Foreign key referencing `climb_sessions.id`  |
| `grade`            | INTEGER   | Climbing grade (V0 = 0, V1 = 1, etc.)        |
| `attempts`         | INTEGER   | Number of attempts made                      |
| `sent`             | BOOLEAN   | Whether the climb was successfully completed |

**Keys and constraints:**

- `id` is the primary key.
- `climb_session_id` is a foreign key referencing `climb_sessions.id`.
- One climbing session can have many climbs.

### 4.5 `weekly_checkins`

Stores weekly progress information, including body measurements and notes.

| Column               | Data Type | Description                                 |
|----------------------|-----------|---------------------------------------------|
| `id`                 | BIGINT    | Primary key                                 |
| `week_start`         | DATE      | Monday of the check-in week                 |
| `average_weight_lbs` | DECIMAL   | Average body weight for the week (lbs)      |
| `waist_inches`       | DECIMAL   | Waist measurement (inches)                  |
| `notes`              | TEXT      | Additional weekly progress notes            |
| `created_at`         | TIMESTAMP | Date and time the check-in was created      |
| `updated_at`         | TIMESTAMP | Date and time the check-in was last updated |

**Keys and constraints:**

- `id` is the primary key.
- `week_start` must be unique.

**Why is `week_start` unique?**

I only want one weekly check-in for each week. Making `week_start` unique prevents duplicate check-ins for the same
week. If I need to make changes, I can update the existing record instead of creating another one.

### 4.6 `plan_changes`

Stores a history of modifications made to the workout program.

| Column           | Data Type | Description                               |
|------------------|-----------|-------------------------------------------|
| `id`             | BIGINT    | Primary key                               |
| `program_day_id` | BIGINT    | Foreign key referencing `program_days.id` |
| `previous_plan`  | JSONB     | Previous version of the workout plan      |
| `new_plan`       | JSONB     | Updated version of the workout plan       |
| `change_reason`  | TEXT      | Explanation for why the plan was changed  |
| `changed_at`     | TIMESTAMP | Date and time of the change               |

**Keys and constraints:**

- `id` is the primary key.
- `program_day_id` is a foreign key referencing `program_days.id`.
- `previous_plan` and `new_plan` store snapshots of the exercises and their associated settings.

This table allows me to see how my workout program changes over time. It also allows me to understand why Claude
recommended certain adjustments.

### 4.7 Changes to Existing Tables

**`workouts`**

Add the following column:

| Column           | Data Type         | Description                               |
|------------------|-------------------|-------------------------------------------|
| `program_day_id` | BIGINT (NULLABLE) | Foreign key referencing `program_days.id` |

This column connects a completed workout to the planned workout it came from.

## 5. Queries the app needs

Write the actual SQL for:

- Today's planned session and its exercises (a JOIN)
- This week: planned vs. done (LEFT JOIN — why LEFT?)
- Climbing pyramid: sends per grade (GROUP BY + CASE)

### Query 1: Today's Planned Session and Exercises

**Purpose:** Retrieve today's planned workout along with all its exercises, sets, rep ranges, RIR targets, and
recommended weights.

This query uses an `INNER JOIN` because I only want to retrieve exercises that belong to an existing planned session.

```sql
SELECT pd.name,
       pd.location,
       pd.start_time,
       pe.position,
       pe.exercise_name,
       pe.sets,
       pe.rep_min,
       pe.rep_max,
       pe.rir_min,
       pe.rir_max,
       pe.start_weight_lbs
FROM program_days pd
         JOIN planned_exercises pe
              ON pe.program_day_id = pd.id
WHERE pd.day_of_week = EXTRACT(ISODOW FROM CURRENT_DATE)
ORDER BY pe.position;
```

### Query 2: This Week's Planned vs. Completed Workouts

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
                       AND w.workout_date BETWEEN DATE '2026-12-14'
                          AND DATE '2026-12-20'
WHERE pd.session_type = 'LIFT'
ORDER BY pd.day_of_week;
```

### Query 3: Climbing Pyramid (Sends Per Grade)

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

## 6. Endpoints and connector tools

Method + URL for each feature; which tools Claude gets.

| Method         | URL                              | What it does                                                             |
|----------------|----------------------------------|--------------------------------------------------------------------------|
| `POST`         | `/api/auth/login`                | Log in                                                                   |
| `POST`         | `/api/auth/logout`               | Log out                                                                  |
| `GET`          | `/api/program`                   | Retrieve the entire week's plan                                          |
| `GET`          | `/api/program/today?date=...`    | Retrieve today's session and exercises                                   |
| `PUT`          | `/api/program/days/{id}`         | Replace one day's plan (records a `plan_changes` row)                    |
| `GET`          | `/api/program/changes`           | Retrieve change history, newest first                                    |
| `GET` / `POST` | `/api/climb-sessions`            | List sessions / log a session with its climbs                            |
| `DELETE`       | `/api/climb-sessions/{id}`       | Delete a session                                                         |
| `GET`          | `/api/climbs/pyramid`            | Retrieve climbs per grade (Query 3)                                      |
| `GET`          | `/api/weeks/{weekStart}`         | Retrieve planned vs. completed data (Query 2), plus that week's check-in |
| `PUT`          | `/api/weeks/{weekStart}/checkin` | Save average weight, waist, and notes                                    |

## 7. Open questions

Claude will have access to specific tools that allow it to interact with my fitness tracker.

| Tool                  | Purpose                                                         | Access                    |
|-----------------------|-----------------------------------------------------------------|---------------------------|
| `get_today`           | Retrieve today's planned workout and exercises                  | Read                      |
| `get_week`            | Retrieve the week's planned vs. completed workouts and check-in | Read                      |
| `get_recent_logs`     | Retrieve recent workout and climbing history                    | Read                      |
| `get_program`         | Retrieve the entire current workout program                     | Read                      |
| `update_program_day`  | Prepare and submit an updated workout plan                      | Write (approval required) |
| `save_weekly_checkin` | Save my weekly weight, waist, and notes                         | Write                     |

**Claude's responsibilities:**

1. Retrieve my current workout program.
2. Analyze my recent workout and climbing history.
3. Compare my completed workouts against my planned workouts.
4. Identify exercises where I am progressing or struggling.
5. Recommend changes to sets, repetitions, RIR, and weights.
6. Explain why it recommends making those changes.
7. Submit proposed changes for my approval before updating the active program.

Claude should not directly modify my active workout program without my approval.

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

Every approved change will also be recorded in the `plan_changes` table so I can review previous versions of my workout
plan.

### 3. How Will Easing-In Weeks Be Handled?

Easing-in weeks will be treated as intentional adjustments to my workout program.

During these weeks, I may reduce the number of sets, use lighter weights, or lower the overall training intensity while
getting accustomed to a new routine.

Claude should take these weeks into consideration when analyzing my progress. A week with fewer sets or lighter weights
should not automatically be interpreted as a lack of progress.

For V2, I will handle these adjustments through the planned workout settings and the change history rather than building
a separate automated deload system.