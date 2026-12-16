CREATE TABLE program_days (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    day_of_week INT NOT NULL UNIQUE CHECK (day_of_week BETWEEN 1 AND 7),
    session_type VARCHAR(10) NOT NULL CHECK (session_type IN ('LIFT', 'CLIMB', 'REST')),
    name VARCHAR(100) NOT NULL,
    location VARCHAR(100),
    start_time TIME
);

CREATE TABLE planned_exercises (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    program_day_id BIGINT NOT NULL REFERENCES program_days(id) ON DELETE CASCADE,
    position INT NOT NULL CHECK (position > 0),
    exercise_name VARCHAR(100) NOT NULL,
    sets INT NOT NULL CHECK (sets > 0),
    rep_min INT NOT NULL CHECK (rep_min > 0),
    rep_max INT NOT NULL,
    rir_min INT NOT NULL CHECK (rir_min >= 0),
    rir_max INT NOT NULL,
    start_weight_lbs NUMERIC(6,2) CHECK (start_weight_lbs >= 0),
    CHECK (rep_max >= rep_min),
    CHECK (rir_max >= rir_min),
    UNIQUE (program_day_id, position)
);

ALTER TABLE workouts
    ADD COLUMN program_day_id BIGINT REFERENCES program_days(id) ON DELETE SET NULL;

CREATE INDEX idx_workouts_program_day_id ON workouts(program_day_id);

ALTER TABLE exercise_sets
    ADD COLUMN reps_left INT CHECK (reps_left >= 0);

CREATE TABLE climb_sessions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_date DATE NOT NULL,
    gym VARCHAR(20) NOT NULL CHECK (gym IN ('BROOKLINE', 'SOUTH_BOSTON')),
    duration_minutes INT CHECK (duration_minutes > 0),
    notes TEXT
);

CREATE TABLE climbs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    climb_session_id BIGINT NOT NULL REFERENCES climb_sessions(id) ON DELETE CASCADE,
    grade INT NOT NULL CHECK (grade BETWEEN -1 AND 17),
    attempts INT NOT NULL CHECK (attempts >= 1),
    sent BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX idx_climbs_climb_session_id ON climbs(climb_session_id);

CREATE TABLE weekly_checkins (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    week_start DATE NOT NULL UNIQUE CHECK (EXTRACT(ISODOW FROM week_start) = 1),
    average_weight_lbs NUMERIC(5,2) CHECK (average_weight_lbs > 0),
    waist_inches NUMERIC(5,2) CHECK (waist_inches > 0),
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- program_day_id is nullable with ON DELETE SET NULL so change history survives deleting a program day.
CREATE TABLE plan_changes (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    program_day_id BIGINT REFERENCES program_days(id) ON DELETE SET NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'PROPOSED' CHECK (status IN ('PROPOSED', 'APPROVED', 'REJECTED')),
    proposed_by VARCHAR(10) NOT NULL CHECK (proposed_by IN ('ME', 'CLAUDE')),
    previous_plan JSONB,
    new_plan JSONB NOT NULL,
    change_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    decided_at TIMESTAMPTZ
);
