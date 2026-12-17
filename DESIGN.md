# DESIGN.md: Fitness Tracker design system

Read this file before any frontend change. If a change would break a rule here, stop and ask.

## Direction in one paragraph

An iOS-native, list-first app, used on an iPhone 16 Pro Max in the gym. It has a black canvas with neutral charcoal grouped surfaces. One blue marks everything you can tap and all lifting data. Purple appears only where Claude speaks, amber only for climbing. Each screen gets at most one emphasized surface (a card), and everything else is inset grouped lists. Hierarchy comes from type size, weight and three text greys, not from boxes, borders or shadows.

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
- **Tab bar.** Four tabs: Today · Training · Progress · Body. 49px plus the bottom safe area, on `--material-bar` with `backdrop-filter: blur(20px) saturate(180%)`. Icons are 24px: regular weight in `--text-2` when unselected, fill weight in `--blue-500` when selected. Labels in caption2.
- **Profile.** Opens from a round avatar button at the top-right of Today.
- **Large title.** 34px bold. It collapses to a 17px semibold inline title when scrolled. Back is a chevron plus the previous screen's title.
- **Screen changes.** Push and pop with the View Transitions API (240ms), mirrored into `history.pushState` so the back gesture works. No router library: a `useNavStack` hook (a `useReducer` stack per tab).
- **Sheets.** The native `<dialog>`, sliding up, with 20px top corners. A medium height for quick entry (log a climb, add a measurement); full height for the active workout.
- **Segmented control.** 32px tall, `--surface-3` track. Used for date ranges (1M / 3M / 6M / 1Y) and Lifts / Climbs.

**Charts.** Hand-rolled SVG, no chart library.
1. The header always states the metric, unit and range: "Bench press · est. 1RM (lb) · last 3 months".
2. At most 3 horizontal gridlines in `--separator`. Y labels in caption `--text-2`. 3–4 x-axis date ticks ("Oct 6").
3. One series, in `--lift` or `--climb`. A dot marks each real session, and lines join real points only, with no smoothing.
4. Bodyweight: daily dots in `--text-3`, 7-day average line in `--blue-500`. Weight is never celebrated: no PRs, badges, green or red.
5. Fewer than 2 points renders an `EmptyState` ("Log one more session to see a trend").
6. Tapping a point shows its date, value and set detail.
7. Every `<svg>` chart gets an `aria-label` summary ("Rose from 185 to 205 lb over 12 weeks").

**Climbing grade pyramid.** Horizontal bars per V-grade, hardest at the top, width proportional to sends. Flashes are solid `--climb`; other sends use `--climb-tint` with an amber outline. The count sits at the right in tabular numerals.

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

- **Today.** Large title "Today" with the date; avatar at the top-right. One card: today's session with its planned exercises as compact rows and a filled "Start workout". On a rest day the card says so. Below it, a "This week" list: weeks on plan and passes banked, lifts and sets planned vs done, climbing sessions. A purple-dot row "Claude has N proposals" appears only when some are pending. On Sunday, check-in and recap rows. No stats or charts.
- **Active workout.** A full-height sheet with an elapsed timer and a plain "Finish". Each exercise has a title3 name, a target line in `--text-2`, and a set table: Set · Previous · lb · Reps · RIR · ✓. Tapping Previous copies it into the set. Inputs use `inputmode="decimal"` or `"numeric"` with 44px cells. Tapping ✓ tints the row `--success`, starts the rest timer bar, and checks for a PR (`--pr` trophy plus "PR · 205 × 6"). Swiping the sheet down collapses it to a 56px bar above the tab bar.
- **Workout summary.** Duration, sets and volume in one row; PRs; planned vs done; Share builds a 1080×1920 card.
- **Training.** Segmented Lifts / Climbs. History grouped by week under sticky headers. Row = name, date, then duration · sets · PRs.
- **Body.** Bodyweight chart, latest measurements, and a check-in sheet that shows week-over-week change as neutral text.
- **Climbing.** A log sheet with grade chips, an attempts stepper and Sent / Flash. The pyramid plus hardest send per session (with a best-so-far step line) live under Progress.
- **Sunday recap.** Full-screen pages that advance on tap: week → lifts → climbing → check-in → Claude's proposals (purple, Approve filled / Reject plain).
- **Progress.** List of exercises → detail with a range control, an est. 1RM / best-set chart and a records list.
- **Profile.** Plain iOS Settings-style lists: units, rest timer default, theme, log out.
