# DESIGN.md: Fitness Tracker design system

Read this file before any frontend change. If a change would break a rule here, stop and ask.

## Direction in one paragraph

A private training journal for people who lift and climb, built as an iOS-native, list-first app and used on an iPhone 16 Pro Max in the gym. Product decisions (what we build and why) live in `docs/product-strategy.md`; this file covers how it looks. It has a black canvas with neutral charcoal grouped surfaces. One blue marks everything you can tap and all lifting data. Purple appears only where Claude speaks, amber only for climbing. Each screen gets at most one emphasized surface (a card), and everything else is inset grouped lists. Hierarchy comes from type size, weight and three text greys, not from boxes, borders or shadows.

## Banned (these make the UI look AI-generated)

- Gradients of any kind, including gradient text. No glow and no colored shadows.
- Glass or blur anywhere except the tab bar.
- A card for every section, or a card inside a card.
- Stat tiles or charts on the Today screen. Stats belong on Progress and the workout summary.
- Mock or sample chart data, even in development. A chart with fewer than 2 real points shows an empty state.
- Fonts other than the system stack (no Inter, Roboto or Google Fonts).
- Indigo or violet as an accent. Purple means Claude only.
- Emoji in the UI. Title Case labels: use sentence case ("Start workout").
- Decorative icons, illustrations or numbering ("01 / 02").
- New npm dependencies without asking me first.
- Tailwind, and component kits built on it (shadcn/ui, Preline, Origin UI / coss ui, TailAdmin). Read them for ideas only; this app styles with tokens and plain CSS.
- Copying code from GPL projects such as Skulpt. Borrow ideas and flows, never source.
- Points, XP, levels, daily streaks, leaderboards, or any reward for bodyweight change.
- Red or green to judge bodyweight, or red for a pain tag.

## Tokens (`src/styles/tokens.css`)

```css
:root {
  color-scheme: dark;

  /* Surfaces: neutral, never blue-tinted */
  --bg: #000000;
  --surface-1: #1C1C1E;  /* grouped lists, the one emphasized card */
  --surface-2: #2C2C2E;  /* inputs, pressed rows, groups inside sheets */
  --surface-3: #3A3A3C;  /* segmented track, steppers, skeleton highlight */
  --separator: rgba(84, 84, 88, 0.6);
  --separator-opaque: #38383A;
  --material-bar: rgba(22, 22, 24, 0.82); /* tab bar only, with blur */
  --scrim: rgba(0, 0, 0, 0.5); /* dims the page behind a sheet */

  /* Text */
  --text-1: #FFFFFF;
  --text-2: #8E8E93;     /* secondary; 5.2:1 on surface-1 */
  --text-3: #636366;     /* disabled and placeholder ONLY, never information */

  /* Blue: the only accent */
  --blue-300: #409CFF;   /* text on tinted fills */
  --blue-500: #0A84FF;   /* links, icons, chart lines, selected tab */
  --blue-600: #0A6FDB;   /* filled button background (white label 4.9:1) */
  --blue-700: #095DB8;   /* filled button pressed */
  --blue-tint: rgba(10, 132, 255, 0.16);
  --on-accent: #FFFFFF;  /* label on a filled button, in both themes */

  /* Semantics: one meaning each */
  --lift: var(--blue-500);
  --climb: #FF9F0A;
  --climb-tint: rgba(255, 159, 10, 0.16);
  --claude: #C084FC;     /* proposals, recap, AI notes only */
  --claude-tint: rgba(192, 132, 252, 0.14);
  --success: #30D158;    /* completed set, on plan */
  --pr: #FFD60A;         /* PR glyph only, always with icon + label */
  --danger: #FF453A;

  /* Type: SF Pro through the system stack; weights 400 / 600 / 700 only */
  --font: -apple-system, BlinkMacSystemFont, "SF Pro Text", system-ui, sans-serif;
  --font-rounded: ui-rounded, -apple-system, system-ui, sans-serif; /* big timer and summary numerals only */
  --t-large:    700 34px/41px var(--font);
  --t-title1:   700 28px/34px var(--font);
  --t-title2:   700 22px/28px var(--font);
  --t-title3:   600 20px/25px var(--font);
  --t-headline: 600 17px/22px var(--font);
  --t-body:     400 17px/22px var(--font);
  --t-callout:  400 16px/21px var(--font);
  --t-subhead:  400 15px/20px var(--font);
  --t-footnote: 400 13px/18px var(--font);
  --t-caption:  400 12px/16px var(--font);
  --t-caption2: 400 11px/13px var(--font);

  /* Spacing: 4-px grid */
  --s-1: 4px; --s-2: 8px; --s-3: 12px; --s-4: 16px; --s-5: 20px;
  --s-6: 24px; --s-8: 32px; --s-10: 40px;
  --margin: 20px;   /* screen side margin */
  --row-min: 44px;  /* minimum touch target and list row height */

  /* Radii: three only */
  --r-sm: 8px;   /* inputs, chips, segmented thumb */
  --r-md: 12px;  /* grouped lists, the emphasized card, buttons */
  --r-lg: 20px;  /* sheet top corners */

  /* Chrome */
  --nav-h: 44px;
  --tab-h: 49px; /* plus env(safe-area-inset-bottom) */
  --safe-top: env(safe-area-inset-top, 0px);
  --safe-bottom: env(safe-area-inset-bottom, 0px);

  /* Motion */
  --dur-press: 100ms;
  --dur-fast: 160ms;
  --dur-base: 240ms;
  --dur-sheet: 380ms;
  --ease-standard: cubic-bezier(0.2, 0, 0, 1);
  --ease-sheet: cubic-bezier(0.32, 0.72, 0, 1);
}

@media (prefers-reduced-motion: reduce) {
  :root { --dur-fast: 0ms; --dur-base: 0ms; --dur-sheet: 0ms; }
}
```

