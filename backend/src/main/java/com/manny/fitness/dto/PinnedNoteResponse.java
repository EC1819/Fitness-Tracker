package com.manny.fitness.dto;

import java.time.Instant;

// exerciseName is the name as it was last typed.
public record PinnedNoteResponse(String exerciseName, String note, Instant updatedAt) {
}
