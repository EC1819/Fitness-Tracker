# Product strategy: a private journal for lifting and climbing

Last updated Dec 18, 2026. `../DESIGN.md` says how the app looks; this file says what it is for and the rules every feature
follows. If a feature idea breaks a rule here, stop and ask me.

## What the app is

A private training journal for one person who lifts and climbs. Strength and climbing are equal halves: each has its own
tab, its own logger and its own progress views. Claude reads my logs and proposes plan changes, and nothing changes
until I approve it.

- **Who it's for:** me. Single user, no other accounts.
- **My week:** lifting Monday, Thursday and Friday (Marino); climbing Tuesday and Saturday (Brookline or South Boston);
  check-in on Sunday.
- **What it doesn't do:** food logging and daily weigh-ins stay in MacroFactor. I copy the weekly average weight into the
  Sunday check-in.

## Product rules

1. **Private by default.** No feed, followers, likes, comments, public profiles or leaderboards. The only way anything
   leaves the app is a share image I choose to make.
2. **Progress over points.** No XP, levels or points. Rewards are real things: PRs, sends, flashes, milestones I can
   point to.
3. **Compete with yourself.** Every comparison is against my own past: last time's sets, my best set, my hardest send.
4. **Consistency without punishment.** Goals are weekly, never daily. Planned rest days, deload weeks and gym problems
   (machine busy, wall closed) never count as failure.
5. **Logging must be fast.** A set takes one tap when nothing changed; a climb takes about three taps between attempts.
6. **Honest logs.** The log records what really happened: swaps, skips with a reason, notes. Plans change all the time,
   so the app treats that as normal.
7. **Claude proposes, I decide.** Claude never edits the plan. Every change is a `plan_changes` row I approve or reject.
   Claude's words are always purple. Claude quotes my notes and describes patterns ("You tagged wrist pain on 2 of your
   last 3 pressing sessions"), never causes or diagnoses.
8. **Pain is information, not a score.** Pain tags are neutral (never red) and have no severity scale. A pain tag can
   only make Claude hold or lower the load on that exercise, never raise it. When a workout has one, the Finish sheet
   shows a fixed safety line.