Dark is the default. The existing light theme stays as a `[data-theme='light']` block that remaps the same token names.

## Rules

**Surfaces and depth.** No shadows on dark surfaces. Depth comes only from the ramp bg → surface-1 → surface-2. The tab bar is the only blurred material.

**Numbers.** `font-variant-numeric: tabular-nums` on every table, timer and stat. In tables, numbers are right-aligned or centered and the unit goes in the column header ("lb"), not in every cell. `--font-rounded` is allowed only for large timer and summary numerals.

**Labels.** Sentence case everywhere. Section headers above grouped lists: footnote size, `--text-2`, uppercase allowed, 0.02em tracking, 16px from the list's leading edge.

**Lists vs cards.** The default is `ListGroup` (surface-1, `--r-md`, hairline separators inset 16px from the leading edge) holding `ListRow`s (min 44px; optional leading icon; title in body or headline; subtitle in footnote `--text-2`; trailing value in `--text-2`, plus a chevron when the row navigates). A `Card` is allowed only for one unit you act on as a whole: the Today plan, the active exercise block, the share card. Never more than one emphasized card per screen.

**Buttons.** One height system: large 50px, regular 44px, small 32px (hit area padded to 44px).

| Variant | Background | Label | Use |
|---|---|---|---|
| Filled | `--blue-600`, pressed `--blue-700` | white, headline | At most one per screen ("Start workout", "Finish") |
| Tinted | `--blue-tint` | `--blue-300` | Secondary ("Add set", "Log climb") |
| Plain | none | `--blue-500` | Nav bar actions, inline links |
| Destructive | `rgba(255,69,58,0.16)` or none | `--danger` | Only inside a confirm sheet |

Pressed: darker step or opacity 0.7, plus `scale(0.98)` over `--dur-press`. Disabled: `--surface-2` background with a `--text-3` label, never faded blue.

**Navigation.**
- **Tab bar.** Four tabs: Today · Strength · Climbing · Progress. Strength and climbing get equal weight. Body measurements and weekly check-ins live under Progress. 49px plus the bottom safe area, on `--material-bar` with `backdrop-filter: blur(20px) saturate(180%)`. Icons are 24px: regular weight in `--text-2` when unselected, fill weight in `--blue-500` when selected. Labels in caption2.
- **Profile.** Opens from a round avatar button at the top-right of Today.
- **Large title.** 34px bold. It collapses to a 17px semibold inline title when scrolled. Back is a chevron plus the previous screen's title.
- **Screen changes.** Push and pop with the View Transitions API (240ms), mirrored into `history.pushState` so the back gesture works. No router library: a `useNavStack` hook (a `useReducer` stack per tab).
- **Sheets.** The native `<dialog>`, sliding up, with 20px top corners. A medium height for quick entry (add a measurement, the weekly check-in, the exercise ⋯ menu); full height for the active workout, the climbing log, Replace exercise and Finish.
- **Segmented control.** 32px tall, `--surface-3` track. Used for date ranges (1M / 3M / 6M / 1Y), the gym and Sent / Not yet on the climbing log, This week / Last week on the check-in, and This time only / Make it my plan on Finish.

