package com.manny.fitness.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "weekly_checkins")
public class WeeklyCheckIn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Unique in the database, and always a Monday (the controller checks that before we get here).
    @Column(name = "week_start", nullable = false, updatable = false)
    private LocalDate weekStart;

    // The three measurements are optional, so these columns are nullable.
    @Column(name = "average_weight_lbs")
    private BigDecimal averageWeightLbs;

    @Column(name = "waist_inches")
    private BigDecimal waistInches;

    private String notes;

    // updatable = false: Hibernate leaves this column out of every UPDATE, so an edit can never change it.
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // The database only fills this in on insert (no trigger), so update() below sets it in Java.
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WeeklyCheckIn() {
    }

    public WeeklyCheckIn(LocalDate weekStart, BigDecimal averageWeightLbs, BigDecimal waistInches, String notes) {
        this.weekStart = weekStart;
        this.averageWeightLbs = averageWeightLbs;
        this.waistInches = waistInches;
        this.notes = notes;
        // Both timestamps get the exact same value on creation.
        this.createdAt = now();
        this.updatedAt = this.createdAt;
    }

    // Replaces all three measurements (PUT means "replace", so a null here clears the value) and stamps updatedAt.
    // createdAt and weekStart are never touched.
    public void update(BigDecimal averageWeightLbs, BigDecimal waistInches, String notes) {
        this.averageWeightLbs = averageWeightLbs;
        this.waistInches = waistInches;
        this.notes = notes;
        this.updatedAt = now();
    }

    // PostgreSQL TIMESTAMPTZ keeps microseconds, but Java's clock can have finer digits. Cutting to micros means the
    // value in the response is identical to the value read back from the database later.
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public LocalDate getWeekStart() {
        return weekStart;
    }

    public BigDecimal getAverageWeightLbs() {
        return averageWeightLbs;
    }

    public BigDecimal getWaistInches() {
        return waistInches;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
