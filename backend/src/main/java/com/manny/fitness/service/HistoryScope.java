package com.manny.fitness.service;

import com.manny.fitness.exception.InvalidFieldException;

// Which workouts a history endpoint looks at (?scope=...).
// CURRENT: only current training (see CurrentTraining). ALL_TIME: every workout, APP and IMPORT, any date.
public enum HistoryScope {
    CURRENT("current"),
    ALL_TIME("all-time");

    private final String value;

    HistoryScope(String value) {
        this.value = value;
    }

    // No scope means ALL_TIME, so a caller that doesn't know about scopes gets what it always got.
    // Anything else is a 400 in the app's usual shape: {"scope": "must be current or all-time"}.
    public static HistoryScope parse(String text) {
        if (text == null) {
            return ALL_TIME;
        }
        for (HistoryScope scope : values()) {
            if (scope.value.equals(text)) {
                return scope;
            }
        }
        throw new InvalidFieldException("scope", "must be current or all-time");
    }
}
