# Fitness Tracker v2 – Design Doc

## 1. Goal
What problem does v2 solve for me, in 2–3 sentences?

The main goal of this project to combine all my fitness tracking between logging in my workouts at the gym and climbing.
Currently, when working out to track out my workouts out I just use my notes app and mark down what I worked on and for how many sets.
However, since I am now following a workout plan which is changing every week based on my progress it takes time for me
make sure that I am following my plan. Since I have to look at the plan made and make sure that I am completing it by
switching between 2 apps. This is really tedious and a waste of time since it can be optimized. I am trying to continue
on my fitness project by using Claude update my fitness plan by tracking the progress and information that I am putting
in my project.

## 2. Features (v2)
List each one: login, Today screen, log against plan, climbing log,
weekly check-in, change history, Claude connector, AI features.

Some features that I plan to add is to have a login in feature so that information is kept a secret and only authorized
people can view the information. On the home screen I want to include a home screen where people can have a dashboard
with today's workout planned. I plan on including a climbing log where a user can take time themselves and log how many
attempts it took them. I also plan on a weekly check-in where it shows how much progress a person has made. Showing them
how many of the workouts and sets they completed compared to the plan and their previous self. I will also include a rest timer


## 3. Not in v2
What am I leaving out on purpose?

I am leaving out the machine learning feature on how to calculate when a person would reach their goals. The reason
being is that there is not that much information when first starting out, and it could make mistakes. Having the feature
could lead to people putting trust in a number that is not totally correct.
Another feature that is not in vs is the 3D climb visualization

## 4. New tables
For each: name, columns (with units), keys, and what's stored vs. calculated.
Hint: a program has planned sessions; a session has planned exercises;
a logged workout can point to the planned session it came from.

Program_days table: one row per day of the week
- 1st column id
- 2nd day of week
- 3rd session_Type
- 4th name
- 5th location
- 6th start_time

Planned_exercises: where one row per exercise in a lift day
- 1st id
- 2nd program_day_id
- 3rd position
- 4th exercise_name
- 5th sets
- 6th rep_min
- 7th rep_max
- 8th start_weight_lbs

The first table would be a planned session with a id
And then a second table would be a table with a planned session with each workout.

## 5. Queries the app needs
Write the actual SQL for:
- Today's planned session and its exercises (a JOIN)
- This week: planned vs. done (LEFT JOIN — why LEFT?)
- Climbing pyramid: sends per grade (GROUP BY + CASE)

SELECT pd.name, pd.location, pd.start_time,
pe.position, pe.exercise_name, pe.sets,
pe.rep_min, pe.rep_max, pe.rir_min, pe.rir_max, pe.start_weight_lbs
FROM program_days pd
JOIN planned_exercises pe ON pe.program_day_id = pd.id
WHERE pd.day_of_week = EXTRACT(ISODOW FROM DATE '2026-12-16')
ORDER BY pe.position;


SELECT pd.day_of_week, pd.name,
w.workout_date,
CASE WHEN w.id IS NULL THEN 'missed' ELSE 'done' END AS status
FROM program_days pd
LEFT JOIN workouts w
ON w.program_day_id = pd.id
AND w.workout_date BETWEEN DATE '2026-12-14' AND DATE '2026-12-20'
WHERE pd.session_type = 'LIFT'
ORDER BY pd.day_of_week;

## 6. Endpoints and connector tools
Method + URL for each feature; which tools Claude gets.

| Method         | URL                              | What it does                                                             |
| -------------- | -------------------------------- | ------------------------------------------------------------------------ |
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

Single user or multiple?
