package com.manny.fitness.model;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "planned_exercises")
public class PlannedExercise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "program_day_id", nullable = false)
    private ProgramDay programDay;

    @Column(nullable = false)
    private Integer position;

    @Column(name = "exercise_name", nullable = false, length = 100)
    private String exerciseName;

    @Column(nullable = false)
    private Integer sets;

    @Column(name = "rep_min", nullable = false)
    private Integer repMin;

    @Column(name = "rep_max", nullable = false)
    private Integer repMax;

    @Column(name = "rir_min", nullable = false)
    private Integer rirMin;

    @Column(name = "rir_max", nullable = false)
    private Integer rirMax;

    @Column(name = "start_weight_lbs")
    private BigDecimal startWeightLbs;

    protected PlannedExercise() {
    }

    public PlannedExercise(Integer position, String exerciseName, Integer sets, Integer repMin, Integer repMax,
                           Integer rirMin, Integer rirMax, BigDecimal startWeightLbs) {
        this.position = position;
        this.exerciseName = exerciseName;
        this.sets = sets;
        this.repMin = repMin;
        this.repMax = repMax;
        this.rirMin = rirMin;
        this.rirMax = rirMax;
        this.startWeightLbs = startWeightLbs;
    }

    public Long getId() {
        return id;
    }

    public ProgramDay getProgramDay() {
        return programDay;
    }

    public void setProgramDay(ProgramDay programDay) {
        this.programDay = programDay;
    }

    public Integer getPosition() {
        return position;
    }

    public String getExerciseName() {
        return exerciseName;
    }

    public Integer getSets() {
        return sets;
    }

    public Integer getRepMin() {
        return repMin;
    }

    public Integer getRepMax() {
        return repMax;
    }

    public Integer getRirMin() {
        return rirMin;
    }

    public Integer getRirMax() {
        return rirMax;
    }

    public BigDecimal getStartWeightLbs() {
        return startWeightLbs;
    }
}
