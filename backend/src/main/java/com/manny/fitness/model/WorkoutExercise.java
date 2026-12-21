package com.manny.fitness.model;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;

// One exercise in a logged workout, done or skipped. Its sets are in Workout.getSets(): each set knows its exercise.
@Entity
@Table(name = "workout_exercises")
public class WorkoutExercise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workout_id", nullable = false)
    private Workout workout;

    // The column is a SMALLINT. Without this, Hibernate expects an INTEGER and refuses to start.
    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(nullable = false)
    private Integer position;

    // What was really done. When it differs from plannedExerciseName, the exercise was swapped.
    @Column(name = "exercise_name", nullable = false, length = 100)
    private String exerciseName;

    // The slot it fills. Null for extras, and after the plan for that day was edited (the rows are replaced).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "planned_exercise_id")
    private PlannedExercise plannedExercise;

    // The slot's name on that day. It stays when the link above is cleared.
    @Column(name = "planned_exercise_name", length = 100)
    private String plannedExerciseName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ExerciseStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_reason", length = 30)
    private ChangeReason changeReason;

    @Column
    private String note;

    // A PostgreSQL array: the whole list is in one column, with no extra table.
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, columnDefinition = "text[]")
    private List<String> tags = new ArrayList<>();

    protected WorkoutExercise() {
    }

    public WorkoutExercise(Integer position, String exerciseName, ExerciseStatus status) {
        this.position = position;
        this.exerciseName = exerciseName;
        this.status = status;
    }

    public void setWorkout(Workout workout) {
        this.workout = workout;
    }

    // Sets the link and the name together, so they can't disagree.
    public void fillSlot(PlannedExercise plannedExercise) {
        this.plannedExercise = plannedExercise;
        this.plannedExerciseName = plannedExercise.getExerciseName();
    }

    // Imported history only: the name of the planned exercise this one replaced, kept as text with no link, because the
    // plan of that time isn't in the app. An exercise that fills a slot already has its name from fillSlot.
    public void keepPlannedName(String plannedExerciseName) {
        if (plannedExercise != null) {
            throw new IllegalStateException("this exercise fills a planned slot, which already gives its name");
        }
        this.plannedExerciseName = plannedExerciseName;
    }

    public void describe(ChangeReason changeReason, String note, List<String> tags) {
        this.changeReason = changeReason;
        this.note = note;
        this.tags = new ArrayList<>(tags);
    }

    public Long getId() {
        return id;
    }

    public Workout getWorkout() {
        return workout;
    }

    public Integer getPosition() {
        return position;
    }

    public String getExerciseName() {
        return exerciseName;
    }

    public PlannedExercise getPlannedExercise() {
        return plannedExercise;
    }

    public String getPlannedExerciseName() {
        return plannedExerciseName;
    }

    public ExerciseStatus getStatus() {
        return status;
    }

    public ChangeReason getChangeReason() {
        return changeReason;
    }

    public String getNote() {
        return note;
    }

    public List<String> getTags() {
        return tags;
    }
}
