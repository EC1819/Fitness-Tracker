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

    // Kept here too, because a proposal for a new day has no programDay yet. Null only on old rows
    // whose day was deleted before this column existed.
    @Column(name = "day_of_week")
    private Integer dayOfWeek;

    // Hibernate adds 1 on every update and refuses an update made from an out-of-date copy of the row.
    @Version
    @Column(nullable = false)
    private Long version;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ChangeStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_by", nullable = false, length = 10)
    private ProposedBy proposedBy;

    // The two snapshots are history: written once, never changed. updatable = false also stops Hibernate
    // from re-checking them for changes. Without it, a snapshot holding numbers looked "changed" right after
    // the insert (probably because Jackson treats the number 70 and its copy as different values), which caused
    // a useless UPDATE and raised the version straight away. ProposalPersistenceTest pins the fix.
    // Null when the day did not exist before this change.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "previous_plan", updatable = false)
    private JsonNode previousPlan;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "new_plan", nullable = false, updatable = false)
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

    public PlanChange(ProgramDay programDay, Integer dayOfWeek, ChangeStatus status, ProposedBy proposedBy,
                      JsonNode previousPlan, JsonNode newPlan, String changeReason, Instant decidedAt) {
        this.programDay = programDay;
        this.dayOfWeek = dayOfWeek;
        this.status = status;
        this.proposedBy = proposedBy;
        this.previousPlan = previousPlan;
        this.newPlan = newPlan;
        this.changeReason = changeReason;
        this.decidedAt = decidedAt;
    }

    public void approve(Instant when) {
        this.status = ChangeStatus.APPROVED;
        this.decidedAt = when;
    }

    public void reject(Instant when) {
        this.status = ChangeStatus.REJECTED;
        this.decidedAt = when;
    }

    // Used after approving a proposal that created its day.
    public void linkTo(ProgramDay day) {
        this.programDay = day;
    }

    public Long getId() {
        return id;
    }

    public ProgramDay getProgramDay() {
        return programDay;
    }

    public Integer getDayOfWeek() {
        return dayOfWeek;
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
