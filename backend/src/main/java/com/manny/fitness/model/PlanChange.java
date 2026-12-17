package com.manny.fitness.model;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

import java.time.Instant;

@Entity
@Table(name = "plan_changes")
public class PlanChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Nullable: the database clears this link if the program day is deleted, so the history survives.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "program_day_id")
    private ProgramDay programDay;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ChangeStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_by", nullable = false, length = 10)
    private ProposedBy proposedBy;

    // Null when the day did not exist before this change.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "previous_plan")
    private JsonNode previousPlan;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "new_plan", nullable = false)
    private JsonNode newPlan;

    @Column(name = "change_reason")
    private String changeReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // Null while the change is still waiting for a decision.
    @Column(name = "decided_at")
    private Instant decidedAt;

    protected PlanChange() {
    }

    public PlanChange(ProgramDay programDay, ChangeStatus status, ProposedBy proposedBy, JsonNode previousPlan,
                      JsonNode newPlan, String changeReason, Instant decidedAt) {
        this.programDay = programDay;
        this.status = status;
        this.proposedBy = proposedBy;
        this.previousPlan = previousPlan;
        this.newPlan = newPlan;
        this.changeReason = changeReason;
        this.decidedAt = decidedAt;
    }

    public Long getId() {
        return id;
    }

    public ProgramDay getProgramDay() {
        return programDay;
    }

    public ChangeStatus getStatus() {
        return status;
    }

    public ProposedBy getProposedBy() {
        return proposedBy;
    }

    public JsonNode getPreviousPlan() {
        return previousPlan;
    }

    public JsonNode getNewPlan() {
        return newPlan;
    }

    public String getChangeReason() {
        return changeReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
