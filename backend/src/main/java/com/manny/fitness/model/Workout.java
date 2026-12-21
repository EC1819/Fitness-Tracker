package com.manny.fitness.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "workouts")
public class Workout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "workout_date", nullable = false)
    private LocalDate workoutDate;

    @Column
    private String notes;

    // The planned day this workout came from. Null for unplanned workouts and ones logged before V2.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "program_day_id")
    private ProgramDay programDay;

    // When it really started and finished. Null for workouts logged before V4.
    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    // Made up by the phone. UNIQUE in the database, so the same workout can't be saved twice.
    @Column(name = "client_id", unique = true)
    private UUID clientId;

    // APP unless WorkoutService.importWorkout set IMPORT. An IMPORT workout must have a clientId (CHECK in V6).
    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 10)
    private WorkoutSource source = WorkoutSource.APP;

    @OneToMany(mappedBy = "workout", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<WorkoutExercise> exercises = new ArrayList<>();

    // Ordered by id, which is the order they were logged in. Without it the database may return them in any order.
    @OneToMany(mappedBy = "workout", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ExerciseSet> sets = new ArrayList<>();

    protected Workout() {
    }

    public Workout(LocalDate workoutDate, String notes) {
        this.workoutDate = workoutDate;
        this.notes = notes;
    }

    public void addSet(ExerciseSet set) {
        set.setWorkout(this);
        sets.add(set);
    }

    public void addExercise(WorkoutExercise exercise) {
        exercise.setWorkout(this);
        exercises.add(exercise);
    }

    public Long getId() {
        return id;
    }

    public LocalDate getWorkoutDate() {
        return workoutDate;
    }

    public String getNotes() {
        return notes;
    }

    public List<ExerciseSet> getSets() {
        return sets;
    }

    public List<WorkoutExercise> getExercises() {
        return exercises;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public void setTimes(Instant startedAt, Instant finishedAt) {
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
    }

    public UUID getClientId() {
        return clientId;
    }

    public void setClientId(UUID clientId) {
        this.clientId = clientId;
    }

    public WorkoutSource getSource() {
        return source;
    }

    public void setSource(WorkoutSource source) {
        this.source = source;
    }

    public ProgramDay getProgramDay() {
        return programDay;
    }

    public void setProgramDay(ProgramDay programDay) {
        this.programDay = programDay;
    }
}
