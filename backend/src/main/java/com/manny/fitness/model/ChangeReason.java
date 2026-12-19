package com.manny.fitness.model;

// Why an exercise was swapped or skipped. The database CHECK allows exactly these names.
public enum ChangeReason {
    EQUIPMENT_BUSY, EQUIPMENT_UNAVAILABLE, PAIN, PREFERENCE, OTHER
}