**Charts.** Hand-rolled SVG, no chart library.
1. The header always states the metric, unit and range: "Bench press · est. 1RM (lb) · last 3 months".
2. At most 3 horizontal gridlines in `--separator`. Y labels in caption `--text-2`. 3–4 x-axis date ticks ("Oct 6").
3. One series, in `--lift` or `--climb`. A dot marks each real session, and lines join real points only, with no smoothing.
4. Bodyweight: daily dots in `--text-3`, 7-day average line in `--blue-500`. Weight is never celebrated: no PRs, badges, green or red.
5. Fewer than 2 points renders an `EmptyState` ("Log one more session to see a trend").
6. Tapping a point shows its date, value and set detail.
7. Every `<svg>` chart gets an `aria-label` summary ("Rose from 185 to 205 lb over 12 weeks").

**Climbing grade pyramid.** Horizontal bars per V-grade, hardest at the top, width proportional to sends. Flashes are solid `--climb`; other sends use `--climb-tint` with an amber outline. The count sits at the right in tabular numerals. A grade you've tried but not sent shows "No sends yet · N tries" in `--text-2`, not an empty bar.

**Notes and tags.**
- **Exercise tags.** Small neutral capsules, 32px tall (hit area 44px): transparent with a `--separator-opaque` border when off, `--surface-3` fill with a check when on. A fixed vocabulary: Wrist wraps · Belt · Straps · Sleeves · Chalk · Felt strong · Felt off · Pain. Pain then asks for a body area (wrist, elbow, shoulder, low back, knee, finger, other). Pain is neutral like every other tag: never red, no severity score.
- **Pinned note.** A cue that shows every time an exercise appears ("Seat 4, pins at 6"): a pin glyph and `--text-2` text under the target line. No yellow or amber, which belong to PRs and climbing.
- **Last time.** One footnote line under the pinned note: "**Last time** · Jan 4 · Straps · 'right elbow fine'". It shows the most recent session's tags and note for that exercise.
- **Workout note.** A free-text field on the Finish sheet, saved to the workout.

**Swapped and skipped exercises.**
- **Swapped.** The exercise shows its new name, with a `--text-2` line under it: swap glyph + "Replaces Chest-supported row · Equipment busy". No colour change.
- **Skipped.** The block collapses to one `--surface-1` row in `--text-2`: skip glyph, the name, "Skipped · Equipment unavailable", and a plain "Undo". Never green, never red.
- **Replace picker.** "Your alternatives" (from the plan) and "Recent" are neutral. Claude's suggestions sit in their own section with a purple header and dot; purple goes nowhere else in the picker.
- **Reasons.** One-tap chips: Equipment busy · Unavailable · Pain · Preference · Other. The selected chip uses `--blue-tint` with `--blue-300` text.
- **Pain safety line.** When a finished workout has a Pain tag, the Finish sheet shows this static text in a neutral row with an info glyph: "You tagged pain on [exercise]. If it's sharp, getting worse, or doesn't go away, stop that exercise and check with a qualified health professional." Never generated by Claude, never a diagnosis.

**States.**
- **Loading.** Skeleton rows the same height as real rows, on `--surface-2`. Show them only after 150ms, so fast loads don't flash.
- **Empty.** A 32px icon in `--text-3`, one sentence and one tinted button.
- **Error.** An inline row inside the list: a `--danger` icon, a plain message and a plain "Retry" button.
- **Saving.** Optimistic: a set's ✓ shows at once and reverts with an inline error if the request fails.

**Icons.** About 20 inline SVGs from Phosphor (MIT), regular and fill weights, in `src/ui/Icon.jsx` with the license notice kept. Copy only the icons in use; don't install the package. SF Symbols can't be used on the web.

