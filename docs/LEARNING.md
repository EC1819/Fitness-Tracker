# Learning Notes

Concepts that were new to me, organized by the feature where I first used them.

## Workouts feature

### `@OneToMany` / `@ManyToOne` / `mappedBy`
**What it is:** These annotations tell JPA/Hibernate how two entities relate to each other in the
database. `@ManyToOne` goes on the side that holds the actual foreign key column ("many rows here
point at one row there"). `@OneToMany` goes on the other side and describes the reverse direction
("one row here is pointed at by many rows there"). `mappedBy` on the `@OneToMany` side says "don't
create a second foreign key for this — the real one is owned by this field over on the other
entity."

**Where it's used:** `backend/src/main/java/com/manny/fitness/model/Workout.java` has
`@OneToMany(mappedBy = "workout", ...) private List<ExerciseSet> sets;`. The matching
`@ManyToOne` is on `backend/src/main/java/com/manny/fitness/model/ExerciseSet.java`:
`@ManyToOne @JoinColumn(name = "workout_id") private Workout workout;`.

**Why / tradeoff:** The database already models this as one foreign key (`exercise_sets.workout_id`
references `workouts.id`). `mappedBy` keeps that single column as the only source of truth instead
of JPA trying to manage it from both sides, which would mean an extra, unnecessary join table or a
second redundant column.

**Interview question:** What would happen, in terms of SQL and the database schema, if you put
`mappedBy` on the wrong side, or left it off a bidirectional `@OneToMany`/`@ManyToOne` pair entirely?

---

### `cascade` and `orphanRemoval`
**What it is:** `cascade` controls whether an operation you perform on a parent entity (like saving
or deleting it) automatically repeats on its related child entities, instead of you having to do it
yourself for each child. `orphanRemoval` is a related but separate setting: it deletes a child row
specifically when that child is removed from its parent's collection in Java, even if the parent
itself isn't being deleted.

**Where it's used:** `Workout.java` — `@OneToMany(mappedBy = "workout", cascade = CascadeType.ALL,
orphanRemoval = true)`.

**Why / tradeoff:** `cascade = CascadeType.ALL` is what lets `WorkoutService.createWorkout(...)`
(`backend/src/main/java/com/manny/fitness/service/WorkoutService.java`) save a whole workout and all
of its sets with a single `repository.save(workout)` call, instead of saving each `ExerciseSet`
separately. The tradeoff is that `CascadeType.ALL` is broad — it also cascades deletes, which is
fine here since a set has no meaning without its workout, but would be dangerous on a relationship
where the child entity should be allowed to outlive the parent.

**Interview question:** What's the difference between `orphanRemoval = true` and
`cascade = CascadeType.REMOVE`, and why might you want one without the other?

---

### Nested `@Valid` and `@NotEmpty`
**What it is:** Bean Validation (`jakarta.validation`) annotations like `@NotEmpty`, `@NotBlank`,
and `@Positive` validate the fields they're directly placed on. `@Valid` is different: placed on a
field that is itself an object (or a collection of objects), it tells the validator to "step into"
that object/collection and run its annotations too, instead of stopping at the outer field.

**Where it's used:** `backend/src/main/java/com/manny/fitness/dto/WorkoutRequest.java` —
`@NotEmpty @Valid List<ExerciseSetRequest> sets`. `@NotEmpty` requires the list to have at least one
element; `@Valid` makes sure each `ExerciseSetRequest` inside that list has its own annotations
(`@NotBlank`, `@Positive`, `@PositiveOrZero` in `ExerciseSetRequest.java`) actually checked.

**Why / tradeoff:** Without `@Valid` on the list, a request with a non-empty `sets` array full of
garbage values (e.g. negative `reps`) would pass validation, because Spring would only have checked
that the list wasn't empty — not what was inside it. The tradeoff is just remembering to add it:
it's an easy annotation to forget, and forgetting it doesn't cause an error, it just silently stops
validating nested objects.

**Interview question:** If you removed `@Valid` from the `sets` field but kept all the annotations
on `ExerciseSetRequest`'s own fields, what specific request would now incorrectly succeed?

---

### Lazy loading and the N+1 problem
**What it is:** By default, JPA doesn't load a `@OneToMany` collection from the database until code
actually calls the getter for it ("lazy loading") — it loads the parent row first, and only queries
for the children when asked. The "N+1 problem" is what happens when you loop over N parents and
access each one's lazy collection: instead of one efficient query, you get 1 query for the parents
plus N more queries (one per parent) for their children.

**Where it's used:** `WorkoutController.getAllWorkouts()`
(`backend/src/main/java/com/manny/fitness/controller/WorkoutController.java`) maps every `Workout`
to a `WorkoutResponse`, and `WorkoutResponse.from(...)`
(`backend/src/main/java/com/manny/fitness/dto/WorkoutResponse.java`) calls `workout.getSets()` for
each one — one extra query per workout.

**Why / tradeoff:** This works at all, instead of throwing a `LazyInitializationException`, because
Spring Boot's default `spring.jpa.open-in-view=true` keeps the database session open for the entire
HTTP request, so the lazy collection can still load even though it's accessed in the controller, not
the service. The tradeoff: it's correct but not efficient — for a long workout list, that's N extra
round-trips to Postgres. A `JOIN FETCH` query in `WorkoutRepository` would fix the N+1 at the cost of
a bit more query complexity; I left it as a known future optimization rather than fixing it now.

**Interview question:** What are two different ways to avoid the N+1 problem for this exact
`GET /api/workouts` endpoint, and what does each one cost you in return?

---

### `@RestControllerAdvice`
**What it is:** A class-level annotation that marks a class as a global exception handler for every
`@RestController` in the application, not just one. Methods inside it, marked with
`@ExceptionHandler(SomeException.class)`, intercept that exception type wherever it's thrown across
any controller and decide how to turn it into an HTTP response.

**Where it's used:** `backend/src/main/java/com/manny/fitness/exception/GlobalExceptionHandler.java`
— `handleValidationException(...)` catches `MethodArgumentNotValidException` (thrown whenever a
`@Valid @RequestBody` fails) and returns a 400 with a `field → message` map built from
`ex.getBindingResult().getFieldErrors()`.

**Why / tradeoff:** Without this, a failed validation on `WorkoutRequest`, `MeasurementRequest`, or
`ProfileRequest` would all fall back to Spring Boot's generic error body (timestamp/status/error/path,
no detail on *which* field failed). One handler fixes the error response for all three controllers at
once. The tradeoff is that it's a cross-cutting change — it affects every controller in the project
simultaneously, so a bug in it has a wider blast radius than a bug in one controller method.

**Interview question:** If two different `@RestControllerAdvice` classes both declared an
`@ExceptionHandler` for the same exception type, what would happen, and how would you avoid that?

---

### Mockito in `WorkoutServiceTest`
**What it is:** Mockito is a mocking framework that creates fake stand-in objects for interfaces or
classes. A mock implements the same type as the real thing but does nothing until you explicitly
program its behavior with `when(...).thenReturn(...)` (or `thenAnswer(...)`); you can also check
which calls were made on it with `verify(...)`.

**Where it's used:** `backend/src/test/java/com/manny/fitness/service/WorkoutServiceTest.java` —
`WorkoutRepository repository = mock(WorkoutRepository.class);` stands in for the real
Spring Data repository, and `WorkoutService service = new WorkoutService(repository);` wires the
fake in via the same constructor injection the real app uses. Individual tests then stub specific
methods, e.g. `when(repository.existsById(99L)).thenReturn(false)`, and
`verify(repository, never()).deleteById(any())` checks a method was never called.

**Why / tradeoff:** `WorkoutService` depends on a repository that talks to Postgres; a real unit
test shouldn't need a running database just to check `WorkoutService`'s own logic (like "don't call
delete if the id doesn't exist"). This only works because `WorkoutService` takes its repository
through its constructor rather than creating one itself — the same constructor-injection pattern
used everywhere else in this project. The tradeoff is that a mock-based test only proves
`WorkoutService` calls the repository correctly; it says nothing about whether the real
`WorkoutRepository` and the database actually behave the way the mock assumes.

**Interview question:** This test never touches a real database. What kind of bug could exist in
`WorkoutRepository` or the Postgres schema that this test would never catch, and what kind of test
would catch it instead?

---

## Navigation feature (Group 1)

### Lifting state up, and passing a state setter as a callback prop
**What it is:** In React, if two components need to share one piece of state — here, "which tab is
active" needs to be known by both `App` (to decide which screen to render) and `BottomNav` (to
highlight the active button) — the state can't live in either child alone. The fix is to move
("lift") it up to their common parent, `App`, and have `App` hand it down to whichever children
need it. A child that needs to *change* that state doesn't get direct access to it; instead the
parent passes down a function as a prop (a "callback prop"), and the child calls that function
instead of touching the state itself.

**Where it's used:** `App.jsx` owns `const [activeTab, setActiveTab] = useState("home")` and renders
`<BottomNav activeTab={activeTab} onTabChange={setActiveTab} />`. `BottomNav.jsx` never calls
`useState` itself — each of its buttons calls `onClick={() => onTabChange("body")}` (etc.), and
compares its own tab name to the `activeTab` prop to decide whether to render as "active."

**Why / tradeoff:** This keeps a single source of truth: only `App` ever actually calls
`setActiveTab`, so there's exactly one place in the codebase that can change which tab is active,
even though two different components (App and BottomNav) care about that value. The tradeoff is a
little indirection — to understand how clicking a button in `BottomNav` ends up changing what `App`
renders, you have to trace the prop down (`onTabChange`) and the call back up, rather than seeing
one component do everything in one place.

**Interview question:** If `BottomNav` called `useState` internally to track its own "active tab"
instead of receiving `activeTab` as a prop from `App`, what would break the first time the user
loaded the app directly onto the Body screen (e.g. via a saved link), and why?

---

### Picking a component from a lookup object instead of an if/else chain
**What it is:** `SCREENS` is a plain JS object mapping each tab's string key (`"home"`, `"body"`, …)
to the component function itself (not JSX — the function reference). `SCREENS[activeTab]` looks up
the right one, and `<ActiveScreen />` renders whichever one that turned out to be. This is how this
app does "routing" without a routing library.

**Where it's used:** `src/App.jsx`.

**Why:** A chain of `if (activeTab === "home") return <HomeScreen />; else if (...)` works too, but
adding a 5th tab means adding a new `if` branch in the middle of render logic. With the lookup
object, adding a tab is one new line in `SCREENS` plus the matching button in `BottomNav` — the
render logic (`SCREENS[activeTab]`) never changes.

**Interview question:** Why does `SCREENS` store `HomeScreen` (the function) and not `<HomeScreen />`
(JSX, i.e. the function already called)? What would go wrong if every value in `SCREENS` was written
as JSX instead?

---

## Body screen + Add Measurement modal (Groups 2–3)

### Multiple independent `useEffect` calls in one component
**What it is:** A component isn't limited to one `useEffect` — you can write as many as you need,
each with its own dependency array, and React runs each one independently.

**Where it's used:** `src/screens/BodyScreen.jsx` — one effect loads `/api/measurements`, a separate
effect loads `/api/metrics`.

**Why:** The two requests don't depend on each other and can fail independently (e.g. metrics can
`404` while measurements load fine). Splitting them into two effects means one failing never blocks
or delays the other's data from showing up.

**Interview question:** What would change about this screen's behavior if both fetches were combined
into a single `useEffect`, one after the other?

---

### Treating an expected "no data yet" response as its own state, not an error
**What it is:** Not every non-200 response is a failure. A `404` from `/api/metrics` here means "no
profile or measurement exists yet" — an expected, normal state for a new user, not a broken request.

**Where it's used:** `src/screens/BodyScreen.jsx` — `metricsStatus` has four values
(`"loading"`/`"ready"`/`"empty"`/`"error"`), and a `404` response sets `"empty"`, never `"error"`.

**Why:** If `404` were treated as an error, a brand-new user with no measurements would see a scary
"Error: 404" message instead of a normal "Add a measurement to see your stats" prompt, the first time
they ever open the screen.

**Interview question:** How would you decide, for a different endpoint, whether a given non-2xx
status code should become its own UI state (like `"empty"`) versus being folded into a generic
`"error"` state?

---

### Sorting a copy of an array instead of the original
**What it is:** `Array.prototype.sort()` sorts in place and returns the same array — it mutates
whatever you call it on. `[...measurements].sort(...)` spreads the array into a brand-new array
first, so the sort mutates the copy, not the original.

**Where it's used:** `src/components/MeasurementList.jsx`.

**Why:** `measurements` is React state owned by `BodyScreen`. Sorting it directly would change that
state's contents without going through `setMeasurements`, which React doesn't know about and won't
re-render correctly for — a bug that can look fine at first and then behave strangely later.

**Interview question:** If `MeasurementList` sorted `measurements` directly (no spread) instead of a
copy, what's a concrete sequence of user actions where the bug would become visible?

---

### Presentational ("dumb") components
**What it is:** A component with no `useState`, no `useEffect`, and no fetch calls of its own — it
just takes props and renders them. All the data and decisions live in a parent component instead.

**Where it's used:** `src/components/MetricsCard.jsx` only receives `bodyFatPercentage` and `ffmi` as
props; it has no idea where those numbers came from.

**Why:** The design doc reuses `MetricsCard` on `HomeScreen` later. Because it doesn't fetch its own
data, dropping it into a different screen needs zero changes to the component itself — only the
parent screen needs to supply the props.

**Interview question:** What would have to change about `MetricsCard` if, instead, it fetched
`/api/metrics` itself on mount?

---

### The `children` prop
**What it is:** Any JSX you put *between* a component's opening and closing tags — e.g.
`<Modal><MeasurementForm /></Modal>` — is automatically passed to that component as a special prop
named `children`. `Modal` doesn't import or know about `MeasurementForm` at all; it just renders
`{children}` wherever that prop is placed.

**Where it's used:** `src/components/Modal.jsx` (renders `{children}`) and
`src/screens/BodyScreen.jsx` (passes `<MeasurementForm onSaved={handleSaved} />` as `Modal`'s
children).

**Why:** It's what makes `Modal` reusable for *any* content — the title and Cancel button are
`Modal`'s job, but what goes inside (a measurement form today, a workout form later) is entirely up
to whoever uses it.

**Interview question:** Besides `children`, what's another way you could have gotten
`MeasurementForm` to render inside `Modal`, and why is `children` usually preferred?

---

### Extracting fetch logic into named functions, called from both `useEffect` and an event handler
**What it is:** `loadMeasurements()` and `loadMetrics()` are ordinary functions defined in the
component body, not inline callbacks glued to one `useEffect`. The mount-time `useEffect` calls them
once; `handleSaved` (run after a successful save) calls them again later.

**Where it's used:** `src/screens/BodyScreen.jsx`.

**Why:** Group 2 would've just inlined the fetch inside `useEffect`, since it only ever needed to run
once on mount. Group 3 needed to run the exact same fetch again after a save, so the logic had to
move somewhere callable from two different places instead of being duplicated.

**Interview question:** Why does calling `loadMeasurements()` directly inside `handleSaved` work
correctly, instead of needing a second `useEffect` with some kind of "refetch trigger" state variable?

---

### A structured (field → message) error body, not a single message string
**What it is:** A `400` response here isn't `{ "message": "..." }` — it's a flat object like
`{ "bodyWeightLbs": "must be positive" }`, one entry per invalid field, straight from
`GlobalExceptionHandler`'s `MethodArgumentNotValidException` handling.

**Where it's used:** `src/components/MeasurementForm.jsx` — `res.json()` on a `400` is stored in
`fieldErrors` and rendered as one list item per entry via `Object.entries(fieldErrors)`.

**Why:** The form can show *which* field was wrong and why, instead of one vague "Something went
wrong" message — useful when, say, both `bodyWeightLbs` and `neckIn` are invalid at once.

**Interview question:** What would `Object.entries(fieldErrors)` produce, and what would render, if
the server ever sent back `{ "message": "Invalid request" }` instead of a field → message map?

---

### `type="button"` to opt out of form submission
**What it is:** Inside a `<form>`, a `<button>` with no `type` attribute defaults to `type="submit"`
— clicking it submits the form. Setting `type="button"` explicitly turns that off.

**Where it's used:** `src/components/Modal.jsx`'s `Cancel` button sits inside the same `<form>` as
`MeasurementForm`'s `Save` button (since `Modal` renders `{children}`, including the `<form>`,
alongside its own `Cancel` button).

**Why:** Without `type="button"`, clicking `Cancel` would also trigger the form's `onSubmit` — POSTing
whatever half-filled data was in the fields at the moment the user meant to back out.

**Interview question:** `Cancel` happens to end up inside the same `<form>` element as `Save` here
because of how `Modal` and `MeasurementForm` are composed. Is that a design smell, and would you
structure the markup differently to avoid relying on `type="button"` to prevent this?

---

## Workouts screen + Add Workout form (Groups 4–5)

### Toggling a boolean with local `useState`, not lifted to a parent
**What it is:** `isExpanded` lives inside `WorkoutCard` itself, not in `WorkoutsScreen`. Unlike
`activeTab` in the navigation feature, no other component needs to know or change whether one
particular card is expanded, so there's nothing to lift.

**Where it's used:** `src/components/WorkoutCard.jsx` — `const [isExpanded, setIsExpanded] =
useState(false)`, toggled by `onClick={() => setIsExpanded((prev) => !prev)}` on the `<li>`.

**Why:** Each `WorkoutCard` in the list needs its own independent expanded/collapsed state —
expanding one shouldn't affect any other card. Keeping the state local means `WorkoutList` and
`WorkoutsScreen` don't need to track "which card id is currently expanded" at all.

**Interview question:** If you rendered the same list of workouts twice on the same screen (two
separate `<WorkoutList>`s), would expanding a card in one list affect the matching card in the
other? Why or why not?

---

### Event bubbling and `e.stopPropagation()`
**What it is:** A click on a DOM element also fires on every ancestor element that has its own click
handler, in order from innermost to outermost — this is "bubbling." Calling
`event.stopPropagation()` inside a handler stops the event from continuing up to those ancestors.

**Where it's used:** `src/components/WorkoutCard.jsx` — the `<li>` toggles `isExpanded` on click, but
the `<div>` wrapping the Delete button calls `e.stopPropagation()` in its own `onClick`.

**Why:** Without it, clicking Delete would also count as a click on the parent `<li>`, which would
immediately toggle `isExpanded` back to `false` in the same click — collapsing the card at the exact
moment the user tried to delete it.

**Interview question:** If `stopPropagation()` were called on the Delete *button's* `onClick`
instead of on the wrapping `<div>`, would the bug still be fixed? Why might one placement be more
fragile than the other as the markup changes?

---

### `window.confirm()` for a destructive action
**What it is:** A built-in browser function (not a React or app concept) that pops up a native
blocking dialog with OK/Cancel and returns `true`/`false` depending on which the user clicked.

**Where it's used:** `src/components/WorkoutCard.jsx` — `handleDelete` calls
`window.confirm("Delete this workout?")` and only proceeds with the `DELETE` fetch if it returns
`true`.

**Why:** Deleting a workout can't be undone from the UI, so there needs to be a deliberate
confirmation step between "clicked Delete" and "request sent" — `window.confirm` gets that for free
without building a second custom modal just for a yes/no question.

**Interview question:** `window.confirm()` blocks the entire page (including all JavaScript
execution) until the user responds. What's a reason a real production app might avoid it in favor of
a custom modal component, even though it does less work to write?

---

### Using a `Map` to group a flat array by a key
**What it is:** `groupSetsByExercise` walks the flat `sets` array once, and for each set, uses a
`Map` keyed by `exerciseName` to find the group it belongs to (or create one the first time that
name is seen) — turning one flat list into several buckets in a single pass.

**Where it's used:** `src/components/WorkoutCard.jsx`.

**Why:** The backend stores sets as one flat list per workout (`sets: [...]`), but the UI needs them
displayed per-exercise ("Bench: 2 × 10 @ 135 lbs"). A `Map` was used instead of a plain `{}` object
so that the *order exercises first appear in* is guaranteed to match the order they're pushed into
the `groups` array — relying on plain object key order for this would work in modern JS engines but
is a less explicit guarantee.

**Interview question:** What would change about the output of `groupSetsByExercise` if two different
exercises in the same workout happened to have the exact same `exerciseName` string but were entered
as separate, non-adjacent rows in the form?

---

### `crypto.randomUUID()` for stable list keys
**What it is:** A built-in browser function that generates a random unique id string. Each row
object created in `WorkoutForm` gets one of these as its `id` field purely so React has something
stable to use as a `key`.

**Where it's used:** `src/components/WorkoutForm.jsx` — `newRow()` sets `id: crypto.randomUUID()`;
`<ExerciseRow key={row.id} ... />` uses it.

**Why:** Rows can be added and removed in any order. If the array index were used as the `key`
instead, removing the first row would shift every remaining row's index down by one — React would
then think the *content* of each row changed (because the key tied to that position now points at
different data) rather than understanding that one specific row was removed, which can cause inputs
to lose focus or show another row's text briefly.

**Interview question:** Concretely, with three rows and array-index keys, what would you observe in
the browser if you removed the *first* row while the *second* row's exercise-name input was focused
and mid-edit?

---

### Immutable add / update / remove on an array of objects
**What it is:** Three different operations on the same `rows` state, each producing a brand-new
array (and, for updates, a brand-new object for the one row that changed) instead of mutating
anything in place: `[...prev, newRow()]` to add, `prev.filter(row => row.id !== id)` to remove, and
`prev.map(row => row.id === id ? { ...row, [field]: value } : row)` to update one field on one row.

**Where it's used:** `src/components/WorkoutForm.jsx` — `addRow`, `removeRow`, `updateRow`.

**Why:** All three go through `setRows`, which only triggers a re-render when React sees a new array
reference. `updateRow` specifically only replaces the one row object that actually changed — every
other row keeps its original object reference, which is why typing in one `ExerciseRow`'s input
doesn't cause every other row to re-render too.

**Interview question:** If `updateRow` were written as
`prev[prev.findIndex(r => r.id === id)][field] = value; return prev;` instead, would the input still
visually update as you typed? Why or why not?

---

### Transforming UI-shaped state into the API's shape before sending
**What it is:** `rowsToSets` converts `rows` (one entry per exercise, with a `setsCount`) into the
flat array of individual set objects the backend's `WorkoutRequest.sets` actually expects — looping
`setNumber` from `1` to `Number(row.setsCount)` and emitting one object per iteration.

**Where it's used:** `src/components/WorkoutForm.jsx` — called inside `handleSubmit`, right before
`JSON.stringify(...)`.

**Why:** The form's shape ("2 sets × 10 reps @ 135 lbs" as one row) is the natural way for a person
to *enter* a workout, but the backend's `ExerciseSetRequest` has no concept of "sets count" — it
only knows about individual sets, each with its own `setNumber`. Keeping that conversion as one
separate function, rather than inline in `handleSubmit`, makes it something that could be unit
tested on its own, independent of any fetch call.

**Interview question:** If a user set a row's `setsCount` to `0`, what would `rowsToSets` produce for
that row, and what would the resulting `POST` body look like — would the backend accept it, given
`WorkoutRequest`'s `@NotEmpty` on `sets`?

---

## Home dashboard + Profile gating (Groups 6–7)

### Comparing ISO date strings to filter by a date range
**What it is:** Dates from the backend arrive as plain `"yyyy-mm-dd"` strings. Because that format's
character order matches calendar order, plain string comparison operators (`<`, `>=`, etc.) sort and
range-check them correctly — no date-parsing library needed.

**Where it's used:** `src/screens/HomeScreen.jsx` — `getCurrentWeekRange()` computes this Monday and
Sunday as JS `Date` objects, converts each to a `"yyyy-mm-dd"` string with `toIsoDate()`, and
`thisWeeksWorkouts` filters with `w.workoutDate >= start && w.workoutDate <= end`.

**Why:** The task needed "this week's workouts" computed entirely in the frontend from a flat list.
Parsing every `workoutDate` back into a `Date` object just to compare it would work too, but string
comparison is simpler and avoids timezone edge cases that come from re-parsing a date-only string
into a `Date` (which JS treats as UTC midnight).

**Interview question:** Would `w.workoutDate >= start && w.workoutDate <= end` still work correctly
if `workoutDate` were formatted as `"11/3/2026"` (US-style) instead of `"2026-11-03"`? Why or why not?

---

### Early returns to render entirely different top-level views from one component
**What it is:** Instead of one big JSX tree with conditionals sprinkled through it, `App` has several
`if (...) { return (...) }` statements in a row, each returning a complete, self-contained view. Once
one of them fires, none of the code below it runs for that render.

**Where it's used:** `src/App.jsx` — separate early returns for `profileStatus === "loading"`,
`"error"`, `"missing" && !isOnboarding` (WelcomeScreen), and `"missing" && isOnboarding`
(ProfileScreen), before falling through to the normal tabbed app at the bottom.

**Why:** `App` now has five meaningfully different things it could show depending on one async check,
not just a style or highlight difference (compare to `activeTab`, which only changes *which tab*
inside the same shell). Early returns keep each case as a fully separate, readable block rather than
nesting ternaries or booleans inside a single shared return statement.

**Interview question:** What would change about how React re-renders `App` if, instead of early
returns, all five cases were written as one JSX tree with `{condition && <X />}` for each case stacked
on top of each other?

---

### Optional callback props
**What it is:** A callback prop (like `onSaved`) doesn't have to be required. If the parent doesn't
pass it, the prop is simply `undefined`, and the child can check `if (onSaved) onSaved()` before
calling it, instead of calling it unconditionally.

**Where it's used:** `src/screens/ProfileScreen.jsx` — `onSaved` is only passed by `App.jsx` during
onboarding; when `ProfileScreen` is rendered as the ordinary "Profile" tab (via the `SCREENS` lookup
object), nothing passes `onSaved`, and the `if (onSaved)` check skips it.

**Why:** `ProfileScreen` is used in two different situations — as a normal tab, and as the onboarding
step after `WelcomeScreen` — and only one of them needs `App` to be notified when the save finishes.
Making the prop optional let the same component serve both cases without a second, near-duplicate
component.

**Interview question:** What would happen on the normal "Profile" tab (no `onSaved` passed) if the
code called `onSaved()` directly instead of `if (onSaved) onSaved()`?

---

## Form validation, shared errors, and effect cleanup (Group 8a)

### Default values for a destructured "options" parameter
**What it is:** A function can take a second parameter that's an object, destructure it right in the
parameter list, give one of its fields its own default (`includeYear = true`), and give the whole
object a fallback (`= {}`) so the function still works if the caller passes nothing at all for that
parameter.

**Where it's used:** `src/dateUtils.js` —
`function formatFriendlyDate(isoDateString, { includeYear = true } = {})`. Most callers (e.g.
`src/components/MeasurementList.jsx`) just write `formatFriendlyDate(m.measurementDate)` and get the
year by default; `src/components/WeekWorkoutsCard.jsx` is the one place that opts out with
`formatFriendlyDate(workout.workoutDate, { includeYear: false })`.

**Why:** Nearly every date shown in the app should include the year; only "This Week" (always the
current week) shouldn't. One function with an optional flag avoided writing two near-identical
date-formatting functions, and the `= {}` fallback meant the common case didn't have to pass
`{ includeYear: true }` explicitly every time.

**Interview question:** If `formatFriendlyDate` were written as
`function formatFriendlyDate(isoDateString, { includeYear = true })` (no `= {}` on the whole
parameter), what would happen when `MeasurementList.jsx` calls `formatFriendlyDate(m.measurementDate)`
with no second argument?

---

### `fetch()` only rejects on a network failure, not on an HTTP error status
**What it is:** A `fetch()` call's returned promise only rejects (goes to `.catch`) when the request
never got a response at all — offline, DNS failure, connection refused. A `404` or `500` is still a
successful round trip as far as `fetch` is concerned; it resolves normally, and you have to check
`res.ok` yourself to treat it as an error.

**Where it's used:** `src/errorMessages.js` — `describeFetchError(err)` checks
`err instanceof TypeError`, because that's specifically what `fetch` throws for the "never reached
the server" case in every major browser. It's called from every `.catch` in the app, e.g.
`src/App.jsx`, `src/screens/HomeScreen.jsx`, `src/components/MeasurementForm.jsx`.

**Why:** The app already throws its own `Error("Server error: " + res.status)` for non-2xx
responses inside the `.then` chain, and that error also lands in the same `.catch`. Without checking
`instanceof TypeError`, there was no way to show a different, friendlier message specifically for
"the server is unreachable" while leaving the "Server error: 500" wording alone for an actual HTTP
error.

**Interview question:** Besides a genuine network outage, what's another real situation where
`fetch()`'s promise would reject with a `TypeError` rather than resolving with a non-ok `Response`?

---

### The `react-hooks/set-state-in-effect` lint rule
**What it is:** A lint rule that flags calling a state setter synchronously during a `useEffect`'s
execution — including indirectly, by calling a function from inside the effect that itself calls
the setter before any `await`/`.then`/callback boundary.

**Where it's used:** `src/screens/HomeScreen.jsx`, `src/screens/BodyScreen.jsx`, and
`src/screens/WorkoutsScreen.jsx` each used to have a `loadX()` function that called
`setXStatus("loading")` as its first line, called directly from the mount `useEffect`. Each was
split into a `fetchX()` (only calls `setX`/`setXStatus` inside `.then`/`.catch`, after the fetch
promise settles) and a `loadX()` wrapper (sets `"loading"` first, then calls `fetchX()`). The mount
effect now calls `fetchX()` directly; `loadX()` is only called from save/delete handlers.

**Why:** `useState("loading")` already starts each status at `"loading"` — calling
`setXStatus("loading")` again, synchronously, the moment the component mounts was setting state to
a value it already had, forcing an extra render pass for nothing. `loadX()` is still needed for
refetching after a save, where the status really does need to flip from `"ready"` back to
`"loading"` — but that call happens from an event handler, not inside an effect, so the rule doesn't
flag it there.

**Interview question:** Why does the rule only complain about `setState` calls that happen
synchronously inside the effect, and not about the `setWorkouts(data)` call inside `fetchWorkouts`'s
`.then(...)`, even though that call is reached as a direct result of the same effect running?

---

### A component returning `null`
**What it is:** A component is allowed to return `null` instead of JSX. React renders nothing at all
for that component — no empty `<div>`, no DOM node, nothing.

**Where it's used:** `src/components/ErrorMessage.jsx` —
`if (!messages || messages.length === 0) return null;`.

**Why:** Every form renders `<ErrorMessage messages={formErrors} />` unconditionally, even when
there's nothing wrong. Returning `null` means the calling form never has to wrap it in its own
`{formErrors.length > 0 && <ErrorMessage ... />}` check — `ErrorMessage` owns the decision of
whether there's anything to show.

**Interview question:** What would show up in the rendered page, concretely, if `ErrorMessage`
returned `<></>` (an empty fragment) instead of `null` when `messages` is empty? Would a user be
able to tell the difference?

---

### Conditional rendering unmounts a component — it doesn't just hide it
**What it is:** `{isAddOpen && <Modal>...</Modal>}` doesn't toggle the modal's visibility with CSS;
when `isAddOpen` is `false`, React removes `Modal` (and everything inside it) from the tree entirely.
The next time `isAddOpen` becomes `true`, it's a brand-new `Modal` and a brand-new `MeasurementForm`
instance, with all-fresh `useState` values — not the same instance picking back up.

**Where it's used:** `src/screens/BodyScreen.jsx` and `src/screens/WorkoutsScreen.jsx` — the
`{isAddOpen && (<Modal ...><MeasurementForm onSaved={handleSaved} /></Modal>)}` pattern.

**Why:** This came up while chasing a "stale error" bug: closing and reopening the Add popup
already clears any leftover form error and resets every field, for free, with no cleanup code
needed — because the whole form is destroyed and rebuilt, not reused.

**Interview question:** If `Modal` were instead always rendered, with `isAddOpen` only controlling a
CSS class like `display: none`, what specifically would you need to add to `MeasurementForm` to get
back the same "always starts fresh when reopened" behavior?

---

### Clearing related state directly in an event handler, not with a watching `useEffect`
**What it is:** When one piece of state (a field's value) changes, another piece of state (the
error list) needs to be cleared too. That can be done two ways: a `useEffect` that watches the
field values and clears errors as a side effect, or just clearing the errors directly inside the
same `onChange` handler that updates the field.

**Where it's used:** `src/components/MeasurementForm.jsx`, `src/components/WorkoutForm.jsx`, and
`src/screens/ProfileScreen.jsx` — every field's `onChange` calls both its own setter and
`setFormErrors([])` in the same handler.

**Why:** A stale error message ("Weight must be greater than 0.") was staying on screen after the
user fixed the input, because it was only ever cleared on the next submit attempt. Clearing it in
the same handler that updates the field means it disappears the instant the user starts typing, not
on some later event.

**Interview question:** What downside would there be to solving this instead with
`useEffect(() => { setFormErrors([]); }, [bodyWeightLbs, neckIn, waistIn, hipIn])` — watching every
field and clearing errors whenever any of them changes?

---

### `noValidate` to opt out of the browser's native form validation
**What it is:** By default, a `<form>` blocks submission and shows its own built-in popup bubbles
for things like `required` or `min`/`max` violations, before `onSubmit` ever runs. The `noValidate`
attribute turns that off, so `onSubmit` always runs and the app's own validation logic decides what
counts as invalid.

**Where it's used:** `src/components/MeasurementForm.jsx`, `src/components/WorkoutForm.jsx`, and
`src/screens/ProfileScreen.jsx` — `<form onSubmit={handleSubmit} noValidate>`.

**Why:** The app needed every validation message — required fields, positive numbers — to look and
read the same way, via the shared `ErrorMessage` component. The browser's own native validation
popups can't be restyled or reworded to match, so they had to be turned off entirely in favor of the
app's own `validate()` checks.

**Interview question:** The number inputs still keep attributes like `min="0"` even with
`noValidate` set. Do those attributes do anything at all now, and if so, what?

---

## Mobile-first styling pass and the missing CSS import (Group 8b)

### CSS Grid's anonymous grid items
**What it is:** Every form label in this app is written as bare text next to an element, with no
wrapping tag — `<label>Date *<input/></label>` — so there's no element CSS could normally target to
give the text its own width. CSS Grid (and Flexbox) has a rule that any text content sitting
directly inside a grid container gets automatically wrapped in an invisible box so it can still take
part in layout, placed into the grid like any other item.

**Where it's used:** `frontend/src/App.css` — `form label { display: grid; grid-template-columns:
115px 1fr; ... }`. This one rule reshapes every `<label>` in `MeasurementForm.jsx`, `WorkoutForm.jsx`,
`ExerciseRow.jsx`, and `ProfileScreen.jsx` without editing any of their markup.

**Why:** The sketch wanted every label the same width, with inputs lining up in a column. Wrapping
each label's text in a `<span>` across four files would've worked too, but would have meant touching
every form's JSX just to add a styling hook. The grid trick got the same result from one CSS rule.

**Interview question:** Why can't `grid-template-columns: 115px 1fr` be swapped for a plain Flexbox
row (`display: flex`) here and produce the same result — what's different about how Flexbox and Grid
each decide where the second item (the `<input>`) starts?

---

### Side-effect CSS imports in a bundler
**What it is:** In a Vite (or webpack-style) build, a CSS file's rules only reach the browser if some
JS module does a plain `import './file.css'` — an import with no name bound to it, kept purely for
its side effect of registering the stylesheet. A CSS file sitting in `src/`, fully written and
correct, does nothing on its own if nothing imports it.

**Where it's found:** `frontend/src/App.jsx` was missing `import "./App.css"`. Git history shows the
import existed in the original Vite scaffold's `App.jsx`, but got dropped when that file was replaced
wholesale in an early commit (`c359fb4`, "Added profile page") — and nobody re-added it since. Every
rule in `App.css` (cards, the modal, the bottom nav, the form grid above, button styles, the table)
had never actually reached the browser, for the entire project, not just this session's work.

**Why it mattered:** It explained exactly what DevTools showed: only `index.css`'s rules were live
(the one file `main.jsx` does import), plus plain browser defaults — nothing from `App.css` at all.
The fix was a one-line import in `App.jsx`, not a CSS rewrite.

**Interview question:** If `import "./App.css"` had been added to `main.jsx` instead of `App.jsx`,
would the app have looked any different once fixed? What's the actual reasoning behind the convention
of importing a component's own CSS from inside that component's file, rather than importing
everything from the entry point?

---

### Moving which component owns an action, not just lifting state
**What it is:** Group 1's "lifting state up" moved a piece of *state* to a common parent so two
children could share it. This is a related but different move: `Modal` used to render its own
`Cancel` button after `{children}`, so `Cancel` and the form's `Save` button were never DOM siblings —
CSS can't pull an element out of a sibling's subtree to sit next to another sibling. The fix moved
responsibility for rendering (and wiring up) `Cancel` out of the generic `Modal` and into the specific
form components that needed it positioned next to `Save`.

**Where it's used:** `frontend/src/components/Modal.jsx` no longer takes an `onCancel` prop or
renders a button — it only renders a title and `{children}`. `MeasurementForm.jsx` and
`WorkoutForm.jsx` now take `onCancel` as a prop and render their own `Cancel`/`Save` pair inside a
`.form-actions` wrapper. `BodyScreen.jsx` and `WorkoutsScreen.jsx` pass `onCancel={() =>
setIsAddOpen(false)}` straight to the form instead of to `Modal`.

**Why:** `.form-actions { display: flex }` can only lay out elements that are direct siblings in the
DOM. Getting `Cancel` and `Save` into the same flex row required them to actually be siblings, which
meant deciding which component was responsible for rendering `Cancel` — and the form, not the generic
modal shell, was the one that knew where `Save` lived.

**Interview question:** Now that `Modal` no longer renders a `Cancel` button itself, what happens if a
future screen reuses `Modal` to show something other than a form — who is responsible for giving the
user a way to close it, and where would that logic go?

---

### Scoping horizontal scroll to one wrapper instead of the whole page
**What it is:** `overflow-x: auto` on a dedicated wrapper div placed around just the `<table>` lets
that one element scroll sideways on its own, independent of the rest of the page, instead of either
shrinking the table's content indefinitely to force it to fit or letting the entire page scroll
horizontally.

**Where it's used:** `frontend/src/components/MeasurementList.jsx` — `<div
className="table-scroll"><table>...</table></div>`; `.table-scroll { overflow-x: auto; }` in
`App.css`, combined with `white-space: nowrap` on every `th`/`td` so a date can never wrap onto a
second line.

**Why:** The measurement table has five columns of numbers plus a date — on a narrow phone there's no
font size small enough to guarantee that always fits without looking cramped. Letting just that one
element scroll sideways keeps every other part of the Body screen (the cards above it) unaffected.

**Interview question:** If `overflow-x: auto` were applied to `main > section` instead of just this
wrapper div, what would you expect to change about the rest of the Body screen's behavior — not just
the table?
