package com.manny.fitness.dto;

import com.manny.fitness.model.ProposedBy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// The body of POST /api/program/proposals. @Valid runs the same rules on plan as PUT runs on its body.
public record ProposalRequest(@NotNull @Min(1) @Max(7) Integer dayOfWeek,
                              @NotNull @Valid ProgramDayRequest plan,
                              String reason,
                              @NotNull ProposedBy proposedBy) {
}
