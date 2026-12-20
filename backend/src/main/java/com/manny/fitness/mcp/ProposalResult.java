package com.manny.fitness.mcp;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.manny.fitness.model.ChangeStatus;

import java.util.List;

// The answer of propose_program_day. warning is only there when this day already had a proposal waiting.
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProposalResult(Long proposalId, ChangeStatus status, String weekday, List<String> changes,
                             String message, String warning) {
}
