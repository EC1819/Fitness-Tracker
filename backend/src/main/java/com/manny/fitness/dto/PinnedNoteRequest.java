package com.manny.fitness.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PinnedNoteRequest(@NotBlank @Size(max = 100) String exerciseName, @NotBlank String note) {
}
