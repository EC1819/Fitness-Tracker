-- Expand step: new structures next to the old ones. Nothing is dropped or renamed.

-- 1. One row per exercise in a workout: done or skipped.
CREATE TABLE workout_exercises (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workout_id BIGINT NOT NULL REFERENCES workouts(id) ON DELETE CASCADE,
    position SMALLINT NOT NULL CHECK (position > 0),
    exercise_name VARCHAR(100) NOT NULL,
    -- The slot it fills. Every plan edit replaces the planned_exercises rows, which clears this link,
    -- so the slot's name on that day is kept as text too.
    planned_exercise_id BIGINT REFERENCES planned_exercises(id) ON DELETE SET NULL,
    planned_exercise_name VARCHAR(100),
    status VARCHAR(10) NOT NULL DEFAULT 'DONE' CHECK (status IN ('DONE', 'SKIPPED')),
    change_reason VARCHAR(30) CHECK (change_reason IN
        ('EQUIPMENT_BUSY', 'EQUIPMENT_UNAVAILABLE', 'PAIN', 'PREFERENCE', 'OTHER')),
    note TEXT,
    tags TEXT[] NOT NULL DEFAULT '{}' CHECK (tags <@ ARRAY[
        'wrist_wraps', 'belt', 'straps', 'sleeves', 'chalk', 'felt_strong', 'felt_off',
        'pain:wrist', 'pain:elbow', 'pain:shoulder', 'pain:low_back', 'pain:knee',
        'pain:finger', 'pain:other']::TEXT[]),
    UNIQUE (workout_id, position)
);

CREATE INDEX idx_workout_exercises_planned_exercise_id ON workout_exercises(planned_exercise_id);

-- Finds an exercise's notes by name, ignoring case and extra spaces. Rows with nothing to show are left out.
CREATE INDEX idx_workout_exercises_noted_name
    ON workout_exercises (lower(btrim(regexp_replace(exercise_name, '\s+', ' ', 'g'))))
    WHERE note ~ '\S' OR tags <> '{}';

-- 2. Link each set to its exercise. Nullable for now; NOT NULL in a later migration.
ALTER TABLE exercise_sets
    ADD COLUMN workout_exercise_id BIGINT REFERENCES workout_exercises(id) ON DELETE CASCADE;

-- 3a. Backfill: one exercise per workout and name, in the order each name first appears.
-- set_number restarts at 1 for every exercise, so the lowest set id breaks the tie (ids go up in the order logged).
INSERT INTO workout_exercises (workout_id, position, exercise_name, status, tags)
SELECT s.workout_id,
       ROW_NUMBER() OVER (PARTITION BY s.workout_id
                          ORDER BY MIN(s.set_number), MIN(s.id)),
       s.exercise_name,
       'DONE',
       '{}'
FROM exercise_sets s
GROUP BY s.workout_id, s.exercise_name;

-- 3b. Point every set at its exercise: same workout and same name.
UPDATE exercise_sets s
SET workout_exercise_id = we.id
FROM workout_exercises we
WHERE we.workout_id = s.workout_id
  AND we.exercise_name = s.exercise_name;

-- 3c. If any set was missed, stop. Flyway then undoes all of V4.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM exercise_sets WHERE workout_exercise_id IS NULL) THEN
        RAISE EXCEPTION 'Backfill left sets without an exercise';
    END IF;
END $$;

CREATE INDEX idx_exercise_sets_workout_exercise_id ON exercise_sets(workout_exercise_id);

-- 4. Standing cues, one per exercise name. exercise_key is the name trimmed, single-spaced and lowercased.
CREATE TABLE exercise_pinned_notes (
    exercise_key TEXT PRIMARY KEY,
    exercise_name VARCHAR(100) NOT NULL,
    note TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 5. Other exercises that fit a slot.
ALTER TABLE planned_exercises
    ADD COLUMN alternatives TEXT[] NOT NULL DEFAULT '{}';

-- 6. Real times, and the phone's own id for safe retries. The CHECK passes when either time is NULL.
ALTER TABLE workouts
    ADD COLUMN started_at TIMESTAMPTZ,
    ADD COLUMN finished_at TIMESTAMPTZ,
    ADD COLUMN client_id UUID UNIQUE,
    ADD CONSTRAINT workouts_finished_after_started CHECK (finished_at >= started_at);