9. **Bodyweight is never a game.** It appears only as a weekly-average trend in neutral words ("0.4 lb less than last
   week"), with no red or green and no goals, badges or quests tied to it.
10. **Computed, not stored.** Streaks, milestones, project totals and season recaps are calculated from workouts,
    climbs and check-ins. Nothing is stored as points, so the history can't drift out of sync.

## Navigation

Today · Strength · Climbing · Progress, plus a profile behind the avatar on Today.

| Tab | What it holds |
|---|---|
| Today | Today's session and its Start or Log button, this week's progress, Claude's waiting proposals, what's coming up |
| Strength | The workout logger and lifting history; later, editing the plan and each exercise's alternatives |
| Climbing | Log a session, overview, grade pyramid, recent sessions; later, climbing projects |
| Progress | Weekly check-in, bodyweight trend, measurements, personal records; later, milestones and season recaps |

## Logging rules

### Swapping and skipping exercises

- **Replace** is in each exercise's "⋯" menu. It keeps the slot's place and target and is for this workout only.
- **On Finish**, each swap asks: "This time only" (default) or "Make it my plan". Making it the plan saves the day through
  the normal plan endpoint, which records an approved change by me. The app never rewrites the plan silently.
- **Reasons:** Equipment busy, Equipment unavailable, Pain, Preference, Other. One tap, optional.
- **Skip** is for planned exercises. Only exercises I added myself can be removed, so the plan history stays honest.
- **Records follow what I actually did.** PRs and estimated 1RM belong to the exercise performed. A substitute can earn
  its own PR; a dumbbell set never counts toward a barbell record.
- **The planned exercise waits.** When it's swapped out, its next target repeats instead of going up. That isn't a
  failure.
- **Planned vs done counts slots, not names.** Same exercise = done. Substitute = "done · substituted". Skipped for an
  equipment reason = no penalty.
- **Claude and swaps.** Claude ignores one-off "Equipment busy" swaps. If the same slot gets the same substitute in about
  3 of the last 4 sessions, Claude may propose making it the plan or adding it as an alternative.
- **Notes stay with the slot.** A note typed on an exercise moves with the slot when it's replaced. A pinned note stays
  with the exercise name.

### Notes and tags

| Level | What it is | Where it shows |
|---|---|---|
| Workout note | Free text about the whole session | Finish sheet; workout history |
| Exercise note + tags | Today's note on one exercise, plus one-tap tags | That exercise's "Last time" line next session |
| Pinned note | A standing cue ("Seat 4, pins at 6") | Every time the exercise appears |

- **Tags:** Wrist wraps, Belt, Straps, Sleeves, Chalk, Felt strong, Felt off, Pain. Pain asks for a body area (wrist,
  elbow, shoulder, low back, knee, finger, other).
- **Not doing:** notes on single sets, RPE (RIR is already logged), pain severity scores.

### Climbing

- **`attempts` counts the sending attempt.** Sent on attempt 3 means attempts = 3.
- **Flash** = sent on attempt 1. It's derived, never a separate field. **Send** = sent after more tries.
- **Projects (later)** get a name, gym, wall, hold colour and grade. Their totals (attempts, sessions worked, first try,
  send date) are calculated from logged climbs, never stored twice. When the gym resets a wall, I archive the project
  as "Reset" instead of deleting it.

## Roadmap

| When | What |
|---|---|
| Done (Sessions 1–4) | Design tokens, UI primitives, Today screen, workout logger with rest timer, drafts and PR detection |
| Before Dec 27 | Climbing tab and log sheet, Progress with check-ins, proposal review, exercise swaps and notes, real plan loaded, deploy |
| January | Progress and history views, climbing projects, user-chosen weekly quests, personal milestones |
| Later | 4-, 6- or 8-week training seasons with a recap at the end |

Quests are picked by me each week (for example "3 lifting sessions and 2 climbing sessions" or "try my project twice").
Nothing is built until its data is real: no placeholder badges, fake quests or sample charts.

## Why this shape: evidence (checked Dec 18, 2026)

- **Plans change constantly.** Fitbod's 2026 State of Strength report found that 31.8% of the 111.6 million exercises
  it recommended were never logged. Swapping has to be a two-tap action, not an edge case. *(Figure via Fitbod's own
  blog, not the report itself.)*
- **The market agrees on swaps.** Hevy, Fitbod, Boostcamp and Stronglifts all put Replace in a per-exercise menu.
  Hevy and Boostcamp then ask whether the change is for this workout or for future ones too.
- **Notes resurface.** Hevy (October 2026) and Strong both split session notes from pinned notes that come back the
  next time you do the exercise. A Strong user review warns that replacing an exercise erased its notes, which is the
  bug this app avoids.
- **Points alone barely move behaviour.** Nishi et al. (2024, *eClinicalMedicine*) pooled 36 randomized trials with
  10,079 people. Gamified apps beat non-gamified ones by trivial amounts on steps, BMI and body weight, and small
  amounts on body fat and waist. That is "trivial to small", not "modest".
- **What habit apps actually use.** Zhu et al. (2024, *JMIR*) reviewed 41 physical-activity habit studies. The most
  common techniques were prompts or cues (33 of 41), goal setting (27) and self-monitoring (25).
- **Game mechanics start habits; autonomy keeps them.** In a five-week qualitative study of 12 UK university students
  (Sami & Matcham, 2026), game mechanics and reminders helped early on, and a sense of choice and competence mattered
  later. It's a small study, but it supports user-chosen quests over points.
- **Associations, not causes.** WHOOP's Journal frames its behaviour findings as associations in your own data, not
  causes. Claude's insights follow the same rule.
- **Climbing apps.** KAYA's Smart Logbook (July 29, 2026) suggests sessions from your history and readiness, says it is
  not a coach, and lets you turn AI summaries off. KAYA's workload counts an attempt as 80% of a send at that grade.
  Crimpd reports more than 10 million workouts logged.

**Claims checked and not used:** the claim that badges and leaderboards give only short-lived engagement (not found in
the cited 2025 review by Chen, Carl & Hinz); and "WHOOP Behavior Insights launched in December 2026" (it appeared around
July 2026).

## Sources

- [Fitbod: modifying workouts and the State of Strength figures](https://fitbod.me/blog/modify-workouts-around-an-injury/)
- [Hevy October 2026 community update (notes)](https://www.hevyapp.com/community-updates/october-26/)
- [Strong: about notes](https://help.strongapp.io/article/134-about-notes)
- [Boostcamp: swap exercises](https://www.boostcamp.app/features/swap-exercises)
- [Zhu et al. 2024, JMIR 26:e54375](https://www.jmir.org/2024/1/e54375)
- [Sami & Matcham 2026, Journal of Technology in Behavioral Science](https://link.springer.com/article/10.1007/s41347-026-00707-2)
- Nishi SK et al. 2024, *eClinicalMedicine* 76:102798
- [WHOOP Journal](https://www.whoop.com/us/en/thelocker/the-whoop-journal/)
- [KAYA Smart Logbook announcement](https://blog.kayaclimb.com/introducing-the-kaya-smart-logbook-climb-smarter-and-train-better/)
- [KAYA workload](https://kayaclimb.com/blog/workload)
- [Crimpd](https://www.crimpd.com/)
