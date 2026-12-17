package com.manny.fitness.dto;

import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.model.PlanChange;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.ProposedBy;
import tools.jackson.databind.JsonNode;

import java.time.Instant;

public record PlanChangeResponse(Long id, Long programDayId, Integer dayOfWeek, ChangeStatus status,
                                 ProposedBy proposedBy, JsonNode previousPlan, JsonNode newPlan, String changeReason,
                                 Instant createdAt, Instant decidedAt) {

    public static PlanChangeResponse from(PlanChange change) {
        // The day is null if it was deleted after this change was recorded.
        ProgramDay day = change.getProgramDay();
        return new PlanChangeResponse(change.getId(), day == null ? null : day.getId(),
                day == null ? null : day.getDayOfWeek(), change.getStatus(), change.getProposedBy(),
                change.getPreviousPlan(), change.getNewPlan(), change.getChangeReason(), change.getCreatedAt(),
                change.getDecidedAt());
    }
}
