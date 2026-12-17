package com.manny.fitness.model;

// The two climbing gyms. The database CHECK on climb_sessions.gym allows exactly these names,
// so adding a gym needs a new enum value AND a new migration.
public enum Gym {
    BROOKLINE, SOUTH_BOSTON
}
