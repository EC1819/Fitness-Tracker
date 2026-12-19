package com.manny.fitness.model;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "exercise_sets")
public class ExerciseSet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "workout_id", nullable = false)
    private Workout workout;

    // The exercise it belongs to. Nullable in the database until a later migration.
    // PERSIST: saving a set saves its new exercise first, so the link always has an id to point at.
    @ManyToOne(fetch = FetchType.LAZY, cascade = CascadeType.PERSIST)
    @JoinColumn(name = "workout_exercise_id")
    private WorkoutExercise workoutExercise;

    // The same name as the exercise above. The reports still read it here.
    @Column(name = "exercise_name", nullable = false)
    private String exerciseName;

    @Column(name = "set_number", nullable = false)
    private Integer setNumber;

    @Column(nullable = false)
    private Integer reps;

    @Column(name = "weight_lbs", nullable = false)
    private BigDecimal weightLbs;

    // Reps in reserve. Null for sets logged before V2.
    @Column(name = "reps_left")
    private Integer repsLeft;

    protected ExerciseSet() {
    }

    public ExerciseSet(String exerciseName, Integer setNumber, Integer reps, BigDecimal weightLbs) {
        this.exerciseName = exerciseName;
        this.setNumber = setNumber;
        this.reps = reps;
        this.weightLbs = weightLbs;
    }

    public Long getId() {
        return id;
    }

    public Workout getWorkout() {
        return workout;
    }

    public void setWorkout(Workout workout) {
        this.workout = workout;
    }

    public WorkoutExercise getWorkoutExercise() {
        return workoutExercise;
    }

    public void setWorkoutExercise(WorkoutExercise workoutExercise) {
        this.workoutExercise = workoutExercise;
    }

    public String getExerciseName() {
        return exerciseName;
    }

    public Integer getSetNumber() {
        return setNumber;
    }

    public Integer getReps() {
        return reps;
    }

    public BigDecimal getWeightLbs() {
        return weightLbs;
    }

    public Integer getRepsLeft() {
        return repsLeft;
    }

    public void setRepsLeft(Integer repsLeft) {
        this.repsLeft = repsLeft;
    }
}
