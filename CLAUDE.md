# Fitness Tracker – rules for Claude Code

## About me
I'm a student learning backend development. I need to understand every line
in this project well enough to explain it in an interview.

## How to work with me
- Before writing code, explain your plan and wait for my approval.
- Work in small steps: one feature or file group at a time.
- After each change, explain what each new file does and why, in plain language.
- Point out any concept I haven't used yet (e.g. @OneToMany) and explain it.
- Do NOT commit or push. I review and commit myself.
- Do NOT change MetricsService or its tests unless I ask.

## Project
- Backend: Java 25, Spring Boot 4, Maven, PostgreSQL, in /backend
- Design: docs/design.md
- Package com.manny.fitness with: model, repository, dto, service, controller
- Follow the existing Profile and Measurement code as the pattern:
    - Entities in model/, constructor injection, @Service classes
    - Records for DTOs with jakarta.validation annotations
    - Controllers return ResponseEntity with correct status codes (201 for create,
      204 for delete, 404 for not found)
- Database: schema changes go in a NEW Flyway file (V2__..., V3__...).
  Never edit V1. ddl-auto is "validate".
- The DB password comes from the DB_PASSWORD environment variable. Never
  put real secrets in any file.
- Test endpoints with .http files in backend/http/.


## Frontend

### Stack
- React 19 + Vite, plain JavaScript (no TypeScript), in /frontend
- Dev server: npm run dev on http://localhost:5173; backend on http://localhost:8080
- Checks: npm run lint and npm run build (there are no frontend tests yet)
- No router, component library, chart library or Tailwind. Plain CSS using the tokens in src/styles/tokens.css.

### Read first
- DESIGN.md: the design system, the banned list and the target layout of every screen. Before any frontend change, read DESIGN.md and follow its rules and banned list.
- docs/product-strategy.md: what the app is for and the product rules (private, no streak pressure, Claude never changes the plan without my approval).
- docs/api-contract.md: every API call the frontend makes. Add a row when a screen starts using a new endpoint.

### Patterns
- Primitives live in src/ui/ (Button, ListGroup, ListRow, Sheet, SegmentedControl, NumberField...). They take props and never call the API. Open the app with ?kitchen=1 to see them all; add new primitives there too.
- Domain pieces go in src/features/<area>/ (plan, workout, climbing, body, claude); screens in src/screens/. One component per file, each with its own CSS file and class names prefixed by the component name.
- Load data with the useApi hook (status, data, errorMsg, reload). Send writes with apiFetch from src/api.js. Never call fetch directly or hard-code the address.
- Use the exact JSON field names from the backend DTOs (e.g. measurementDate, bodyWeightLbs).
- After saving or deleting, reload instead of editing the list locally.
- Every screen handles loading (skeleton rows), empty and error states as DESIGN.md describes. Independent sections fail independently.
- A 400 inside a sheet keeps the sheet open and shows the error under the form.
- Anything the user is typing that would hurt to lose (a workout, a climbing session) is saved as a localStorage draft, like src/features/workout/workoutDraft.js.
- src/components/ holds old v1 pieces that are being replaced. Don't add to it; when a screen stops using one, tell me so I can delete it.

### Rules
- Don't add npm libraries without asking me first and explaining why.
- In a frontend session, don't change backend code; if the frontend needs an API change, tell me first.
- Plain CSS only until I ask otherwise.
- Explain each new React concept when you first use it.
