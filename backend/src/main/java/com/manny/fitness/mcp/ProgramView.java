package com.manny.fitness.mcp;

import com.manny.fitness.model.ProposedBy;

import java.time.LocalDate;
import java.util.List;

// The answer of get_program. plan has the shape propose_program_day takes, so Claude can copy it and change a part.
public record ProgramView(List<Day> days, List<PendingProposal> pendingProposals) {

    public record Day(int dayOfWeek, String weekday, PlanInput plan) {
    }

    public record PendingProposal(Long id, int dayOfWeek, String weekday, ProposedBy proposedBy, LocalDate proposedOn,
                                  String reason, List<String> changes) {
    }
}
