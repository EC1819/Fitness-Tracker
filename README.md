# Fitness Tracker

My private journal for lifting and climbing, built for my phone. It holds my training plan, logs my workouts and climbs, and lets Claude suggest changes to the plan. Nothing changes until I approve it.

I used to write my workouts in a notes app and keep switching to another app to see my plan. This puts both in one place.

| Today | Climbing | A suggestion from Claude | Progress |
|---|---|---|---|
| ![The Today screen with the week, the plan and a waiting proposal](docs/screenshots/Today.png) | ![The Climbing screen with sends for each grade](docs/screenshots/Climbing.png) | ![A plan change with Approve and Reject buttons](docs/screenshots/Plan-Changes.png) | ![The Progress screen with measurements and personal records](docs/screenshots/Progress.png) |

*The screenshots show made-up data.*

The app runs at [fitness-tracker-bvkm.onrender.com](https://fitness-tracker-bvkm.onrender.com/). It is a single-user app with my own training data, so you'll only see the login page. To try it, [run it yourself](#run-it-yourself).

## What it does

- **Today:** the planned session, this week's progress and what's coming up.
- **Workout logger:** log set by set with a rest timer, see what I did last time, and spot personal records. If a machine is busy, I can swap or skip an exercise with a reason.
- **Climbing:** log climbs by grade and attempts. It shows my hardest send, my flashes and a grade pyramid.
- **Progress:** weekly check-ins, body measurements, body fat % (U.S. Navy method), FFMI (fat-free mass index) and personal records.
- **Nothing gets lost:** a workout in progress is saved on the phone. If the connection drops while saving, trying again never creates a second copy.

## How Claude fits in

The backend is also an MCP server, which lets an AI assistant use its tools. Claude signs in with OAuth and gets six:

| Tool | What it does |
|---|---|
| `get_today`, `get_week`, `get_recent_logs`, `get_program` | Read the plan and the logs |
| `propose_program_day` | Suggest a new plan for one day |
| `save_weekly_checkin` | Save the weekly check-in |

Two rules are enforced in the code, not just in the instructions to Claude:

1. **Claude can't change the plan.** It can only save a proposal, which I approve or reject in the app.
2. **Pain never leads to more load.** If I logged pain on an exercise in the last 28 days, the server refuses a proposal that adds weight or sets to it.

## How it's built

```mermaid
flowchart LR
    Phone["React app"] -- "JSON + JWT" --> API["Spring Boot API"]
    Claude["Claude"] -- "MCP + OAuth" --> API
    API -- "JPA / SQL" --> DB[("PostgreSQL")]
```

- **Frontend:** React 19, Vite and plain CSS, with my own small set of UI components
- **Backend:** Java 25, Spring Boot 4, Spring Security, Spring AI (MCP server), JPA / Hibernate
- **Database:** PostgreSQL, with Flyway migrations
- **Hosting:** Render (the backend runs in Docker) and Neon for the database

The backend has 30 REST endpoints in layers: controllers handle HTTP, services hold the rules, and repositories talk to the database.

## Design decisions

- **Store measurements, not results.** Body fat, FFMI, records and weekly totals are calculated when needed. If I correct a formula, old entries are right too.
- **Check data at every level.** The form, the backend and the database (`CHECK` constraints) each refuse bad values.
- **Keep the history of the plan.** Every change is saved with the old plan, the new plan and who proposed it.
- **Change the database in small steps.** New structures are added next to the old ones and filled from existing data, so an update can't lose old workouts.

## Bugs I'm glad I found

- **The wrong body fat formula.** In the first version, a terminal app, an input bug left the gender empty, so everyone got the male formula. Now a test fails if the female formula ever stops being used.
- **Dates that moved by a day.** `2026-11-06` was read as midnight in UTC, which is still November 5 in Boston. Dates are now read as local dates.
- **Same-day entries in random order.** Sorting only by date doesn't say which of two entries is newer, so the stats sometimes used the wrong one. Now the id breaks the tie.
- **One extra query for every workout.** Loading a list of workouts asked the database again for each one's sets (the N+1 problem). Now one query loads them together.

## Run it yourself

You need Java 25, Node 22 and PostgreSQL.

1. Create a database. In `psql`, as an admin:

   ```sql
   CREATE ROLE fitness_app LOGIN PASSWORD 'choose-a-password';
   CREATE DATABASE fitness OWNER fitness_app;
   ```

2. Set these environment variables:

   | Variable | Value |
   |---|---|
   | `DB_PASSWORD` | The database password from step 1 |
   | `APP_USERNAME` | The username you want to log in with |
   | `APP_PASSWORD_HASH` | A BCrypt hash of your login password, starting with `$2a$` |
   | `JWT_SECRET` | At least 32 random bytes in Base64: `openssl rand -base64 32` |
   | `OAUTH_SIGNING_KEY` | An RSA private key (PKCS#8) in Base64, on one line |
   | `PLAN_START_DATE` | Optional. The first day of your plan, like `2027-01-11` |

   This makes the signing key:

   ```
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 | openssl pkcs8 -topk8 -nocrypt -outform DER | openssl base64 -A
   ```

3. Start the backend. Flyway creates the tables.

   ```
   cd backend
   ./mvnw spring-boot:run
   ```

4. Start the frontend in a second terminal, and open http://localhost:5173.

   ```
   cd frontend
   npm install
   npm run dev
   ```

## Tests

- **Backend:** more than 500 tests with JUnit and Mockito. Many run against a real PostgreSQL, including the migrations, the OAuth sign-in and Claude's tools. Make a separate database called `fitness_test`, set `DB_URL` to `jdbc:postgresql://localhost:5432/fitness_test`, and run `./mvnw test`. They refuse to run on a database that isn't on your own computer.
- **Frontend:** `npm test` checks the logic for records, the week and the workout logger.

## Project structure

```
backend/    Spring Boot API, database migrations, MCP server and OAuth
frontend/   React app
docs/       design docs, API contract, product rules and learning notes
DESIGN.md   how the app should look and feel
```

Good places to start: the [product rules](docs/product-strategy.md), the [version 2 design](docs/design-v2.md) and [what I learned](docs/LEARNING.md).

## What's next

- Climbing projects: follow one climb over several sessions
- More progress and history views
- Personal milestones and weekly goals that I choose myself

## How I used AI

I designed the app, and wrote the first database schema, the first backend features (profile, measurements and metrics) with their tests, and the first React screen by hand. For the rest, I used Claude Code as a pair programmer: I planned each feature, had it build one piece at a time, and reviewed every change. My rules for working with it are in [CLAUDE.md](CLAUDE.md).