## Architecture

```
src/
  api.js                 unchanged (apiFetch + JWT)
  styles/ tokens.css base.css
  ui/        primitives: props only, never call the API
    Button IconButton Icon ListGroup ListRow SectionHeader Card Stat
    NavBar TabBar Sheet SegmentedControl NumberField Stepper Toggle
    ProgressRing EmptyState Skeleton InlineError
    charts/ scale.js LineChart BarChart Sparkline HBarChart
  features/  domain components built from ui/
    workout/ plan/ climbing/ body/ claude/
  hooks/ useApi.js useNavStack.js
  screens/
  dev/Kitchen.jsx        every primitive on one page, opened with ?kitchen=1
```

One CSS file per component, with class names prefixed by the component name (`.list-row__title`). Screens and features fetch data only through hooks that call the existing `apiFetch`. No endpoint, payload or auth logic changes.

## Screens (target layouts)

- **Today.** Large title "Today" with the date; avatar at the top-right. One card: today's session with its planned exercises as compact rows and a filled "Start workout". On a climbing day the card's button is "Log climbing session"; on a rest day the card says so. Below it, a "This week" list: weeks on plan and passes banked, lifts and sets planned vs done, climbing sessions. A purple-dot row "Claude has N proposals" appears only when some are pending. On Sunday, check-in and recap rows. No stats or charts.
- **Active workout.** A full-height sheet with an elapsed timer and a plain "Finish". Each exercise has a title3 name, a target line in `--text-2`, and a set table: Set · Previous · lb · Reps · RIR · ✓. Tapping Previous copies it into the set. Inputs use `inputmode="decimal"` or `"numeric"` with 44px cells. Tapping ✓ tints the row `--success`, starts the rest timer bar, and checks for a PR (`--pr` trophy plus "PR · 205 × 6"). Swiping the sheet down collapses it to a 56px bar above the tab bar.
  - **Under each exercise name:** the swap line (if swapped), the target line, the pinned note, the "Last time" line, then the tag capsules, then the set table.
  - **The "⋯" button** on each exercise opens an options sheet: Replace exercise · Skip exercise · Add note · Edit pinned note · Move up · Move down. Planned exercises can be skipped but not removed; exercises you added yourself can also be removed.
  - **Replace** opens a full-height picker: search, "Your alternatives", "Suggested by Claude" (purple), "Recent", then the reason chips and a filled "Replace with …". It keeps the slot's position and planned target; Previous comes from the new exercise's own history.
- **Finish sheet.** Title and duration; one row of sets / PRs / skipped; "Changes today" with a This time only / Make it my plan segmented control for each swap (default: This time only); a Notes field; the pain safety line when needed; filled "Save workout" and a red plain "Discard workout".
- **Workout summary.** Duration, sets and volume in one row; PRs; planned vs done; Share builds a 1080×1920 card.
- **Strength.** The training tab for lifting: history grouped by week under sticky headers (row = name, date, then duration · sets · PRs), manual logging, and, later, plan editing with alternatives per exercise.
- **Climbing.** Large title, a filled "Log climbing session", then three sections: an overview list (hardest send, sends of climbs, flashes, sessions), the grade pyramid (all time), and recent sessions (date · gym, then climbs · sends · flashes, hardest send in amber). The log sheet has date, a gym segmented control, optional duration and notes, a 5-column grade grid (VB–V8, then "More grades"), an attempts stepper, a Sent / Not yet control, an "Add V3 · 2 tries · Sent" button that resets attempts to 1 but keeps the grade, and the session's list with remove buttons. Flash means sent on the first attempt; it is derived, never a separate field.
- **Sunday recap.** Full-screen pages that advance on tap: week → lifts → climbing → check-in → Claude's proposals (purple, Approve filled / Reject plain).
- **Progress.** Large title, a "Weekly check-in" row (opens the check-in sheet; week-over-week change in neutral text), the bodyweight weekly-average chart, latest measurements (the old Body screen), and personal records (best set and est. 1RM per exercise). Later: exercise detail with a range control and chart, climbing progress, milestones and season history.
- **Profile.** Plain iOS Settings-style lists: units, rest timer default, theme, log out.
